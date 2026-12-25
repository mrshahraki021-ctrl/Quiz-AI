# QuizAI analysis backend

The Cloudflare Worker keeps the Gemini API key off-device and out of the Android APK and Git repository. It accepts a compressed screenshot and optional OCR hints, then uses Gemini vision to read Persian, Arabic, English, and mixed-language quiz screens.

## Deploy

1. Create a Cloudflare Worker named `quizai-analysis`.
2. Store the key as a Worker secret: `npx wrangler secret put GEMINI_API_KEY`.
3. Deploy from this directory with `npx wrangler deploy`.
4. Build Android with the Worker HTTPS URL:
   `gradle :app:assembleDebug -PQUIZAI_API_URL=https://YOUR-WORKER.workers.dev`

Never put the Gemini key in Android resources, Gradle properties committed to Git, or source code.

## Request

The Android app sends `imageBase64` (JPEG), `mimeType`, and optional OCR hints/options. The Worker sends the screenshot to Gemini using inline image data. If local OCR cannot read Persian, vision analysis still proceeds from the screenshot.

The Worker does not store screenshots. Requests are processed in memory and forwarded to the configured Gemini model.
