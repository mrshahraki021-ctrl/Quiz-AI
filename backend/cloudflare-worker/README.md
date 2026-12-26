# QuizAI analysis backend

The Android app runs OCR on the device and sends **text only** (question and options with their positions). No screenshots are sent or stored.

- Request: `POST /` with `question`, `rawText`, `options[]`; at most 16 KB; at least two options.
- Rate limit: 20 requests per minute per IP (`RATE_LIMITER` binding). It is approximate and per Cloudflare location. Without the binding the Worker answers 503. CORS is not protection.
- Models: a primary and a fallback; empty, incomplete or malformed output also falls back.
- Test: `npm install && npm test`
- Secret: `npx wrangler secret put GEMINI_API_KEY`
- Deploy (Wrangler 4.36+): `npx wrangler deploy`
