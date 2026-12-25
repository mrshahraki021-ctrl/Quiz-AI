# QuizAI analysis backend

This Worker keeps the Gemini API key off-device and out of Git.

## Deploy
1. Create a Cloudflare Worker named quizai-analysis.
2. Run `npx wrangler secret put GEMINI_API_KEY` and enter the key interactively.
3. Deploy with `npx wrangler deploy`.
4. Configure Android build property QUIZAI_API_URL to the deployed HTTPS Worker URL.

The first endpoint accepts extracted text and answer options. Persian OCR and multimodal screenshot analysis are not yet included; the Android bundled ML Kit Latin model does not recognize Persian. Never commit the API key.
