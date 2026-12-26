# QuizAI v0.7.0 RC3 validation

This branch is an isolated validation target for the v0.7.0 release candidate.

The source archive `QuizAI-v0.7.0-rc3-source.zip` is extracted by the Android CI workflow before validation. The workflow runs unit tests and assembles a debug APK. The extracted source is committed to this branch only after the validation job succeeds.

No changes are merged into `main`, and no Cloudflare Worker deployment or public release is performed as part of this validation.
