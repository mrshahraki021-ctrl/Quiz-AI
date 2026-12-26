const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization",
  "Content-Type": "application/json; charset=utf-8"
};

function normalize(value: unknown): string {
  return String(value || "").toLowerCase().replace(/[^a-z0-9]+/g, " ").replace(/ +/g, " ").trim();
}

async function makeCacheKey(question: string, options: Array<{label:string;text:string}>): Promise<string> {
  const canonical = JSON.stringify({
    question: normalize(question),
    options: options.map((option) => ({ label: normalize(option.label), text: normalize(option.text) }))
  });
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(canonical));
  const hash = Array.from(new Uint8Array(digest)).map((byte) => byte.toString(16).padStart(2, "0")).join("");
  return `quiz:v1:${hash}`;
}

export interface Env {
  GEMINI_API_KEY?: string;
  GEMINI_MODEL?: string;
  GEMINI_FALLBACK_MODEL?: string;
  PRIMARY_TIMEOUT_MS?: string;
  FALLBACK_TIMEOUT_MS?: string;
  QUIZAI_CACHE: {
    get(key: string, options: { type: "json"; cacheTtl: number }): Promise<unknown>;
    put(key: string, value: string, options: { expirationTtl: number }): Promise<void>;
  };
  RATE_LIMITER?: { limit(options: { key: string }): Promise<{ success: boolean }> };
}

interface Option { label: string; text: string; bounds: Record<string, number> | null }
interface Answer { optionLabel: string; answerText: string; explanation: string; confidence: number }
interface Attempt { model: string; finishReason: string | null; reason: string; status?: number; answer?: Answer }
interface GeminiData { candidates?: Array<{ finishReason?: string; content?: { parts?: Array<{ text?: unknown }> } }> }

const MAX_BODY_BYTES = 16_384;
const reply = (body: unknown, status = 200) => Response.json(body, { status, headers: corsHeaders });

/** Reads at most MAX_BODY_BYTES, whatever Content-Length claims. */
async function readLimited(request: Request): Promise<string | null> {
  if (Number(request.headers.get("content-length")) > MAX_BODY_BYTES) return null;
  const reader = request.body?.getReader();
  if (!reader) return "";
  const decoder = new TextDecoder();
  let size = 0;
  let text = "";
  for (;;) {
    const { done, value } = await reader.read();
    if (done) return text + decoder.decode();
    size += value.byteLength;
    if (size > MAX_BODY_BYTES) { await reader.cancel(); return null; }
    text += decoder.decode(value, { stream: true });
  }
}

/** One model call, including validation: only a complete, well-formed answer counts. */
async function attempt(model: string, apiKey: string, prompt: string, timeoutMs: number): Promise<Attempt> {
  const controller = new AbortController();
  let timer: ReturnType<typeof setTimeout> | undefined;
  const failed = (reason: string, finishReason: string | null = null, status?: number): Attempt =>
    ({ model, reason, finishReason, status });
  const call = async (): Promise<Attempt> => {
    const response = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`, {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-goog-api-key": apiKey },
      signal: controller.signal,
      body: JSON.stringify({
        contents: [{ role: "user", parts: [{ text: prompt }] }],
        generationConfig: {
          responseMimeType: "application/json",
          maxOutputTokens: 1024,
          thinkingConfig: { thinkingLevel: model.includes("lite") ? "minimal" : "low" }
        }
      })
    });
    if (!response.ok) return failed("http_error", null, response.status);
    const data = (await response.json().catch(() => null)) as GeminiData | null;
    const candidate = data?.candidates?.[0];
    const finish = candidate?.finishReason ?? null;
    const raw = candidate?.content?.parts?.find((part) => typeof part.text === "string")?.text;
    if (typeof raw !== "string" || !raw.trim()) return failed("empty_output", finish);
    if (finish !== "STOP") return failed("incomplete_output", finish);
    try {
      const parsed = JSON.parse(raw) as Partial<Answer> | null;
      if (!parsed || typeof parsed.optionLabel !== "string" || !parsed.optionLabel.trim() ||
          typeof parsed.confidence !== "number" || !Number.isFinite(parsed.confidence)) {
        return failed("invalid_schema", finish);
      }
      return { model, reason: "ok", finishReason: finish, answer: parsed as Answer };
    } catch {
      return failed("malformed_json", finish);
    }
  };
  const timeout = new Promise<Attempt>((resolve) => {
    timer = setTimeout(() => { controller.abort(); resolve(failed("timeout")); }, timeoutMs);
  });
  try {
    return await Promise.race([call().catch(() => failed("unavailable")), timeout]);
  } finally {
    clearTimeout(timer);
  }
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    if (request.method === "GET" && url.pathname === "/health") {
      return reply({ service: "QuizAI", status: "online",
        configured: Boolean(env.GEMINI_API_KEY && env.RATE_LIMITER) });
    }
    if (request.method === "OPTIONS") return new Response(null, { headers: corsHeaders });
    if (request.method !== "POST" || url.pathname !== "/") return reply({ error: "Method not allowed" }, 405);
    if (!env.GEMINI_API_KEY || !env.RATE_LIMITER) return reply({ error: "Backend is not configured" }, 503);

    const ip = request.headers.get("cf-connecting-ip") || "unknown";
    if (!(await env.RATE_LIMITER.limit({ key: ip })).success) return reply({ error: "Rate limit exceeded" }, 429);

    const text = await readLimited(request);
    if (text === null) return reply({ error: "Request body too large" }, 413);
    let body: { question?: unknown; rawText?: unknown; options?: unknown };
    try {
      body = JSON.parse(text);
      if (!body || typeof body !== "object") throw new Error();
    } catch {
      return reply({ error: "Invalid JSON" }, 400);
    }
    const question = typeof body.question === "string" ? body.question.trim() : "";
    const rawText = typeof body.rawText === "string" ? body.rawText.trim() : "";
    if (!question && !rawText) return reply({ error: "Recognized question text is required" }, 400);
    if (question.length > 4000 || rawText.length > 12000) return reply({ error: "Recognized text is too long" }, 413);

    const items: any[] = Array.isArray(body.options) ? body.options.slice(0, 8) : [];
    const options: Option[] = items.map((item) => ({
      label: String(item?.label || "").slice(0, 12),
      text: String(item?.text || "").slice(0, 1000),
      bounds: item?.bounds && ["left", "top", "right", "bottom"].every((k) => Number.isInteger(item.bounds[k]))
        ? item.bounds : null
    })).filter((item) => item.label && item.text);
    if (options.length < 2) return reply({ error: "At least two options are required" }, 400);
    const find = (label: string) => options.find((o) => o.label.toUpperCase() === label.toUpperCase());

    const cacheKey = await makeCacheKey(question || rawText, options);
    try {
      const cached = (await env.QUIZAI_CACHE.get(cacheKey, { type: "json", cacheTtl: 300 })) as Answer | null;
      if (cached) {
        return reply({ ...cached, optionBounds: find(cached.optionLabel)?.bounds ?? null,
          cacheHit: true, serverProcessingMs: 0 });
      }
    } catch { /* A cache outage must not block a fresh answer. */ }

    const prompt = [
      "Solve this English multiple-choice football quiz accurately and concisely.",
      "Choose one supplied option. Return its exact label. Never invent an option.",
      "If the question or choices are incomplete or ambiguous, return UNKNOWN and confidence below 0.35.",
      "Return JSON only: optionLabel, answerText, explanation, confidence (a number from 0 to 1).",
      "Keep answerText short and explanation to one short sentence.",
      "QUESTION: " + (question || rawText),
      "OPTIONS: " + JSON.stringify(options.map(({ label, text }) => ({ label, text })))
    ].join("\n");

    const startedAt = Date.now();
    const primary = env.GEMINI_MODEL || "gemini-3.5-flash-lite";
    const fallback = env.GEMINI_FALLBACK_MODEL || "gemini-3.8-flash";
    const attempts = [await attempt(primary, env.GEMINI_API_KEY, prompt, Number(env.PRIMARY_TIMEOUT_MS) || 2500)];
    const first = attempts[0]!;
    // Bad keys and bad requests would fail again, so they do not fall back.
    const permanent = first.status !== undefined && first.status < 500 && first.status !== 429;
    if (!first.answer && !permanent && fallback !== primary) {
      attempts.push(await attempt(fallback, env.GEMINI_API_KEY, prompt, Number(env.FALLBACK_TIMEOUT_MS) || 3500));
    }
    const last = attempts[attempts.length - 1]!;
    const diagnostics = attempts.map(({ model, reason, finishReason, status }) => ({ model, reason, finishReason, status }));
    console.log(JSON.stringify({ attempts: diagnostics })); // no question text
    if (!last.answer) {
      return reply({ error: "AI provider failed", attempts: diagnostics },
        attempts.every((a) => a.reason === "timeout") ? 504 : 502);
    }

    const selected = find(last.answer.optionLabel.trim());
    const clamped = Math.max(0, Math.min(1, last.answer.confidence));
    const result = {
      optionLabel: selected ? selected.label : "UNKNOWN",
      answerText: String(last.answer.answerText || "").slice(0, 500),
      explanation: String(last.answer.explanation || "").slice(0, 700),
      confidence: selected ? clamped : Math.min(0.34, clamped),
      optionBounds: selected?.bounds ?? null,
      serverProcessingMs: Date.now() - startedAt,
      modelUsed: last.model,
      finishReason: last.finishReason,
      fallbackReason: attempts.length > 1 ? first.reason : "",
      cacheHit: false
    };
    if (selected && clamped >= 0.65) {
      try {
        await env.QUIZAI_CACHE.put(cacheKey, JSON.stringify(result), { expirationTtl: 21600 });
      } catch { /* The answer is still good. */ }
    }
    return reply(result);
  }
};
