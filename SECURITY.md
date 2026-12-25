# Security Policy

## Supported version

Security reports for the latest public release and the current `main` branch are welcome.

## Reporting a vulnerability

Please do not publish exploitable vulnerabilities, API keys, credentials, personal information, or sensitive screen captures in public issues.

Use GitHub's private vulnerability reporting feature for this repository if it is enabled. If private reporting is unavailable, contact the repository maintainer privately through the GitHub profile and include:

- A concise description of the issue
- Steps to reproduce
- Potential impact
- A suggested mitigation, if known

Please allow time for investigation and a fix before publicly disclosing a vulnerability.

## Security-sensitive areas

QuizAI uses Android screen capture, overlay permissions, OCR, a remote analysis backend, and server-side provider credentials. Never commit secrets or real user screen contents.
