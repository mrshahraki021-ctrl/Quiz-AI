# Manual QA checklist

Use this checklist before a release or after changes to permissions, OCR, the floating panel or the network code. Record the app version or commit, the device model, the Android version and the date with your results, and file a separate issue for each failure with steps to reproduce it.

## Setup

- [ ] Install a fresh build, or clear the app data, so the run starts from a clean state.
- [ ] Note the device model, Android version and app version or commit.
- [ ] Prepare a sample quiz question on screen in another app, with a question and answer options.

## First launch and permissions

- [ ] Launch the app for the first time and confirm it opens without crashing.
- [ ] Decline the overlay permission and confirm the app explains why it is needed instead of failing silently.
- [ ] Grant the overlay permission and confirm the app recognises it without needing a restart, or tells you to restart.
- [ ] Decline screen capture consent and confirm no capture starts and the app stays usable.
- [ ] Grant screen capture consent and confirm capture only starts when you ask for it.

## OCR and answers

- [ ] Capture the sample question and confirm the recognised text matches the question and options on screen.
- [ ] Try a question with small text and confirm the result is still readable, or that the app reports low confidence.
- [ ] Capture a blank or unrelated screen and confirm the app shows a clear message rather than a made up answer.
- [ ] Confirm the answer panel shows the answer for the captured question.
- [ ] Turn on aeroplane mode, capture again, and confirm the app shows a clear network error and does not hang.

## Floating panel

- [ ] Confirm the floating panel appears over the other app after capture.
- [ ] Drag the panel and confirm it moves smoothly and stays where you leave it.
- [ ] Close or minimise the panel and confirm it disappears.
- [ ] Rotate the device with the panel open and confirm it stays on screen and readable.
- [ ] Switch to another app and back, and confirm the panel state is as expected.

## Regression checks

- [ ] Repeat the capture flow a second time in the same session and confirm it still works.
- [ ] Revoke the overlay permission in system settings, return to the app, and confirm it handles the missing permission gracefully.
- [ ] Force stop and relaunch the app, and confirm it starts cleanly with no stale panel.
