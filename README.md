# PushpaRaj Automobiles — Automobile Workshop Management System (Client Approval Prototype)

An interactive Android application prototype designed for demonstrating complete automobile repair workshop operations to a workshop owner. Built in native Android (Kotlin + Jetpack Compose + Material 3) with an iOS-inspired Deep Navy visual language, local SQLite (Room) persistence, live Android PDF generation (`PdfDocument` + `PdfRenderer`), and zero-permission Photo Picker & Dialer integration.

## Demo Staff PINs
- **Admin / Owner (Vikram Deshmukh):** `1234`
- **Receptionist / Staff (Ananya Rao):** `2345`
- **Mechanic / Technician (Ramesh Naidu):** `3456`
- **Mechanic / Technician (Imran Khan):** `4567`

> Quick role-switching is also available from the Login screen, Dashboard top bar, and More menu.

## Implemented Features
- **3-Role Navigation & Permissions:** Admin, Receptionist, and Mechanic with tailored iOS-style bottom navigation bars and strict workflow guards.
- **Frictionless Walk-In Job Creation:** Live customer name search & reuse without mandatory pre-registration, multi-vehicle auto-fill, returning vehicle service history, and multi-photo inspection upload (Camera, Photo Picker, preview, retake, delete).
- **8-Stage Workflow Timeline & Guards:** Assigned, Inspection, Waiting for Approval, Repair in Progress, Waiting for Parts, Repair Completed, Ready for Delivery, Delivered (plus Admin-only Cancelled history preservation).
- **Inspection & Repair Photo Gallery:** 7 structured photo categories with timestamps, uploader identity, full-screen preview, and Admin toggle for mandatory Before/After repair photos.
- **Estimates, Customer Approval & Extra-Cost Tolerance Guard:** Manual labour & spare parts entry, configurable GST (CGST+SGST / IGST), customer approval/rejection/revision tracking, and automated tolerance check (e.g., ₹5,000 + 10% = ₹5,500 max; excess blocked until a Revised Estimate is approved, preserving original & revised approvals).
- **Inventory & Parts Workflow:** Purchase vs. Selling prices, low-stock alerts, suppliers, purchase & stock adjustment entries, movement history, mechanic parts requests (no stock deduction on request), Admin approval & issuance (stock deducted on issue), usage tracking, and unused part returns.
- **GST Invoicing & Manual Payments:** Auto-populated selling prices, configurable GST, advance/partial/full manual payments (Cash, UPI, Card, Bank Transfer), payment history, and balance tracking.
- **Real Downloadable & Shareable PDFs:** Printable Job Card PDF (with embedded inspection photos) and Tax/Service Invoice PDF with live in-app preview, Save to Downloads, and Android Share Sheet.
- **Dashboards, 4 Reports, Notifications & Settings:** Business Overview (Today's/Monthly Revenue, Outstanding, Spare-Parts Cost, Estimated Gross Profit), Workshop Operations, 4 agreed Reports with date filters & charts, Role Notification Centre, and Workshop/GST/Tolerance/PIN settings.

## Simulated Prototype Scope
- Runs locally with pre-seeded fictional Indian workshop data persisted in Room SQLite (`Reset Demo Data` available in More).
- Role authentication uses local staff PINs rather than a production cloud auth server.
- All payments and customer approvals are recorded manually by staff (no live payment gateway, SMS, WhatsApp, or email integration).

## Build Instructions
```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```
Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`
