# Frequently asked questions

## What does Quiz-AI do?

Quiz-AI is an Android quiz assistant. It reads a question from the screen with OCR and shows an answer in a floating panel, with support for multiple AI providers.

## What do I need to build the app?

Use Android Studio with JDK 17 and Android SDK 34 or newer, as stated in the README. Open the project, let Gradle sync finish, then run the app on a device or emulator.

## Why does the app ask for overlay permission?

The floating answer panel is drawn over other apps, so Android requires the display over other apps permission. Grant it in system settings if the panel does not appear.

## Does Quiz-AI work offline?

OCR runs on the device, but answers from cloud AI providers need a network connection and a valid provider key. Features that use a local model depend on that model being available on the device.

## Where should API keys go?

Keep provider keys out of source control. Enter them through the app settings or your local configuration, and remove them from logs and screenshots before sharing a bug report.

# Troubleshooting

## The floating panel does not appear

- Confirm overlay permission is granted for Quiz-AI.
- Restart the app after granting the permission.
- Check that battery optimisation is not stopping the app in the background.

## OCR reads the question incorrectly

- Increase screen brightness and avoid glare or reflections in the captured area.
- Make sure the whole question and answer options are visible before capture.
- Try a larger font size in the quiz app if the text is small.
- Include the device model and Android version when you report OCR problems, with personal content removed from any sample image.

## Answers fail or time out

- Check the network connection and try again.
- Confirm the selected provider key is valid and has not reached its quota.
- Try another provider if one is configured, to tell whether the problem is provider specific.

## The project does not build

- Confirm JDK 17 is selected in Android Studio.
- Let Gradle sync complete and read the first build error, not only the last line.
- Clean and rebuild only after checking the error, so you do not lose useful output.

## Still stuck

Search existing issues first. If you open a new issue, include the app version or commit, device, Android version, steps to reproduce, expected behaviour, actual behaviour and relevant logs with keys and personal data removed.
