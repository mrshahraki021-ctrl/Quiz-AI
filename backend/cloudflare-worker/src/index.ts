const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization",
  "Content-Type": "application/json; charset=utf-8"
};

export default {
  async fetch(request, env) {
    const path = new URL(request.url).pathname;
    if (request.method === "GET" && path === "/health") {
      return Response.json({ service: "QuizAI", status: "online", configured: Boolean(env.GEMINI_API_KEY) }, { headers: corsHeaders });
    }
    if (request.method === "OPTIONS") return new Response(null, { headers: corsHeaders });
    if (request.method !== "POST" || path !== "/") {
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

      const prompt = [
        "You are a fast, accurate multiple-choice quiz solver. The quiz is usually in English.",
        "The choices are independent screen cards and may have no letter or number printed on them.",
        "Choose the best answer and return the exact ordinal label supplied with that choice, such as 1, 2, 3, or 4.",
        "Solve using the recognized question text and answer choices. OCR may contain minor spacing or punctuation errors.",
        "If the text is incomplete, ambiguous, or not a multiple-choice question, return optionLabel UNKNOWN and confidence below 0.35.",
        "Do not invent missing choices. Return concise answerText and a one-sentence explanation.",
        "Return only JSON with exactly these keys: optionLabel, answerText, explanation, confidence.",
        "The confidence value must be numeric from 0 to 1. optionLabel must exactly match a supplied option label.",
        "QUESTION: " + (question || rawText),
        "FULL OCR TEXT: " + rawText,
        "OPTIONS IN SCREEN ORDER: " + JSON.stringify(safeOptions.map(({label, text}) => ({label, text})))
      ].join("\n");

      const primaryModel = env.GEMINI_MODEL || "gemini-3.5-flash-lite";
      const modelsToTry = [primaryModel];
      if (primaryModel !== "gemini-3.8-flash") modelsToTry.push("gemini-3.8-flash");
      let upstream;
      let data;
      let usedModel = primaryModel;
      for (const model of modelsToTry) {
        usedModel = model;
        upstream = await fetch(
          `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent?key=${env.GEMINI_API_KEY}`,
          {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({
              contents: [{ role: "user", parts: [{ text: prompt }] }],
              generationConfig: { responseMimeType: "application/json", temperature: 0.1, maxOutputTokens: 256 }
            })
          }
        );
        data = await upstream.json().catch(() => ({}));
        if (upstream.ok) break;
        if (![429, 500, 502, 503, 504].includes(upstream.status) || model === modelsToTry[modelsToTry.length - 1]) {
          return Response.json({ error: "AI provider request failed", providerStatus: upstream.status, model }, { status: 502, headers: corsHeaders });
        }
      }
      if (!upstream?.ok) {
        return Response.json({ error: "AI provider is temporarily unavailable", providerStatus: upstream?.status || 503, model: usedModel }, { status: 502, headers: corsHeaders });
      }
      const raw = data?.candidates?.[0]?.content?.parts?.find((part) => typeof part.text === "string")?.text;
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
      return Response.json({
        optionLabel: finalLabel,
        answerText: String(answer.answerText || "").slice(0, 500),
        explanation: String(answer.explanation || "").slice(0, 700),
        confidence: finalLabel === "UNKNOWN" ? Math.min(0.34, Math.max(0, confidence)) : Math.max(0, Math.min(1, confidence)),
        optionBounds: finalLabel === "UNKNOWN" ? null : selectedOption?.bounds || null
      }, { headers: corsHeaders });
    } catch {
      return Response.json({ error: "Invalid request or response" }, { status: 400, headers: corsHeaders });
    }
  }
};
