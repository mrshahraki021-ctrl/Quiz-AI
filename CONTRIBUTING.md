# Contributing to QuizAI

Thank you for your interest in improving QuizAI! Contributions of code, tests, documentation, bug reports, and thoughtful feature proposals are welcome.

## Before you start

- Read the [README](README.md) to understand the supported scope and current architecture.
- QuizAI currently targets **Football Quiz – Major (offline text quiz mode)**. Please do not assume other quiz modes are supported.
- Check [open issues](https://github.com/mrshahraki021-ctrl/Quiz-AI/issues) before starting substantial work. For a new feature or larger refactor, open an issue first so we can agree on the approach.

## Development setup

- Android Studio with Android SDK 36
- JDK 17
- Gradle 8.13

Clone the repository, open it in Android Studio, sync Gradle, then build:

```bash
./gradlew :app:assembleDebug
```

On Windows:

```powershell
.gradlew.bat :app:assembleDebug
```

The Cloudflare Worker backend is in `backend/cloudflare-worker`. Configure provider credentials as server-side secrets. Never commit API keys, signing keys, tokens, or private user data.

## Pull request process

1. Fork the repository and create a focused branch from `main`.
2. Make the smallest coherent change that addresses the issue.
3. Add or update tests when practical.
4. Build the debug APK with `:app:assembleDebug`.
5. For changes affecting capture, OCR, overlays, permissions, networking, or lifecycle behavior, describe the device/Android version and manual test results. Test on a physical device when possible.
6. Update documentation if behavior or setup instructions change.
7. Open a pull request against `main`. Link the related issue and include:
   - What changed and why
   - How it was tested
   - Screenshots or a short recording for UI changes
   - Known limitations or follow-up work

## What makes a good contribution?

- OCR accuracy and robust question/choice extraction
- Lower latency and better network reliability
- Accessibility and localization
- Floating-panel usability and visual polish
- Automated tests and reproducible bug reports
- Clear documentation and developer experience

## Code and review expectations

- Keep changes focused and readable.
- Avoid unrelated formatting or refactoring in feature PRs.
- Preserve the user-triggered capture model: no continuous screen scanning or automatic quiz submission without prior discussion.
- Do not introduce secrets or collect unnecessary screen content.
- Be respectful and constructive in discussions.

## Questions

If you are unsure where to begin, open an issue with the `question` label. Small, well-scoped first contributions are especially appreciated.
