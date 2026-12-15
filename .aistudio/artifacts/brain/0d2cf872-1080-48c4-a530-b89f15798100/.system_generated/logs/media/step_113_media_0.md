# NOOL — Smart Tailoring Assistant | Firebase Edition
## Master implementation prompt for Google AI Studio (Android Build mode)

> Build a real, working, native Android application from the following specification. Treat this document as the product requirements, UI design direction, architecture specification and acceptance criteria. Implement the application in the current project, not merely a plan, wireframe, website or collection of code snippets.

## 1. Role and objective

Act as a senior Android engineer, UX designer, database architect and QA engineer. Build **Nool (നൂൽ)**, a personal tailoring and stitching management application for my mother, a home-based tailor in Kerala, India. She should be able to replace her handwritten stitching notebook with a simple, reliable application on her Android phone.

Tagline: **Every stitch, beautifully organised.**

The application must help her remember customer measurements, identify cloth bundles, manage stitching orders, track delivery dates, record payments, and understand her income. Assume one tailor, one primary phone and limited technical experience. Prioritize ease of use, data integrity, privacy and offline functionality over decorative features or artificial intelligence.

Do not assume she is comfortable with English or complex forms. Make the initial secure account setup a one-time guided step, with a remembered session thereafter. Default to Malayalam on first launch, with a clearly visible English option. Use friendly, natural language, not technical terminology.

## 2. Non-negotiable implementation requirements

- Generate a native Android app using **Kotlin, Jetpack Compose and Material 3**. Do not generate React, Flutter, a PWA, a WebView wrapper or a web dashboard.
- Use a standard single-activity, single-app-module Gradle project, compatible with Google AI Studio's Android platform. Use Kotlin DSL and compatible stable dependencies available in the build environment.
- Use MVVM, repositories, ViewModels, Kotlin coroutines, StateFlow, lifecycle-aware state collection, Navigation Compose and Firebase Android SDKs. Use DataStore for device preferences and a small Room database only if needed for durable local drafts, pending photo uploads and reminder scheduling. Keep the architecture simple; manual dependency injection is acceptable.
- Use Cloud Firestore as the authoritative database, with its Android persistent offline cache enabled. Previously loaded records and supported queued writes must remain available offline after the initial sign-in and synchronization. Never claim uncached records or unsynchronized data are backed up.
- Firebase Authentication and Cloud Firestore are mandatory for real business data. Use a persistent authenticated owner session; first login, new-device recovery and server synchronization require internet. Gemini, a custom backend, Cloud Functions and paid services are not required. Request approval before enabling billing or optional services.
- Aim for Android 8.0+ (API 26) if supported by the build environment. Use a compatible target/compile SDK and handle newer Android permission and background-execution requirements. Explain any necessary SDK change.
- Use real database CRUD and business logic, not hardcoded dashboard numbers or in-memory lists. All visible core actions must work. Do not include dead buttons, fake success messages, fabricated AI results or placeholder screens in a release-ready build.
- Store monetary amounts as integer paise, dates as appropriate date/time types, and measurements with explicit units. Do not use floating-point arithmetic for money.
- Provide a clean, buildable source project, README and testing instructions. Make the debug APK installable on a physical Android phone using the available AI Studio device-install workflow or Android Studio.

## 3. Product scope and implementation order

Implement and verify each milestone before expanding the next. Continue implementing rather than stopping after describing the plan. If the platform prevents an optional capability, leave the core app functional and document the exact limitation. Do not silently substitute a web app.

| Milestone | Deliverables | Priority |
| --- | --- | --- |
| A | App shell, localization, Firebase provisioning, authentication, security rules, customers, wearers, measurement book | Required |
| B | Orders and order items, statuses, search, delivery calendar, payments, live dashboard | Required |
| C | Local reminders, design photos, WhatsApp sharing, expenses, reports, backup and restore, accessibility | Required |
| D | Workload estimation, manual cloth tags, local voice entry when supported, audio summary | Enhancement after core passes |
| E | QR scanning, handwritten notebook extraction, optional AI and additional advanced integrations | Future/optional; do not enable automatically |

## 4. Visual design system and UX

Design a warm, modern, minimal mobile experience inspired by a tailor's notebook and fabric textures, not an enterprise dashboard. Use original branding and a simple spool-of-thread or needle-and-thread vector icon. No remote stock images are needed.

### Visual identity

- App name: Nool / നൂൽ
- Primary forest green: `#365744`
- Light sage: `#E7EDE3`
- Warm cream background: `#F8F5EF`
- Sand accent: `#F7E7D3`
- Soft lavender: `#E6E4F3`
- Error/overdue accent: `#B34339`
- Dark text: `#26352C`
- Use high contrast text, rounded 12–20 dp cards, restrained shadows, generous spacing, and a consistent icon style. Support dark mode or a coherent system-theme alternative.
- Use readable Malayalam and Latin typography with Android system fonts or properly licensed bundled fonts. Do not rely on internet font downloads.
- Touch targets at least 48 dp, scalable text, accessibility labels, clear focus order, and status labels in addition to colors. Avoid small icons without text for important operations.
- Use a mobile-first layout, responsive to smaller phones, landscape and large font settings. Prevent keyboard overlap, clipping and horizontal overflow.

### Main navigation

Use a bottom navigation bar with five destinations:

| English | Malayalam |
| --- | --- |
| Home | ഹോം |
| Orders | ഓർഡറുകൾ |
| Customers | ഉപഭോക്താക്കൾ |
| Calendar | കലണ്ടർ |
| More | കൂടുതൽ |

More contains measurement templates, payments, expenses, reports, settings, backups and help. Measurements must also be directly accessible from Home and each customer profile.

Use a consistent primary **+ New Order / പുതിയ ഓർഡർ** action. Use one-column forms with clear field labels and helpful validation. Support quick actions, saved defaults, and automatic prefill wherever safe. Never silently save incorrect inferred information.

### First launch

1. Welcome screen with language choice (Malayalam / English).
2. Sign in securely using Firebase Authentication. Use Google Sign-In as the primary option supported by AI Studio; support email/password only if configured and tested. Explain first-time internet requirements and private cloud storage in Malayalam and English.
3. Optional tailor/business name, working days and default currency INR. Restore existing records for the same Firebase UID, or open an empty dashboard with an obvious first-order action. Do not insert fake customers into the real database. Offer an explicitly labeled demo mode or sample-data import only if it is kept separate or can be safely removed.

Localize every visible string, including errors, notifications, forms, status labels, accessibility descriptions and empty states. Use Android string resources (`values` and `values-ml`) and appropriate locale switching. Confirm that Malayalam translations are natural and consistent; provide editable resources for corrections by a native speaker.

## 5. Screen requirements

### 5.1 Home dashboard

Display a friendly greeting, today's date, and live cards for:

- Active/pending orders (exclude delivered and cancelled).
- Garment items due today that are not delivered or cancelled.
- Completed/ready work (clearly label the selected status and counting unit).
- Total outstanding customer payments (net non-cancelled receivables with any cancellation settlement handled explicitly).

Add prominent New Order, Customers, Measurements and Voice Entry (only if implemented) actions. Show today's deliveries and overdue orders, with customer name, garment, quantity, due date and status. Tap any card to open a correctly filtered list. Show recent orders and a short daily work summary. All counts must update immediately when records change.

### 5.2 Customers and family members

- Add, search, edit, archive and view customers. Required: name; optional: phone number, address, notes. Support Indian numbers and international `+` numbers without requiring a phone for an in-person customer.
- Warn about possible duplicate names/phone numbers but allow legitimate duplicates after confirmation.
- A customer can have multiple wearers (self, daughter, son, etc.). Create a default self wearer for convenience; store separate measurements for each wearer.
- Customer detail tabs/sections: contact, wearers and measurements, order history, payment history, and outstanding balance.
- Search by name (Malayalam or English), phone, order number and optionally wearer name. Avoid requesting full contacts permission.
- Offer dialer and WhatsApp shortcuts only when a valid number is present. Never place calls or send messages automatically.

### 5.3 Digital measurement book

Provide editable garment-specific measurement templates. Start with these examples, but allow the tailor to add, rename, reorder or hide fields without losing historical records.

| Garment | Initial measurement fields |
| --- | --- |
| Blouse / ബ്ലൗസ് | Bust/chest, waist, shoulder, armhole, sleeve length, sleeve round, front neck depth, back neck depth, blouse length |
| Churidar / ചുരിദാർ | Chest, waist, hip, shoulder, armhole, sleeve length, top length, bottom length, thigh, ankle/bottom round |
| Kurti / കുർത്തി | Bust, waist, hip, shoulder, armhole, sleeve length, neck depth, full length |
| Petticoat / അടിപ്പാവാട | Waist, hip, length, bottom width |
| Alterations / അൾട്ടറേഷൻ | Custom measurements, alteration instructions |
| Other | User-defined fields and notes |

- Inches by default, centimeters optional. Allow decimal measurements and convenient fractional shortcuts (¼, ½, ¾), preserving precision. Store canonical decimal millimeters or a precise equivalent and original input unit when useful. Convert consistently and avoid cumulative rounding errors.
- Each saved measurement set belongs to a wearer and garment type, with measured date, optional notes and version number. Editing creates a new revision; do not overwrite old versions.
- Let the tailor reuse a previous set, compare revisions, or create a new set. Warn if a set is old (configurable threshold), but allow use after confirmation.
- When an order is saved, reference an immutable measurement revision or store an immutable snapshot. Later measurement edits must not change past orders.
- Make fields optional unless specifically required by the tailor; allow partially measured orders with a clear indication. Reject invalid or negative numeric values and warn about unusual values without hardcoding unrealistic body-size limits.

### 5.4 New order flow

Make it possible to create a common repeat-customer order with minimal taps. Use a short guided flow or simple expandable sections:

1. Search/select customer or create a customer inline.
2. Select wearer and garment type; reuse previous measurements or record new ones.
3. Enter garment quantity, stitching rate, delivery date, instructions and optional cloth/design photo. Allow multiple garment items in the same order, with separate wearer, measurements, price and due date for each.
4. Review calculated total and optional advance payment; save the order, items and optional advance in one Firestore batch with stable pre-generated IDs, then show the order number and whether the write is pending or confirmed.

Default received date to today and quantity to 1. Generate a stable UUID for each order and a human-friendly label such as `NOOL-2026-<UUID-derived suffix>` using a sufficiently long random suffix; check for collisions online and never use the label as the primary key. Do not require an offline sequential counter. Allow a simple handwritten cloth tag using that identifier. Do not require a QR printer or scanner.

Order items can have independent deadlines; the order summary shows the next outstanding deadline. Allow a draft when details are incomplete, but validate before confirming an order. Preserve edits through configuration changes; warn before discarding unsaved work.

### 5.5 Orders list and order detail

Filters: All, Pending, In progress, Ready, Delivered, Overdue, Cancelled. Support search, due date sort and newest-first sort. Use clear cards with customer, garment summary, next delivery date, order number, total and payment status.

Item status workflow:

`RECEIVED → CUTTING → STITCHING → TRIAL_OR_ALTERATION (optional) → READY → DELIVERED`

Also support `CANCELLED`. Allow skipping optional stages or correcting an incorrect status with confirmation and history. Overdue is a derived condition, not a manually assigned status. Overall order status is derived from its item statuses; mixed delivered and unfinished items must be labeled partially delivered or in progress, not fully delivered. Payment status is independent of work status.

Order detail includes photos, wearer, measurement snapshot, item status history, due dates, instructions, pricing, payment history and buttons for edit, mark next stage, record payment, and share customer notification. Confirm cancellation or material changes; preserve the history. For cancelled orders, explicitly record agreed charges/refunds and show any amount to return rather than deleting transactions.

### 5.6 Payments and expenses

- Calculate each item as quantity × unit charge, plus explicitly entered extras minus discount (nonnegative total). Allow configurable default rates by garment type, but allow overrides per order. Preserve historic prices when defaults change.
- Allow advance, partial payments and final settlement with date, method (cash, UPI, bank, other) and optional notes. Record individual transactions, not just a mutable paid total.
- Calculate net received = payments minus refunds. Outstanding = max(0, final charge minus net received). Refund due = max(0, net received minus final charge). Confirm overpayment explicitly; never treat it as negative receivables.
- Derive payment status: unpaid, partially paid, paid, refund due (as applicable). Prevent duplicate submissions, negative payments and refunds exceeding eligible received money. Transaction corrections use explicit reversal/refund entries, not silent deletion.
- Expenses include date, category (thread, needles, electricity, machine maintenance, materials, other), amount and notes. Support adding, editing and correcting expense entries.
- Example acceptance case: 3 blouses at ₹450 = ₹1,350; advance ₹500 = ₹850 outstanding; additional ₹300 = ₹550 outstanding; ₹550 final payment = paid. Delivery alone must not mark it paid.

### 5.7 Delivery calendar and local notifications

- Show month and agenda views with today, upcoming and overdue work. Tap a date to see its items; distinguish delivery, trial and completed items.
- Schedule reminders for an upcoming delivery (default one day before and on the due date at configurable local times). Let the tailor enable/disable reminders and choose times. Use local timezone/date handling; default to device timezone.
- Use WorkManager or another suitable Android scheduling mechanism for approximate, non-critical reminders. Do not promise exact delivery times from background work. Request notification permission on supported Android versions at an appropriate moment; respect denial.
- Reschedule/cancel reminders when the due date changes or an item is delivered/cancelled; avoid duplicate notifications and handle reboot, timezone changes and restore. Persist reminder settings. A tap opens the relevant order.
- Keep overdue items visible in-app even if notifications are disabled, delayed or unavailable.

### 5.8 Design photo gallery and cloth identification

- Let users select images using Android Photo Picker or capture a photo on a supported physical device. Attach images to specific order items; label them as cloth, reference design or completed garment.
- Copy selected files into private app storage, keep thumbnail and original references as appropriate, and manage lifecycle cleanup. Avoid exposing customer images in public galleries. Upload to private Firebase Storage only when enabled with explicit consent; otherwise retain photos locally and clearly label them as device-only.
- Support multiple images, full-screen viewing, replace/remove with confirmation, and optional caption. Handle missing files, denied access and camera unavailable states gracefully.
- Provide the order number prominently and allow sharing/printing a simple label if supported. QR generation and scanning can be added later; manual code lookup must always work.

### 5.9 WhatsApp and customer messages

Use an Android intent or validated WhatsApp link with an encoded message and customer phone number where supported. Let the tailor preview/edit before opening the external app. Never send automatically. Provide system share/copy fallback if WhatsApp is unavailable.

Example Malayalam message:

> നമസ്കാരം അനിത, നിങ്ങളുടെ ബ്ലൗസ് തയ്ച്ചു കഴിഞ്ഞു. സൗകര്യം പോലെ വന്ന് വാങ്ങാവുന്നതാണ്. ബാക്കി തുക: ₹400. നന്ദി!

Example English message:

> Hello Anitha, your blouse is ready for collection. Remaining amount: ₹400. Thank you!

Generate messages using actual order data, selected language and outstanding amount. Provide templates for order received, ready for collection, delivery change and polite payment reminder. Do not include private body measurements in default messages.

### 5.10 Reports and settings

Reports: today, this week, this month and custom date ranges; show money actually received (net refunds), expenses, cash surplus (receipts minus expenses; do not mislabel as full accounting profit), outstanding balances as of now, order/item counts and garment-wise summaries. Distinguish order value from cash receipts. Aggregate payments by payment date, not order creation date. Use simple bar charts with textual summaries and accessible labels. Reports must reflect live data, include empty states, and support CSV export via Android Storage Access Framework if feasible.

Settings: tailor name, language, appearance, units, currency INR, default rates, templates, working days/hours, reminder preferences, backup/restore, optional app lock using platform device credentials/biometrics where available, and help/about. Include account identity, sign-out, last successful synchronization, pending/failed writes, cloud storage availability, and recovery guidance.

## 6. Firebase backend and database specification (required)

### 6.1 Provision the real Firebase project

Use Google AI Studio Android Build mode, not its web runtime. When prompted, enable Firebase through the integration setup card or Settings > Integrations. Reuse the user's selected Firebase project if one already exists; do not create duplicates or reset any existing data. If the integration cannot complete in this workspace, provide the exact manual Android setup steps and leave the app in an honest configuration-required state.

1. Create or select a Firebase project (suggested display name: Nool Tailoring; project ID is assigned or chosen by the owner).
2. Register the Android application with its actual package/application ID (provisional: `com.nool.tailoring`). Use the generated Firebase configuration for that app, normally `app/google-services.json`; never invent project credentials.
3. Apply the Google services Gradle plugin and use the Firebase Android BoM for compatible versions of `firebase-auth`, `firebase-firestore`, and, if enabled, `firebase-storage`. Use current main SDK modules rather than deprecated standalone KTX modules. Add compatible Credential Manager/Google ID dependencies if needed for Google Sign-In.
4. Enable Firebase Authentication and the Google provider. Configure signing certificate fingerprints (debug and release SHA-1/SHA-256 where required) and refresh configuration as necessary. Optionally enable email/password, with verification and password reset, if the owner requests it. Avoid anonymous authentication for real records because recovery must work on another phone.
5. Create Cloud Firestore Standard edition in production mode. Ask the owner to confirm the region before creation; prefer an available nearby India region if suitable for latency, price and data requirements. Location selection is not casually reversible. Never leave the database in public test mode.
6. Generate and deploy `firestore.rules` and `firestore.indexes.json` to the correct project before entering real customer data. Include `firebase.json` and local emulator configuration where supported. Verify deployment or document the manual commands (`firebase deploy --only firestore:rules,firestore:indexes` after selecting the correct project).
7. Firebase Storage is optional, but implement its integration and a safe disabled state. It requires a Blaze billing plan; do not upgrade or create a bucket without explicit approval. If not enabled, continue with local private photos and synced text metadata only as appropriate. Do not store base64 photos in Firestore to circumvent billing.
8. Configure App Check for production where supported, testing debug and release providers separately. App Check complements, not replaces, Authentication and Security Rules. Never commit debug tokens, service account JSON, private keys or passwords. Standard Firebase client configuration is not an authorization mechanism.
9. Provide separate emulator/demo and live environments; synthetic preview data must never be uploaded to the owner's real database. A browser emulator may lack Google Play services, so test actual Google Sign-In on the phone.

### 6.2 Authentication and ownership

One business owner (my mother) per account. Use Firebase Auth UID as the tenancy boundary, not a phone number, name or client-supplied role. Persist the normal Firebase session; no login at every launch. A biometric/device-credential lock may protect local UI access but does not replace Firebase Auth.

Show localized sign-in, loading, auth error, recovery and sign-out screens. Do not create a new workspace automatically when auth is temporarily unavailable. Use an auth-state listener, cancel old listeners and jobs on account change, and prevent access to the previous owner's cached data. Block account switching with unsynced changes until confirmed sync, safe export or explicit informed discard; isolate local files by UID, clear UI state and implement tested Firestore cache lifecycle handling before another owner can read cached records. If safe switching cannot be implemented, require an explicit managed reset after synchronization instead. Never delete cloud data simply because the user signs out or uninstalls the app.

### 6.3 Firestore collection hierarchy

Use flat sibling collections inside `users/{uid}` to keep per-owner queries simple. The user document stores profile metadata; `settings/business` stores shared preferences. Use UUID document IDs generated once per logical operation; dates and monetary values have explicit units. Do not create unbounded arrays of orders or payments in a customer document.

```text
users/{uid}
  settings/business
  customers/{customerId}
  wearers/{wearerId}
  garmentTypes/{garmentTypeId}
  measurementTemplates/{templateId}
  measurementSets/{measurementSetId}
  orders/{orderId}
  orderItems/{itemId}
  statusHistory/{eventId}
  payments/{paymentId}
  expenses/{expenseId}
  designImages/{imageId}
  reminders/{reminderId}
  workLogs/{logId}
  importJobs/{jobId}
```

| Collection | Essential document fields (in addition to ID/path, schemaVersion, timestamps as applicable) |
| --- | --- |
| users | displayName, email (optional), businessName, createdAt, updatedAt |
| settings | language, currency=INR, units, timezone, workMinutesByDay, reminder preferences, default settings |
| customers | name, searchName, phone, normalizedPhone, address, notes, archivedAt |
| wearers | customerId, name, relationship, notes, archivedAt |
| garmentTypes | localized labels/custom name, defaultRatePaise, estimatedMinutes, archivedAt |
| measurementTemplates | garmentTypeId, version, fields (bounded list of stable field IDs, labels, units, sort order) |
| measurementSets | wearerId, customerId, garmentTypeId, templateVersion, previousVersionId, measuredDate, notes, values (bounded list of fieldId, labelSnapshot, valueMicrometers, originalUnit) |
| orders | orderNumber, customerId, receivedDate, isDraft, notes, archivedAt, version |
| orderItems | orderId, customerId, wearerId, garmentTypeId, garmentLabelSnapshot, measurementSetId, quantity, unitRatePaise, extrasPaise, discountPaise, dueDate, trialDate, status, instructions, cancellationSettlementPaise, version |
| statusHistory | orderId, orderItemId, previousStatus, newStatus, changedAt, reason |
| payments | orderId, customerId, amountPaise, type (receipt/refund/reversal), method, paidDate, notes, reversalOfId, operationId |
| expenses | category, amountPaise, expenseDate, notes, archivedAt, version |
| designImages | orderId, orderItemId, kind, caption, storagePath (only for uploaded files), contentType, sizeBytes, uploadState |
| reminders | orderItemId, kind, dueDate, enabled, localTime, timezone |
| workLogs | orderItemId, durationMinutes, loggedDate, notes |
| importJobs | manifestHash, state, progress, startedAt, completedAt |

Relationships: Customer 1:N Wearers and Orders; Wearer 1:N immutable measurement sets; Order 1:N items and payments; Item 1:N status events, designs, reminders and work logs. Store local private image paths and device scheduler identifiers locally, not as transferable cloud paths. Never assume Firestore enforces foreign keys or cascades. Validate references and archive rather than orphaning history. Bound list lengths and text fields. Firestore document IDs are canonical; never depend on mutable display names.

### 6.4 Example document format (synthetic data only)

Illustrative JSON for `users/{uid}/orderItems/{itemId}`:

```json
{
  "schemaVersion": 1,
  "orderId": "order-demo-001",
  "customerId": "customer-demo-001",
  "wearerId": "wearer-demo-001",
  "garmentTypeId": "blouse",
  "garmentLabelSnapshot": "Blouse",
  "measurementSetId": "measurement-demo-001",
  "quantity": 3,
  "unitRatePaise": 45000,
  "extrasPaise": 0,
  "discountPaise": 0,
  "dueDate": "2026-12-20",
  "status": "RECEIVED",
  "instructions": "Round neck",
  "version": 1
}
```

A related payment document has `amountPaise: 50000`, `type: "receipt"`, `method: "cash"`, the order/customer IDs and a stable operation ID. Total ₹1,350; received ₹500; outstanding ₹850. Use Kotlin `Long` and checked arithmetic for money. Store date-only fields as ISO `YYYY-MM-DD` strings; use server timestamps for audit instants plus a local timestamp for offline display. Handle unresolved server timestamps without inventing a confirmed time. Store measurement values precisely (integer micrometers or an equivalent exact fixed-point representation). A new measurement revision creates a new ID; past measurement snapshots are immutable. Use a previousVersionId link, not a globally sequential version that may collide offline.

### 6.5 Repository and synchronization behavior

Implement `AuthRepository`, `CustomerRepository`, `MeasurementRepository`, `OrderRepository`, `PaymentRepository`, `ExpenseRepository`, `PhotoRepository`, `SettingsRepository` and `SyncStateRepository` with real Firebase SDK calls. Expose typed Flow/StateFlow to ViewModels; remove listeners when no longer needed. No hardcoded dashboard data or in-memory-only production CRUD.

- Enable/verify persistent Firestore cache before first use. Load the active working set and necessary related records during first synchronization; do not claim all historical records are available offline unless actually cached. Offline search can be incomplete. Show `Offline`, `Saved on this device – waiting to sync`, `Synced`, or `Sync failed – action required` based on SDK metadata (`hasPendingWrites`, `isFromCache`), write results and actual connection state. Cached data alone is not proof of server acknowledgment.
- Use stable client-generated document IDs and persisted operation IDs, especially for payments. Submit new order + items + optional advance as an atomic write batch; prepare the operation once and prevent duplicate taps. Observe local snapshot changes without blocking the UI waiting for a server acknowledgment while offline. Preserve failed operations as recoverable drafts; never falsely show success after rejection.
- Use online transactions for operations that depend on reading current server state (refund eligibility, conflict-sensitive edits and duplicate correction). Transactions do not run offline. Offline users can save these operations as clearly labeled drafts for later confirmation. Ordinary non-conflicting additions may queue via Firestore's batched writes.
- One primary editing device is the MVP assumption. Firestore may resolve competing writes to the same document using last-write-wins; prevent silent destructive edits with revision/version checks, explicit conflict handling and server validation. For mutable financial/order records that need consistency, require online verification for conflict-sensitive changes. Do not promise concurrent multi-device accounting correctness without testing and enforcing a transactional design.
- Payment receipts are append-only. Online retries must reuse the same operation ID/document ID; on uncertain completion, reconcile the original operation rather than creating a second payment. Corrections reference existing entries and must not duplicate reversals. Refunds, reversals and cancellation settlements require online validation and an auditable ledger. Enforce server-side invariants using rules with atomic companion documents if needed; if strict concurrent refund guarantees cannot be implemented using client-only Firestore, restrict the operation to a single authorized online device and document the limitation or propose an owner-approved trusted backend rather than claiming it is guaranteed.
- Derive dashboard and reports from source records, using consistent active/cancelled semantics. Do not store editable balances as authoritative values. For small datasets use bounded date-range queries, local joins and pagination; any summary cache is derived/rebuildable. Show partial/offline data indicators. Never compute a full-business total from only the first page of orders or payments.
- Firestore does not provide native arbitrary substring search. Use normalized names/phones, a prefix query where appropriate, and local filtering of an explicitly loaded dataset for Malayalam/English. Do not silently imply a partial cache is a complete search result.
- Add appropriate composite indexes for orderItems status/dueDate, orderItems orderId/dueDate, customers archivedAt/searchName, measurementSets wearerId/garmentTypeId/measuredDate, orders customerId/receivedDate, payments orderId/paidDate and expenses archive/date queries as actually used. Check required index errors and include the exact definitions in `firestore.indexes.json`. Use cursor pagination, not offsets, and minimize listeners and document reads.
- Maintain schemaVersion and backwards-compatible mapping. Migration must be repeatable, non-destructive and verified. If an earlier Room-based Nool exists, offer an authenticated, explicit one-time migration with preview, stable mapped IDs, reference checks, batched import, progress and reconciliation. Never erase the original until cloud verification and explicit approval. Avoid import duplicates on restart.

### 6.6 Security rules and validation (deliver actual tested rule files)

Start with deny-by-default ownership isolation. The following scaffold is a **boundary illustration only**; replace its broad owner-write permission with explicit per-collection validation before deployment. Never deploy it as the final ruleset.

```javascript
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    function isOwner(uid) {
      return request.auth != null && request.auth.uid == uid;
    }
    match /users/{uid} {
      allow read: if isOwner(uid);
      // Add validated create/update for the profile; no blanket delete.
      match /customers/{id} {
        allow read: if isOwner(uid);
        // Add validated customer create/update. Deny hard deletes.
      }
      // Add explicit matches for each remaining collection.
    }
    match /{path=**} {
      allow read, write: if false;
    }
  }
}
```

The scaffold above is intentionally fail-closed (writes denied until validators exist). Implement real create/update rules per collection, including profile/settings and import metadata. Use allowed-key lists, required fields, type and size checks, integer positive quantity, nonnegative prices/discount bounds, legal status values, valid references in the same owner namespace, immutable relationship keys, server timestamp validation where applicable, version checks, and bounded strings/lists. Use `getAfter()` to enforce related writes in the same batch where necessary; account for rules document-access limits. Deny payment and measurement revision mutation/deletion, except explicit separately modeled correction entries. Deny unknown collections and unauthorized reads. Validate that a wearer belongs to the order's customer and measurement belongs to that wearer. Rules are not filters; all app queries must be scoped under the signed-in UID. Security Rules cannot perform arbitrary ledger aggregate queries; do not claim they do. Include emulator tests for signed-out, owner A, owner B, malformed docs, invalid references, stale versions, forbidden edits and batch consistency. Explain any remaining invariants that need trusted backend support.

### 6.7 Private Firebase Storage (optional billing-gated enhancement)

Path convention: `users/{uid}/orders/{orderId}/{itemId}/{imageId}.jpg` (use actual MIME/extension consistently). No names/phone numbers in paths. Upload a compressed, orientation-correct image from private app storage; remove unnecessary EXIF metadata, limit to e.g. 5 MiB, show progress/cancel/retry, and retain the original private file until upload and metadata acknowledgment succeed. Persist upload jobs locally with WorkManager network constraints. Use deterministic paths to avoid duplicates. Firebase Storage does not share Firestore's offline write queue or atomicity; reconcile orphan uploads and missing metadata. On another device use authenticated SDK downloads, not public token-bearing URLs. Local-only images cannot be recovered from the cloud; explain this clearly.

Create `storage.rules` with UID ownership, explicit path patterns, permitted image content types and size limits; separate create/update from delete and deny unknown paths. Restrict reads to the authenticated owner. Add reference checks where feasible and test cross-account access, oversized uploads, wrong MIME, and delete behavior. Do not store public download URLs, upload customer photos without consent, or make Storage activation mandatory for order entry. If Storage is unavailable, preserve the existing working photo picker and local export path.

## 7. Backup, restore, privacy and reliability

- Explain that synchronized records can be recovered on a new phone using the same Firebase account; unsynced edits and local-only images cannot. Cloud synchronization is not a historical backup, and mistakes may synchronize as well.
- Provide a Sync & Backup screen with account, last confirmed sync, queued/failed operations, local-only photos, manual refresh, and clear recovery instructions. Never claim all records synced based only on network connectivity.
- Implement optional independent versioned export through Android Storage Access Framework: structured records, image files that are available, preferences, manifest, checksums, export scope and completeness. Require a server-confirmed complete export for a full cloud backup or label a partial/local snapshot. Prefer authenticated encrypted archives; if not implemented, warn that files contain private data and require explicit confirmation. Never log customer data or passwords.
- Restore is an explicit online import into the same authenticated business. Validate schema, IDs, checksums, references, sizes and safe paths, preview conflicts and counts, offer pre-import export, and use deterministic IDs and resumable bounded batches. Default to non-destructive import of missing records; do not silently overwrite or delete existing cloud records. Firestore cannot atomically restore arbitrary large datasets; show partial failures honestly, support safe retry and only rebuild reminders after relevant records are confirmed. Avoid implementing a destructive replace-all button unless a tested recovery strategy exists.
- Keep photos and cache private; configure Android system backup rules to avoid unintended copies of private cache/credentials. Request only necessary permissions. Explain what data is uploaded to Firebase at onboarding, obtain appropriate consent for customer information and photos, and never send records to an AI service without explicit authorization. No unnecessary analytics or tracking.
- Document data retention, archive and deliberate deletion procedures, including dependent records and Storage objects; deleting the Firebase Auth account alone does not delete Firestore data. Account/data deletion is a separately confirmed maintenance workflow, not sign-out. Provide owner recovery guidance and do not require exposing credentials to the developer.
- Handle permission denial, quota exhaustion, network errors, billing disabled, missing indexes, auth expiration, disk full, duplicate requests and failed imports with actionable localized messages. Show cached data only for the correct owner. Use a dedicated development project/emulator for destructive testing.

## 8. Optional intelligent features (only after MVP verification)

### 8.1 Smart workload estimator (rule-based first)

Let the tailor configure available minutes by weekday, days off, garment-specific average durations and optional complexity multipliers. Consider remaining work on active items, quantities, due dates, completed stages and a configurable buffer. Use earliest-deadline-first scheduling as a planning heuristic; account for already-overdue work and days off. Compare required work by each deadline against cumulative available capacity without double-counting slots. Warn before accepting an overloaded deadline and suggest a feasible date when possible. Allow manual override; explain assumptions and do not present estimates as guarantees.

Start with editable illustrative estimates (blouse 90 min, churidar 120 min, kurti 90 min). Learn from actual work logs using a robust average when sufficient observations exist; distinguish estimates from measured durations. No Gemini API is needed.

### 8.2 Malayalam voice order entry

Use Android speech recognition if available; prefer on-device recognition where supported. Explain if the recognition service may use internet or transmit audio. Request microphone permission only when the user taps the microphone. Use Malayalam locale `ml-IN`, with English fallback. If speech is unsupported or permission is denied, keep manual order entry available.

Example input: `അനിതയുടെ മൂന്ന് ബ്ലൗസ്, ഒന്നിന് 450 രൂപ, വെള്ളിയാഴ്ച കൊടുക്കണം, 500 രൂപ അഡ്വാൻസ് കിട്ടി.`

Extract suggested customer, garment, quantity, rate, due date and advance using simple local parsing where practical. Resolve relative dates against the local calendar, show the exact date, flag ambiguities and require confirmation before saving. Never invent a customer or measurement. If parsing is unreliable, offer transcription into editable notes instead. Do not claim offline speech support on every device.

### 8.3 Spoken daily work summary

Use Android TextToSpeech with Malayalam voice when installed and available. Add an explicit play button for a short summary, e.g., `ഇന്ന് മൂന്ന് ഡ്രസ്സ് കൊടുക്കാനുണ്ട്.` Offer English or text-only fallback; never pretend unsupported language playback works.

### 8.4 Future optional AI capabilities

Do not make these part of the required build or create nonfunctional buttons. Document possible later additions: QR scanning, handwritten notebook extraction with human confirmation and concurrent multi-device editing after conflict and security tests. Firebase Authentication and Firestore synchronization are already required for the MVP. If Gemini is later used, use supported Firebase AI Logic/App Check or an appropriate secure architecture, not raw embedded API secrets. Never upload customer notebooks, measurements or photos without explicit authorization and consent as appropriate. All essential local workflows must remain usable without cloud AI.

## 9. Suggested package layout

Use one Gradle app module and organize Kotlin files by responsibility or feature. Example:

```text
app/src/main/java/com/nool/tailoring/
  MainActivity.kt
  NoolApplication.kt
  core/
    firebase/
    model/
    money/
    localization/
    notifications/
    backup/
    designs/
  data/
    remote/
    local/
    mapper/
    repository/
    sync/
    preferences/
  domain/
    usecase/
    validation/
  ui/
    navigation/
    auth/
    theme/
    components/
    home/
    customers/
    measurements/
    orders/
    calendar/
    payments/
    reports/
    settings/
app/src/main/res/values/strings.xml
app/src/main/res/values-ml/strings.xml
app/src/test/
app/src/androidTest/
firestore.rules
firestore.indexes.json
storage.rules (if enabled)
firebase.json
README.md
```

Use `com.nool.tailoring` as a provisional application ID; document that it can be changed before distribution. Avoid unnecessary abstractions and separate modules that AI Studio does not support.

## 10. Verification and acceptance tests

Implement meaningful automated unit tests for calculations, status derivation, measurement conversion, date rules and workload logic (if included). Add Firebase Emulator Suite security-rule and repository integration tests, plus Android instrumentation tests for persistence and synchronization and Compose tests for essential user flows where supported. Run available builds and tests; distinguish executed results from tests requiring Android Studio or a physical phone.

| Scenario | Expected result |
| --- | --- |
| Fresh launch without internet | Language selection and clear first-login internet requirement; no fake authenticated workspace |
| First sign-in with internet | Owner workspace opens; Firestore documents persist in the correct UID path |
| Restart offline after initial sync | Previously cached records remain accessible; newly queued writes labeled pending |
| Reconnect after offline order creation | Same order/item/payment IDs sync once; pending status clears only after acknowledgment |
| Sign in on a new phone with same UID | Previously synchronized records restored; local-only photos clearly unavailable |
| Owner B or signed-out reads owner A data | Denied by security rules; no prior owner cache shown |
| Offline refund or concurrent stale financial edit | Draft/online verification or explicit conflict; no silent ledger corruption |
| Firebase Storage disabled or upload interrupted | Core app works; local image retained and state displayed |
| Failed writes, missing index or exhausted quota | Localized error and recoverable draft; no false sync confirmation |
| Add Malayalam customer and family wearer | Searchable records with separate profiles |
| Save then revise a measurement | New version created; older order measurements unchanged |
| Create order with 3 × ₹450, advance ₹500 | ₹1,350 total; ₹850 outstanding; dashboard updates |
| Add ₹300 then ₹550 | Balance ₹550 then ₹0; all transactions retained |
| Enter an overpayment or refund | Explicit confirmation/validation; correct refund due |
| Create mixed garments with different due dates | Item deadlines/statuses independent; aggregate accurate |
| Mark one item delivered while others are pending | Order not fully delivered; payment status unchanged |
| Edit deadline, cancel, or deliver item | Correct reminder update/cancellation; no duplicate reminders |
| Cancel order with an advance | Explicit settlement/refund recorded; no disappearing money |
| Force stop/relaunch and use airplane mode | Cached records persist; supported offline workflows remain functional and pending writes sync when connected |
| Change default garment rate | Existing order totals unchanged |
| Change language and increase font size | Natural translated UI; important actions remain visible |
| Deny notification/mic permission | App remains usable; actionable fallback shown |
| Missing WhatsApp/camera/speech service | Share/manual/text fallback; no crash |
| Export and restore backup including image | Validated export imported non-destructively, available images recovered and reminders rebuilt |
| Try corrupt backup or path traversal archive | Restore rejected; existing data unaffected |
| Submit the same payment rapidly twice | No unintended duplicate transaction |
| Archive customer with past orders | Historical orders and financial records retained |
| Workload exceeds available hours (if included) | Clear warning and transparent estimate; manual override possible |

Use synthetic test data only. Verify camera, notification delivery, WhatsApp intents, microphone, speech language support and backup file picker on a real Android phone as needed. Google AI Studio's cloud emulator has hardware and service limitations; do not report device-only tests as passed without actually running them.

## 11. Build instructions for the implementation agent

1. Inspect the generated Android project and available build environment. Establish a compatible dependency set; do not guess unsupported library versions.
2. Create a coherent Material 3 theme, localization resources, navigation and Firebase Auth, Firestore repositories, tested rules and DataStore layer. Build and resolve errors.
3. Implement customers/wearers and versioned measurements, then orders/items and transaction-safe payments. Connect live dashboard and search to repositories.
4. Implement calendar, notifications, photos, WhatsApp sharing, expenses, reports, backup and restore. Verify core scenarios before moving on.
5. Add optional workload/voice/audio features only where the platform supports them and core functionality is stable. Keep unfinished features out of normal navigation.
6. Run Gradle debug build (`./gradlew assembleDebug` when shell access is available) and available tests (e.g., `testDebugUnitTest`, instrumentation tests when an emulator/device is available). Use the AI Studio build/preview mechanism when direct shell commands are not available. Fix compile and runtime errors rather than declaring success prematurely.
7. Provide an implementation summary: features actually built, Firebase project/configuration status, collections, rules, indexes, schema migration and sync behavior, files added/changed, build/test results, limitations, device tests still required, and instructions to install/export the app. Provide a README explaining Firebase setup and deployment, billing options, sign-in, offline limitations, backups, permissions and how to build in Android Studio.
8. Preserve all working features and existing records during subsequent iterations. Do not reset the database to solve a migration problem. Do not change application ID or signing identity after installation without explaining update implications.

## 12. Definition of done

The MVP is done only when my mother can open the app, select Malayalam, sign in once, register a customer, store/reuse measurements, accept an order, attach a design photo on a supported phone, record an advance, find today's due orders, mark an item ready/delivered, share a message, collect the remaining payment, see accurate income/expenses, and create and restore a backup — with real synchronized Firestore records and supported offline workflows after initial sign-in and caching. Verify new-device recovery, owner isolation and pending-write handling.

The interface should be understandable without developer assistance. Keep routine order entry fast and the home screen immediately useful. Every core screen must be connected to real persisted data. If any requirement cannot be completed, state it explicitly and keep the rest buildable.

**Start implementation now. Build the actual native Android project in this workspace, beginning with milestones A and B. Iterate through the milestones, compile and test the working app, and do not stop at a design proposal or pseudocode.**

---

## Reference for the implementation platform

Official Google AI Studio Android documentation: https://ai.google.dev/gemini-api/docs/aistudio-android

The specification deliberately uses Kotlin/Compose and a single module rather than the earlier Flutter concept because AI Studio's native Android builder supports that architecture. Cloud Firestore is the required authoritative database with Firebase Authentication. Firebase Storage is optional and billing-gated. Gemini is not required. This specification supersedes all earlier local-only database requirements.

Official references:
- https://firebase.google.com/docs/ai-assistance/ai-studio-integration
- https://firebase.google.com/docs/android/setup
- https://firebase.google.com/docs/auth/android/start
- https://firebase.google.com/docs/firestore/manage-data/enable-offline
- https://firebase.google.com/docs/firestore/manage-data/transactions
- https://firebase.google.com/docs/firestore/security/rules-conditions
- https://firebase.google.com/docs/firestore/query-data/indexing
- https://firebase.google.com/docs/storage/android/start
- https://firebase.google.com/docs/storage/faqs-storage-changes-announced-sept-2024
- https://firebase.google.com/docs/emulator-suite
