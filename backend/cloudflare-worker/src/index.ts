const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization",
  "Content-Type": "application/json; charset=utf-8"
};

function normalize(value: unknown): string {
  return String(value || "").toLowerCase().replace(/[^a-z0-9]+/g, " ").replace(/ +/g, " ").trim();
}

async function makeCacheKey(origin: string, question: string, options: Array<{label:string;text:string}>): Promise<Request> {
  const canonical = JSON.stringify({
    question: normalize(question),
    options: options.map((option) => ({ label: normalize(option.label), text: normalize(option.text) }))
  });
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(canonical));
  const hash = Array.from(new Uint8Array(digest)).map((byte) => byte.toString(16).padStart(2, "0")).join("");
  return new Request(new URL(`/__quizai-cache/${hash}`, origin).toString(), { method: "GET" });
}

async function requestModel(model: string, apiKey: string, prompt: string, timeoutMs: number) {
  const controller = new AbortController();
  let timeoutId: ReturnType<typeof setTimeout> | undefined;
  const operation = (async () => {
    const response = await fetch(
      `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent?key=${apiKey}`,
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        signal: controller.signal,
        body: JSON.stringify({
          contents: [{ role: "user", parts: [{ text: prompt }] }],
          generationConfig: { responseMimeType: "application/json", temperature: 0.1, maxOutputTokens: 128 }
        })
      }
    );
    const data = await response.json().catch(() => ({}));
    return { response, data };
  })();
  const timeout = new Promise<never>((_, reject) => {
    timeoutId = setTimeout(() => {
      controller.abort();
      reject(new Error("MODEL_TIMEOUT"));
    }, timeoutMs);
  });
  try {
    return await Promise.race([operation, timeout]);
  } finally {
    if (timeoutId) clearTimeout(timeoutId);
  }
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method === "GET" && url.pathname === "/health") {
      return Response.json({
        service: "QuizAI",
        status: "online",
        configured: Boolean(env.GEMINI_API_KEY),
        cache: "edge"
      }, { headers: corsHeaders });
    }
    if (request.method === "OPTIONS") return new Response(null, { headers: corsHeaders });
    if (request.method !== "POST" || url.pathname !== "/") {
      return Response.json({ error: "Method not allowed" }, { status: 405, headers: corsHeaders });
    }
    if (!env.GEMINI_API_KEY) {
      return Response.json({ error: "Backend is not configured" }, { status: 503, headers: corsHeaders });
    }

    try {
      const body = await request.json();
      const rawText = typeof body.rawText === "string" ? body.rawText.trim() : "";
      const question = typeof body.question === "string" ? body.question.trim() : "";
      const options = Array.isArray(body.options) ? body.options.slice(0, 8) : [];
      if (!rawText && !question) {
        return Response.json({ error: "Recognized question text is required" }, { status: 400, headers: corsHeaders });
      }
      if (rawText.length > 12000 || question.length > 4000) {
        return Response.json({ error: "Recognized text is too long" }, { status: 413, headers: corsHeaders });
      }
      const safeOptions = options.map((item) => ({
        label: String(item?.label || "").slice(0, 12),
        text: String(item?.text || "").slice(0, 1000),
        bounds: item?.bounds && ["left", "top", "right", "bottom"].every((key) => Number.isInteger(item.bounds[key]))
          ? {
              left: item.bounds.left,
              top: item.bounds.top,
              right: item.bounds.right,
              bottom: item.bounds.bottom
            }
          : null
      })).filter((item) => item.label && item.text);

      // Exact normalized question + ordered choices prevent stale or mismatched answers.
      const cacheKey = await makeCacheKey(url.origin, question || rawText, safeOptions);
      const cache = caches.default;
      const cached = await cache.match(cacheKey);
      if (cached) {
        const cachedAnswer = await cached.json();
        const currentOption = safeOptions.find((option) => option.label.toUpperCase() === String(cachedAnswer.optionLabel || "").toUpperCase());
        return Response.json({
          ...cachedAnswer,
          optionBounds: currentOption?.bounds || null,
          cacheHit: true,
          serverProcessingMs: 0
        }, { headers: corsHeaders });
      }

      const prompt = [
        "Solve this English multiple-choice football quiz accurately and concisely.",
        "Choose one supplied option. Return its exact label. Never invent an option.",
        "If the question or choices are incomplete or ambiguous, return UNKNOWN and confidence below 0.35.",
        "Return JSON only: optionLabel, answerText, explanation, confidence.",
        "Keep answerText short and explanation to one short sentence.",
        "QUESTION: " + (question || rawText),
        "OPTIONS: " + JSON.stringify(safeOptions.map(({label, text}) => ({label, text})))
      ].join("\n");

      const aiStartedAt = Date.now();
      const primaryModel = env.GEMINI_MODEL || "gemini-3.5-flash-lite";
      const fallbackModel = env.GEMINI_FALLBACK_MODEL || "gemini-3.8-flash";
      let result: any;
      let usedModel = primaryModel;
      let fallbackReason = "";

      try {
        result = await requestModel(primaryModel, env.GEMINI_API_KEY, prompt, 3500);
        if (!result.response.ok && [429, 500, 502, 503, 504].includes(result.response.status)) {
          fallbackReason = `primary_http_${result.response.status}`;
          throw new Error("PRIMARY_RETRYABLE");
        }
        if (!result.response.ok) {
          return Response.json({ error: "AI provider request failed", providerStatus: result.response.status, model: primaryModel }, { status: 502, headers: corsHeaders });
        }
      } catch (error) {
        fallbackReason = fallbackReason || (String(error).includes("MODEL_TIMEOUT") ? "primary_timeout" : "primary_unavailable");
        if (fallbackModel === primaryModel) {
          return Response.json({ error: "Primary AI model timed out or is unavailable", model: primaryModel }, { status: 504, headers: corsHeaders });
        }
        usedModel = fallbackModel;
        try {
          result = await requestModel(fallbackModel, env.GEMINI_API_KEY, prompt, 7000);
        } catch {
          return Response.json({ error: "Both AI models timed out or are unavailable", primaryModel, fallbackModel }, { status: 504, headers: corsHeaders });
        }
        if (!result.response.ok) {
          return Response.json({ error: "Fallback AI provider request failed", providerStatus: result.response.status, model: fallbackModel }, { status: 502, headers: corsHeaders });
        }
      }

      const raw = result.data?.candidates?.[0]?.content?.parts?.find((part) => typeof part.text === "string")?.text;
      if (typeof raw !== "string") {
        return Response.json({ error: "AI provider returned no answer" }, { status: 502, headers: corsHeaders });
      }
      const answer = JSON.parse(raw);
      const optionLabel = String(answer.optionLabel || "UNKNOWN").trim();
      const confidence = Number(answer.confidence);
      if (!optionLabel || !Number.isFinite(confidence)) {
        return Response.json({ error: "AI response schema invalid" }, { status: 502, headers: corsHeaders });
      }
      const validLabels = new Set(safeOptions.map((option) => option.label.toUpperCase()));
      const normalizedLabel = optionLabel.toUpperCase();
      const finalLabel = normalizedLabel === "UNKNOWN" || validLabels.size === 0 || validLabels.has(normalizedLabel)
        ? optionLabel : "UNKNOWN";
      const selectedOption = safeOptions.find((option) => option.label.toUpperCase() === finalLabel.toUpperCase());
      const responseBody = {
        optionLabel: finalLabel,
        answerText: String(answer.answerText || "").slice(0, 500),
        explanation: String(answer.explanation || "").slice(0, 700),
        confidence: finalLabel === "UNKNOWN" ? Math.min(0.34, Math.max(0, confidence)) : Math.max(0, Math.min(1, confidence)),
        optionBounds: finalLabel === "UNKNOWN" ? null : selectedOption?.bounds || null,
        serverProcessingMs: Date.now() - aiStartedAt,
        modelUsed: usedModel,
        fallbackReason,
        cacheHit: false
      };

      // Cache only confident, validated answers. Cache API is local to the serving Cloudflare data center.
      if (finalLabel !== "UNKNOWN" && responseBody.confidence >= 0.65 && selectedOption) {
        const cacheResponse = new Response(JSON.stringify(responseBody), {
          status: 200,
          headers: {
            "Content-Type": "application/json; charset=utf-8",
            "Cache-Control": "public, max-age=21600"
          }
        });
        await cache.put(cacheKey, cacheResponse);
      }
      return Response.json(responseBody, { headers: corsHeaders });
    } catch {
      return Response.json({ error: "Invalid request or response" }, { status: 400, headers: corsHeaders });
    }
  }
};
