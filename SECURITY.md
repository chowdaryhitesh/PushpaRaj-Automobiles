# Security Policy

## Reporting a Vulnerability

If you discover a security vulnerability in **PushpaRaj Automobiles**, please report it privately to the repository owner or project maintainers rather than opening a public GitHub issue.

Please include:
- A clear description of the issue and affected component(s).
- Steps to reproduce or a proof of concept (avoid using real customer data).
- Potential impact and any suggested remediation.

## Security Expectations for Contributors

- Never commit `google-services.json`, signing keystores (`*.jks`, `*.keystore`, `debug.keystore.base64`), API keys, OAuth secrets, customer PII, real phone numbers, email addresses, or plaintext staff PINs.
- Keep `firestore.rules` fail-closed and run the Firestore emulator rules test suite (`firestore.test.js`) whenever rules or mappers change.
- Never log user PII (`email`, `uid`, `displayName`, `photoUrl`, `tenantId`, provider metadata) to Android Logcat or crash reporters.
- Do not bypass role guards in `WorkshopWorkflowEngine`, `WorkshopViewModel`, or `firestore.rules`.
