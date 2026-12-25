# QuizAI

An Android-native Kotlin assistant that helps interpret quiz screens and presents an answer suggestion in an in-app floating panel or an on-screen highlight.

## Current status

**Milestone 0 — project scaffold.** This repository currently contains the Android application skeleton and a minimal Compose home screen. Screen capture, OCR, Gemini integration, and overlay positioning are not implemented yet.

## Planned architecture

- **Capture:** Android MediaProjection, started only after explicit user consent.
- **Recognition:** on-device OCR (ML Kit) with image/context analysis where useful.
- **AI:** Gemini API through a secure backend. Do not embed a production API key in the APK or commit secrets.
- **Presentation:** an in-app answer panel and, when the user grants Android's special overlay permission, a separate floating overlay.
- **Validation:** show confidence/uncertainty and avoid marking an answer when the question or options cannot be read reliably.

## Requirements

- Android Studio with a compatible Android SDK
- JDK 17
- Android device or emulator (Android 8.0 / API 26 or newer)

Open this repository in Android Studio and allow Gradle sync. The first scaffold commit intentionally does not include a Gradle wrapper; Android Studio can import the Gradle project and generate/configure the wrapper.

## Security and privacy

Screen capture must be visibly user-initiated and stoppable. Captured frames should be processed only for the quiz-assistance feature, transmitted only after clear user action/consent, and not retained longer than necessary. Never commit API keys, signing keys, or personal data.

## Development workflow

Work on a feature branch, build and test on a real device, then merge into `main` only after successful verification.

## Continuous integration

GitHub Actions runs a debug APK build on pushes to `main` and `feature/**`, on pull requests targeting `main`, and on manual workflow dispatch. The generated APK is uploaded as a workflow artifact for 14 days.

Open the repository's **Actions** tab, select **Android CI**, and download the `QuizAI-debug` artifact after a successful run.
