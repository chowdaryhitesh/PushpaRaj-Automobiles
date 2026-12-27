# PushpaRaj Automobiles

A native Android workshop management application for multi-device automobile repair operations, built with **Kotlin**, **Jetpack Compose (Material 3)**, **Firebase Authentication (Google Sign-In via Credential Manager)**, and **Cloud Firestore** real-time sync.

> **Proprietary Client Project Notice:** This repository is a client project. No open-source license is granted. All rights remain with the project owner pending an explicit licensing decision.

## Architecture Overview

- **UI Layer:** Jetpack Compose + Material 3 with role-tailored navigation for **Admin**, **Receptionist**, and **Mechanic** (`app/src/main/java/com/example/ui/`).
- **State & Workflow Layer:** `WorkshopViewModel` coordinates real-time Firestore snapshot streams, serialized write diffs via a coroutine `Mutex`, thread-safe document ID tracking, and `WorkshopWorkflowEngine` for deterministic spare-parts and QC completion transitions.
- **Cloud Auth & Data Sync:**
  - **Firebase Auth + Credential Manager:** Google Sign-In scopes each session by authenticated UID (`app/src/main/java/com/example/auth/GoogleAuthHelper.kt`).
  - **Cloud Firestore:** Real-time multi-device sync under `/users/{uid}` and `/workshops/{workshopId}` with subcollections (`customers`, `vehicles`, `jobs`, `inventory`, `part_requests`, `stock_movements`, `invoices`, `notifications`), mapped natively via `FirestoreWorkshopMappers.kt`.
  - **Security Rules:** Defined in `firestore.rules` (v2) and verified with `@firebase/rules-unit-testing` in `firestore.test.js`.
- **Documents & Media:** In-app PDF Job Cards and Tax/Service Invoices generated via Android `PdfDocument` and previewed via `PdfRenderer` (`PdfDocumentGenerator.kt`).

## Core Features

- **Role-Based Workshop Flows:** Admin, Receptionist, and Mechanic views with explicit workflow guards (customer approval required before repair/invoicing, QC approval before delivery).
- **Walk-In Job Intake & Photos:** Customer reuse, multi-vehicle lookup, structured inspection/repair photo categories, and optional mandatory before/after photo checks on mechanic submission.
- **Estimates, GST & Tolerance Guard:** Manual labour and spare-parts estimates with configurable CGST+SGST or IGST, selective taxability, proportional discounts, revision history, and **post-GST** extra-cost tolerance checks.
- **Inventory & Append-Only Stock Ledger:** Stock is deducted only upon Admin issuance (not request), supports custom/non-stocked part requests, quick restock-and-issue, unused part returns, and records every stock change (including manual edits and clamped adjustments) in an immutable `stock_movements` ledger.
- **Invoicing & Manual Payments:** Auto-populated selling prices, GST calculation, partial/advance/full payment entries (Cash, UPI, Card, Bank Transfer), balance tracking, and downloadable/shareable PDFs.
- **Reports & Analytics:** Daily Business, Revenue, Jobs Summary, and Mechanic Performance views filtered by the selected date range.

## Setup

### 1. Prerequisites

- JDK 21
- Android SDK (compileSdk 36, minSdk 24, targetSdk 36)
- Firebase project with **Google Sign-In** and **Cloud Firestore** enabled
- Node.js 18+ and Firebase CLI (for running Firestore security rules tests and deploying rules)

### 2. Local Firebase Configuration

1. Download your Android app's `google-services.json` from the Firebase Console and place it at `app/google-services.json` (gitignored — **never commit it**).
2. Ensure `app/src/main/res/values/firebase_applet_config.xml` points to your Firestore database ID (matching `firebase.json`).
3. Configure Google Sign-In OAuth client IDs (SHA-1/SHA-256 fingerprints for your debug/release signing keystores).

### 3. Deploy Firestore Security Rules

```bash
firebase deploy --only firestore:rules
```

Global administrator override access in `firestore.rules` requires either:
- Firebase Auth custom claim `{ "admin": true }` (assigned via Firebase Admin SDK), **or**
- A document at `/admins/{uid}` created exclusively via the Firebase Admin SDK or Firebase Console (client writes are denied).

### 4. Workshop Sync Code & Roles

1. Each device signs in with **Google**.
2. The workshop owner taps **Create New Workshop**, generating a cryptographically random `PRA-XXXXXXXX` (12-character) **Workshop Sync Code** and initializing `memberRoles: { "<ownerUid>": "ADMIN" }`.
3. Additional staff tap **Join Existing Workshop** and enter that Sync Code. They are added to `memberUids` with the least-privilege `memberRoles[uid] = "MEMBER"` role and cannot self-escalate.
4. Staff accounts also use in-app 4-digit PINs for quick device hand-off. Configure and distribute staff PINs privately inside the Admin settings screen (default PINs are intentionally not published in this README or release notes).

### 5. GitHub Actions CI Secrets

Configure these repository secrets for `.github/workflows/build-apk.yml`:

| Secret | Purpose |
| --- | --- |
| `GOOGLE_SERVICES_JSON` | Full JSON contents of `app/google-services.json` (validated in CI via `python3 -m json.tool`). |
| `DEBUG_KEYSTORE_BASE64` | Base64-encoded debug keystore so automated APK builds retain a consistent signature for in-place upgrades. If omitted, CI emits a warning and generates an ephemeral keystore. |

## Build & Test Commands

Run unit tests, Android Lint, and assemble the Debug APK:

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`.

Run Firestore security rules unit tests against the local emulator:

```bash
firebase emulators:exec --only firestore "node --test firestore.test.js"
```

## Security Hardening Notes

- Removed hardcoded personal email bypass from `firestore.rules`; global admin checks use custom claim `admin == true` or `/admins/{uid}`.
- Added `memberRoles` authorization helper (`hasWorkshopRole`) with backward-compatible `ownerId` fallback for legacy workshops:
  - Workshop `settings`, `staff`, `suppliers`, and `memberRoles` updates require workshop `ADMIN` or global admin.
  - `stock_movements` is strictly append-only (`allow update, delete: if false`).
  - `jobs`, `invoices`, and `part_requests` deletes require workshop `ADMIN` or global admin; `CANCELLED` jobs and `PAID` invoices (or legacy invoices with recorded payments) cannot be deleted except by a global admin.
  - Newly created workshops require `joinCode` length >= 8 (generated with `SecureRandom`).
- Removed PII (`email`, `displayName`, `photoUrl`, `uid`, `tenantId`, `providerInfo`) from `FirestoreErrorHandler.kt` Logcat output; logs only operation type, exception type, and error code (with bounded debug detail gated on `BuildConfig.DEBUG`).
- Disabled Android Auto Backup (`android:allowBackup="false"`).
- Added `.gitignore` entries for `google-services.json`, `app/google-services.json`, `*.jks`, `*.keystore`, and `debug.keystore.base64`.
- Added an explicit confirmation `AlertDialog` (with acknowledgment checkbox) before clearing workshop cloud data.
- Masked plaintext PINs on the login tiles, profile summary, settings list, and snackbar messages.
- Scoped GitHub Actions default permissions to `contents: read`; `contents: write` is isolated to the `publish-release` job on `push` to `main`/`master`.

## Known Limitations & Cleanup Candidates

### Known Limitations
- **Sequence counters live inside `workshops/{id}.settings`:** Because `settings` updates are now restricted to `ADMIN` / `ownerId`, non-admin Google accounts (`MEMBER`) incrementing `nextJobSequence` or `nextInvoiceSequence` during job/invoice creation will see that root-doc update rejected unless promoted to `ADMIN` or until counters are moved to a dedicated document/transaction.
- **Client-side staff PINs:** Staff role switching uses an in-app 4-digit PIN list stored in the workshop document (`staff[]`), separate from Firebase Auth UIDs. Production deployments requiring strict per-staff isolation should migrate staff identity directly onto Firebase Auth UIDs and `memberRoles` / custom claims.
- **Client-computed invoice `paymentStatus`:** `firestore.rules` validates the `paymentStatus` field and guards legacy invoices with payments, but full tamper resistance requires server-side calculation (e.g., Cloud Functions).
- **COGS fallback heuristic:** `calculateBusinessOverview` falls back to `0.65 * unitSellingPrice` only when a legacy/custom invoice part lacks a recorded `unitPurchasePrice` or matching inventory item.
- **Append-only audit retention on reset:** Clearing workshop operational data intentionally retains `stock_movements` documents because `firestore.rules` forbids deleting them.

### Cleanup Candidates (Left Intact Pending Owner Review)
- `metadata.json` — leftover AI Studio prototype metadata.
- `public/assets/aistudio/` — unused web/prototype image assets.
- `.env.example` — template file from web/AI Studio scaffolding (check whether still needed by Secrets Gradle Plugin defaults before removing).
- `app/src/main/java/com/example/data/WorkshopDatabase.kt` — legacy local Room snapshot persistence layer superseded by Cloud Firestore sync.
