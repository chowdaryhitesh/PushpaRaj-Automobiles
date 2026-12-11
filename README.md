# PushpaRaj Automobiles — Automobile Workshop Management System (Client Approval Prototype)

An interactive Android application prototype designed for demonstrating complete automobile repair workshop operations to a workshop owner. Built in native Android (Kotlin + Jetpack Compose + Material 3) with an iOS-inspired Deep Navy visual language, local SQLite (Room) persistence, live Android PDF generation (`PdfDocument` + `PdfRenderer`), and zero-permission Photo Picker & Dialer integration.

## Default Staff PINs
- **Admin / Owner:** `1234`
- **Receptionist / Staff:** `2345`
- **Mechanic / Technician:** `3456`

> Quick role-switching is also available from the Login screen, Dashboard top bar, and More menu.

## Implemented Features
- **3-Role Navigation & Permissions:** Admin, Receptionist, and Mechanic with tailored iOS-style bottom navigation bars and strict workflow guards.
- **Frictionless Walk-In Job Creation:** Live customer name search & reuse without mandatory pre-registration, multi-vehicle auto-fill, returning vehicle service history, and multi-photo inspection upload (Camera, Photo Picker, preview, retake, delete).
- **8-Stage Workflow Timeline & Guards:** Assigned, Inspection, Waiting for Approval, Repair in Progress, Waiting for Parts, Repair Completed, Ready for Delivery, Delivered (plus Admin-only Cancelled history preservation).
- **Inspection & Repair Photo Gallery:** 7 structured photo categories with timestamps, uploader identity, full-screen preview, and Admin toggle for mandatory Before/After repair photos.
- **Estimates, Customer Approval & Extra-Cost Tolerance Guard:** Manual labour & spare parts entry (inventory + custom parts), configurable GST (CGST+SGST / IGST), customer approval/rejection/revision tracking, and automated tolerance check.
- **Inventory & Parts Workflow:** Purchase vs. Selling prices, low-stock alerts, suppliers, purchase & stock adjustment entries, movement history, searchable & custom spare parts requests (no stock deduction on request), Admin approval/issuance/quick-restock (stock deducted on issue), usage tracking, and unused part returns.
- **Admin QC Completion & Pending Approvals Hub:** Dedicated "Needs Your Approval" queue on the Admin Dashboard for pending part requests and QC completion approvals before delivery.
- **GST Invoicing & Manual Payments:** Auto-populated selling prices, configurable GST, advance/partial/full manual payments (Cash, UPI, Card, Bank Transfer), payment history, and balance tracking.
- **Real Downloadable & Shareable PDFs:** Printable Job Card PDF (with embedded inspection photos) and Tax/Service Invoice PDF with live in-app preview, Save to Downloads, and Android Share Sheet.
- **Dashboards, 4 Reports, Notifications & Settings:** Business Overview, Workshop Operations, 4 Reports with date filters & charts, Role Notification Centre, and Workshop/GST/Tolerance/PIN settings.

## Download Android APK (GitHub Actions)
Every push to `main` or `master` (or manual run from the **Actions** tab) automatically builds **PushpaRaj-Automobiles.apk**:
- **Direct Release Download:** Open your repository's **Releases → PushpaRaj Automobiles — Latest Android APK** and download `PushpaRaj-Automobiles.apk`.
- **Direct URL format:** `https://github.com/<owner>/<repo>/releases/download/latest-apk/PushpaRaj-Automobiles.apk`
- **Workflow Artifact:** Also available under **Actions → Build PushpaRaj Automobiles APK → Artifacts**.

## Local Build Instructions
```bash
./gradlew :app:testDebugUnitTest --tests "com.example.WorkshopDomainUnitTest"
./gradlew :app:assembleDebug
```
Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`
