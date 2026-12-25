# QuizAI

<p align="center"><img src="docs/quizai-banner.svg" alt="QuizAI — an on-demand Android quiz assistant" width="100%"></p>

**Download:** [Latest Android APK](https://github.com/mrshahraki021-ctrl/Quiz-AI/releases/latest) · **Contribute:** [Good first issues](https://github.com/mrshahraki021-ctrl/Quiz-AI/issues?q=is%3Aissue+is%3Aopen+label%3A%22good+first+issue%22) · [Contributor guide](CONTRIBUTING.md)

**A fast, on-demand Android assistant for Football Quiz – Major.** QuizAI reads the current quiz question when you tap its floating button, analyzes the choices, and displays a suggested answer in a compact overlay.

[![Android CI](https://github.com/mrshahraki021-ctrl/Quiz-AI/actions/workflows/android-ci.yml/badge.svg)](https://github.com/mrshahraki021-ctrl/Quiz-AI/actions/workflows/android-ci.yml)

## Highlights

- **Tap-to-scan workflow:** no continuous screen monitoring or automatic question submission.
- **On-device text recognition:** uses Google ML Kit OCR to read the question and answer choices.
- **Floating answer panel:** keeps the suggested answer visible while you use the quiz app.
- **Answer highlighting:** briefly marks the selected option, then leaves the answer in the floating panel.
- **Request protection:** ignores repeated taps while a request is processing to prevent overlapping requests.
- **Transient error retry:** retries selected temporary network/gateway failures once.
- **Answer cache:** local/edge caching can return previously verified answers faster.
- **Timing details:** shows OCR, network, server, and total processing timings.

## Current release

- Version: **0.6.4**
- Android package: `com.quizai`
- Minimum Android version: **Android 8.0 (API 26)**
- Target SDK: **36**
- Status: tested by the project maintainer on a physical Android device.

> QuizAI is currently focused on **Football Quiz – Major (offline text quiz mode)**. Other quiz formats and image-based/online modes are not claimed to be supported.

## Download

Download **[QuizAI v0.6.4 for Android](https://github.com/mrshahraki021-ctrl/Quiz-AI/releases/download/v0.6.4/QuizAI-v0.6.4.apk)**, or browse the [Releases page](https://github.com/mrshahraki021-ctrl/Quiz-AI/releases) for all versions.

For development builds, open [GitHub Actions](https://github.com/mrshahraki021-ctrl/Quiz-AI/actions), choose the latest successful **Android CI** run, and download its `QuizAI-debug-*` artifact. CI artifacts are temporary and expire; use Releases for stable downloads.

## How it works

1. Open Football Quiz – Major and navigate to a question.
2. Start QuizAI and grant Android's screen-capture and overlay permissions when prompted.
3. Tap **Detect & Answer** in the floating panel.
4. QuizAI captures the current screen only after that tap, extracts the question and choices, and sends the structured text to its configured backend.
5. The suggested answer appears in the floating panel. The option highlight fades automatically.

The app does not intentionally run continuous OCR or queue repeated capture requests while an answer is being processed.

## Build from source

Requirements:

- Android Studio with Android SDK 36
- JDK 17
- Gradle 8.13

Open the project in Android Studio and run the `:app:assembleDebug` Gradle task.

The backend is a Cloudflare Worker in `backend/cloudflare-worker`. Configure the Gemini API key as a Cloudflare secret; **never commit API keys, signing keys, or credentials**. The app's backend URL can be overridden with the Gradle property `QUIZAI_API_URL`.

## Privacy and security

- Screen capture is user-initiated through Android's MediaProjection permission flow.
- Recognized question text and choices are sent to the configured QuizAI backend for answer analysis.
- Do not use the app with private messages, personal information, or other sensitive on-screen content.
- The backend uses a server-side Gemini API key; no production AI key should be embedded in the APK or source repository.
- Review the backend configuration and provider terms before deploying your own instance.

## Contributing

Community improvements are welcome! Start with the [contributor guide](CONTRIBUTING.md), browse [good first issues](https://github.com/mrshahraki021-ctrl/Quiz-AI/issues?q=is%3Aissue+is%3Aopen+label%3A%22good+first+issue%22), or open a [new issue](https://github.com/mrshahraki021-ctrl/Quiz-AI/issues/new/choose). Before opening a pull request:

1. Open an issue describing the bug or proposed improvement.
2. Keep changes focused and explain how they were tested.
3. Build the debug APK with `:app:assembleDebug`.
4. For Android behavior changes, test on a real device when possible.
5. Open a pull request against `main` with a clear summary and test results.

Useful contributions include OCR accuracy, latency and reliability improvements, accessibility, localization, UI polish, automated tests, and documentation.

## Bug reports and ideas

Please read the [security policy](SECURITY.md) before reporting security-sensitive issues. Use [GitHub Issues](https://github.com/mrshahraki021-ctrl/Quiz-AI/issues) to report bugs or suggest features. Please include your Android version, quiz mode, reproduction steps, and relevant logs—never include API keys or personal screen content.

## License

QuizAI is released under the [MIT License](LICENSE). You may use, modify, distribute, and sublicense the software subject to the license terms.

## Project

- Source code: https://github.com/mrshahraki021-ctrl/Quiz-AI
- Issues: https://github.com/mrshahraki021-ctrl/Quiz-AI/issues
- Pull requests: https://github.com/mrshahraki021-ctrl/Quiz-AI/pulls
- Releases: https://github.com/mrshahraki021-ctrl/Quiz-AI/releases

---

Built with Kotlin, Jetpack Compose, Google ML Kit, and Cloudflare Workers.
