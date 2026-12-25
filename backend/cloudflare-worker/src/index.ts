const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization",
  "Content-Type": "application/json; charset=utf-8"
};

export default {
  async fetch(request, env) {
    if (request.method === "GET" && new URL(request.url).pathname === "/health") {
      return Response.json({ service: "QuizAI", status: "online", configured: Boolean(env.GEMINI_API_KEY) }, { headers: corsHeaders });
    }
    if (request.method === "OPTIONS") return new Response(null, { headers: corsHeaders });
    if (request.method !== "POST") {
      return Response.json({ error: "Method not allowed" }, { status: 405, headers: corsHeaders });
    }
    if (!env.GEMINI_API_KEY) {
      return Response.json({ error: "Backend is not configured" }, { status: 503, headers: corsHeaders });
    }

    try {
      const body = await request.json();
      const image = body.imageBase64?.trim();
      const rawText = body.rawText?.trim() || "";
      const question = body.question?.trim() || "";
      if (!image && !question && !rawText) {
        return Response.json({ error: "A screenshot or question text is required" }, { status: 400, headers: corsHeaders });
      }
      if (image && image.length > 8_000_000) {
        return Response.json({ error: "Screenshot is too large; please capture a smaller screen" }, { status: 413, headers: corsHeaders });
      }

      const mimeType = body.mimeType === "image/png" ? "image/png" : "image/jpeg";
      const instructions = [
        "You are a precise multiple-choice quiz assistant. Read the screenshot directly; the text may be Persian, Arabic, English, or mixed.",
        "Identify the complete question and all visible answer choices from the image. Use the supplied OCR text only as a hint; the screenshot is the primary source.",
        "Choose only among the visible answer choices. Return optionLabel exactly as printed (for example الف, ب, پ, ت or A, B, C, D or 1, 2, 3, 4).",
        "If the image is not a multiple-choice question, is unreadable, or evidence is insufficient, set optionLabel to UNKNOWN and confidence below 0.35. Never invent an option.",
        "Return only JSON with keys optionLabel, answerText, explanation, confidence, optionBounds. confidence must be a number from 0 to 1.",
        "optionBounds must be the bounding rectangle around the selected answer choice in screenshot coordinates normalized to 0..1000: {left, top, right, bottom}. Estimate tightly around the full answer row/card. If no reliable choice is selected, return optionBounds as null.",
        "OCR text hint: " + (rawText || question || "No local OCR text available."),
        "Parsed options hint: " + JSON.stringify(body.options || [])
      ].join("\n");

      const parts = [{ text: instructions }];
      if (image) parts.push({ inlineData: { mimeType, data: image } });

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
              contents: [{ role: "user", parts }],
              generationConfig: { responseMimeType: "application/json", temperature: 0.1 }
            })
          }
        );
        data = await upstream.json().catch(() => ({}));
        if (upstream.ok) break;
        // A 503 is usually temporary model capacity pressure. Fall back to the full Flash model.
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
      return Response.json({
        optionLabel,
        answerText: String(answer.answerText || ""),
        explanation: String(answer.explanation || ""),
        confidence: Math.max(0, Math.min(1, confidence)),
        optionBounds: answer.optionBounds && [answer.optionBounds.left, answer.optionBounds.top, answer.optionBounds.right, answer.optionBounds.bottom].every((v) => Number.isInteger(v) && Number(v) >= 0 && Number(v) <= 1000)
          ? answer.optionBounds
          : null
      }, { headers: corsHeaders });
    } catch {
      return Response.json({ error: "Invalid request or response" }, { status: 400, headers: corsHeaders });
    }
  }
};
