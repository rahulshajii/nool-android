# Nool (നൂൽ) — Smart Tailoring Assistant (Firebase Edition)

**Every stitch, beautifully organised.**

Nool is a native Android personal tailoring and stitching notebook built in **Kotlin, Jetpack Compose, Material 3, Firebase Authentication (Google Sign-In via Credential Manager), Cloud Firestore (with persistent offline disk cache), DataStore, and WorkManager** for home-based tailors in Kerala. It features **Malayalam (default)** and **English** localization, private cloud sync per Google account, offline editing for synced records, and AES-256-GCM encrypted backup export/import.

---

## Firebase Backend Architecture

- **Authentication**: Firebase Auth with **Google Sign-In via Jetpack Credential Manager** (`GetSignInWithGoogleOption` interactive sign-in + `GetGoogleIdOption` silent auto-sign-in). All Firestore listeners and UI are gated behind an authenticated `FirebaseUser` and keyed strictly by `uid`.
- **Cloud Firestore (Authoritative Database)**:
  - Uses the provisioned named database configured in `app/src/main/res/values/firebase_applet_config.xml` (`R.string.firestore_database_id`) with 100 MiB persistent disk caching (`PersistentCacheSettings`).
  - Strictly owner-isolated under `users/{uid}/...` across 16 typed collections/documents (`profile`, `businessSettings`, `customers`, `wearers`, `garmentTypes`, `measurementTemplates`, `measurementSets`, `orders`, `orderItems`, `statusHistory`, `payments`, `expenses`, `designImages`, `reminders`, `workLogs`, `importJobs`).
  - **Security Rules (`/firestore.rules`)**: Zero-trust default-deny, owner-only `request.auth.uid == uid`, strict key allowlists, field type/length/bound validation, immutable `measurementSets`, `statusHistory`, `payments`, and `workLogs`, optimistic concurrency (`version == existing.version + 1`) on mutable orders/items/expenses, and relational `existsAfter`/`getAfter` integrity checks.
  - **Composite Indexes (`/firestore.indexes.json`)**: Predefined for status/dueDate, customer/createdAt, wearer/garmentType/revisionNumber, and financial date-range queries.
  - **Honest Sync Status**: Reads real Firestore `SnapshotMetadata` (`hasPendingWrites`, `isFromCache`) + `ConnectivityManager` to display `Synced`, `Saved on this device – waiting to sync`, `Offline`, or `Sync failed – action required`.
- **Offline & Conflict Semantics**:
  - Previously synced customers, measurements, orders, receipts, and expenses remain readable and editable offline.
  - Refunds and payment reversals require an online Firestore transaction to verify the live server balance and prevent double-reversals or over-refunding.
- **Cloth & Design Photos (Free-Tier / Device-Only Default)**:
  - Photos are stored in UID-isolated app-private storage (`files/design_images/<uid>/`) and clearly labeled **"On this phone only"** in the UI.
  - Optional `/storage.rules` is included in the repo if you later upgrade Firebase to Blaze and enable Cloud Storage photo sync.
- **Encrypted Backup, Non-Destructive Cloud Import & Legacy Migration**:
  - **Export**: Exports live Firestore records + UID-isolated local photos into a checksum-verified ZIP with optional **AES-256-GCM + PBKDF2WithHmacSHA256** encryption, recording whether the snapshot was `server_confirmed` or `local_cache`.
  - **Non-Destructive Cloud Import**: Imports missing records from a validated `.noolbak`/`.zip` archive into `users/{uid}` using deterministic IDs without overwriting or deleting existing cloud documents.
  - **One-Time Legacy Migration**: If records exist in an earlier local Room install, Sync & Backup offers an explicit one-tap copy into the signed-in Google cloud account without deleting the local copy.

---

## Core Tailoring Features

- **Customers & Family Wearers**: Malayalam/English search, duplicate phone/name warning, archive (soft-delete only), default "Self" wearer + family wearers, direct call and WhatsApp shortcuts.
- **Versioned Measurement Book**: Default Kerala garment templates (Blouse, Churidar, Kurti, Petticoat, Alterations, Other), exact integer-micrometer storage for lossless inch/cm switching and `¼`, `½`, `¾` shortcuts, immutable version history, comparison view, and stale-measurement warning.
- **Multi-Item Orders & Workflow**: Unique cloth tags (`NOOL-2026-XXXXXX`), `RECEIVED → CUTTING → STITCHING → TRIAL_OR_ALTERATION → READY → DELIVERED` + `CANCELLED` with explicit settlement, immutable measurement snapshots, and audit history.
- **Append-Only Paise Payment Ledger & Expenses**: Advance, partial, final receipts, online-verified refunds and reversals, overpayment confirmation, expense tracking, financial reports, and UTF-8 CSV export.
- **Delivery Calendar, WorkManager Reminders & Local Helpers**: Month/Agenda calendar, offline-safe delivery reminders rebuilt from synced orders and preserved across reboot, WhatsApp message templates (never including private body measurements), rule-based workload estimator, Malayalam voice order parser, and spoken daily summary.

---

## Build, Rules & Test Verification

```bash
# Run Firestore security rules unit tests against local emulator
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js

# Run pure JVM domain unit tests
./gradlew :app:testDebugUnitTest --tests "com.example.NoolDomainUnitTest" --tests "com.example.ExampleUnitTest"

# Build debug APK
./gradlew :app:assembleDebug
```

### Physical Device Verification Checklist
After installing the debug APK on a physical Android phone with Google Play Services:
1. Sign in with Google via Credential Manager and verify default garment templates appear.
2. Add a customer, measurement revision, order, and payment; verify the Home sync pill transitions to **Synced**.
3. Toggle Airplane Mode, create a customer/order offline (badge shows **Saved on this device – waiting to sync**), reconnect, and confirm sync completes.
4. Sign in with the same Google account on a second device (or after reinstalling) to verify cloud recovery.
5. Verify hardware flows: camera capture, Photo Picker, WhatsApp sharing, notification reminders, Malayalam speech recognition, and Malayalam TTS.
