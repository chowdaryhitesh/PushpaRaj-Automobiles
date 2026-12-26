# Contributing

Thank you for contributing to **PushpaRaj Automobiles**. Because this is a proprietary client project, all contributions remain subject to the project owner's terms and review.

## Branching & Pull Requests

1. Create a focused feature or fix branch from `main` (or `master`).
2. Keep changes minimal, cohesive, and aligned with existing Kotlin / Jetpack Compose / Firestore patterns.
3. Open a Pull Request using `.github/pull_request_template.md`.
4. Ensure CI passes (`:app:testDebugUnitTest`, `:app:lintDebug`, and `:app:assembleDebug`).

## Local Verification

Run Android tests, lint, and debug build:

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

If you modified `firestore.rules`, `firestore.test.js`, or `FirestoreWorkshopMappers.kt`, also run the Firestore emulator test suite:

```bash
firebase emulators:exec --only firestore "node --test firestore.test.js"
```

## Coding & Safety Guidelines

- **No secrets or PII:** Never commit `google-services.json`, keystores, real email addresses, phone numbers, or plaintext staff PINs.
- **Locale safety:** Always pass `Locale.ENGLISH` for numeric/date formatting in invoices, PDFs, and logs.
- **Audit integrity:** Treat `stock_movements` as append-only; record compensating adjustments instead of mutating or deleting history.
- **Workflow guards:** Enforce authorization checks in both the domain/ViewModel layer and `firestore.rules`.
- **Financial precision:** Round currency values in integer paise (`roundToLong()`) to avoid floating-point formatting artifacts.
