import test from "node:test";
import assert from "node:assert/strict";
import worker from "../dist/index.js";

const good = '{"optionLabel":"1","answerText":"Liverpool","confidence":0.9}';
const model = (text, finishReason = "STOP", status = 200) => () => new Response(JSON.stringify(
  { candidates: [{ finishReason, content: { parts: text === null ? [] : [{ text }] } }] }), { status });
const hang = () => new Promise(() => {});
const options = [{ label: "1", text: "Liverpool" }, { label: "2", text: "Chelsea" }];

function setup(...replies) {
  const store = new Map(), calls = [];
  globalThis.fetch = (url) => { calls.push(url); return replies[Math.min(calls.length, replies.length) - 1](); };
  const env = { GEMINI_API_KEY: "test", PRIMARY_TIMEOUT_MS: "20", FALLBACK_TIMEOUT_MS: "20",
    RATE_LIMITER: { limit: async () => ({ success: true }) },
    QUIZAI_CACHE: { get: async (k) => JSON.parse(store.get(k) ?? "null"), put: async (k, v) => void store.set(k, v) } };
  const send = async (body = { question: "q", options }) => {
    const res = await worker.fetch(new Request("https://x/", { method: "POST",
      body: typeof body === "string" ? body : JSON.stringify(body) }), env);
    return { status: res.status, ...(await res.json()) };
  };
  return { env, calls, store, send };
}

test("T1 success", async () => {
  const r = await setup(model(good)).send();
  assert.equal(r.status, 200); assert.equal(r.finishReason, "STOP");
});
test("T2 cache hit skips the model", async () => {
  const s = setup(model(good)); await s.send();
  assert.equal((await s.send()).cacheHit, true); assert.equal(s.calls.length, 1);
});
test("T3 primary 503 falls back", async () => {
  assert.equal((await setup(model("", "STOP", 503), model(good)).send()).fallbackReason, "http_error");
});
for (const [name, bad, reason] of [
  ["T4 empty primary", model(null), "empty_output"],
  ["T5 malformed JSON", model('{"optionLabel":'), "malformed_json"],
  ["T5b truncated", model(good, "MAX_TOKENS"), "incomplete_output"],
  ["T5c wrong schema", model("{}"), "invalid_schema"]
]) {
  test(name + " falls back", async () => {
    const r = await setup(bad, model(good)).send();
    assert.equal(r.status, 200); assert.equal(r.fallbackReason, reason);
  });
}
test("T4b empty fallback is 502 with metadata, nothing cached", async () => {
  const s = setup(model(null, "MAX_TOKENS")); const r = await s.send();
  assert.equal(r.status, 502); assert.equal(r.attempts.length, 2);
  assert.equal(r.attempts[1].finishReason, "MAX_TOKENS"); assert.equal(s.store.size, 0);
});
test("T6 both time out", async () => { assert.equal((await setup(hang).send()).status, 504); });
test("T7 unlisted label is UNKNOWN", async () => {
  const r = await setup(model('{"optionLabel":"9","confidence":0.9}')).send();
  assert.equal(r.optionLabel, "UNKNOWN"); assert.ok(r.confidence < 0.35);
});
test("T8 invalid options and JSON never reach the model", async () => {
  const s = setup(model(good));
  assert.equal((await s.send({ question: "q", options: [options[0]] })).status, 400);
  assert.equal((await s.send("{")).status, 400);
  assert.equal((await s.send("x".repeat(20000))).status, 413);
  assert.equal(s.calls.length, 0);
});
test("rate limit and missing limiter", async () => {
  const s = setup(model(good));
  s.env.RATE_LIMITER = { limit: async () => ({ success: false }) };
  assert.equal((await s.send()).status, 429);
  delete s.env.RATE_LIMITER;
  assert.equal((await s.send()).status, 503);
  assert.equal(s.calls.length, 0);
});
test("permanent provider error does not fall back", async () => {
  const s = setup(model("", "STOP", 403));
  assert.equal((await s.send()).status, 502); assert.equal(s.calls.length, 1);
});
