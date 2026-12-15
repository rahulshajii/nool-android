# NOOL — Smart Tailoring Assistant
## Master implementation prompt for Google AI Studio (Android Build mode)

> Build a real, working, native Android application from the following specification. Treat this document as the product requirements, UI design direction, architecture specification and acceptance criteria. Implement the application in the current project, not merely a plan, wireframe, website or collection of code snippets.

## 1. Role and objective

Act as a senior Android engineer, UX designer, database architect and QA engineer. Build **Nool (നൂൽ)**, a personal tailoring and stitching management application for my mother, a home-based tailor in Kerala, India. She should be able to replace her handwritten stitching notebook with a simple, reliable application on her Android phone.

Tagline: **Every stitch, beautifully organised.**

The application must help her remember customer measurements, identify cloth bundles, manage stitching orders, track delivery dates, record payments, and understand her income. Assume one tailor, one primary phone and limited technical experience. Prioritize ease of use, data integrity, privacy and offline functionality over decorative features or artificial intelligence.

Do not assume she is comfortable with English, complex forms, spreadsheets or signing into online accounts. Default to Malayalam on first launch, with a clearly visible English option. Use friendly, natural language, not technical terminology.

## 2. Non-negotiable implementation requirements

- Generate a native Android app using **Kotlin, Jetpack Compose and Material 3**. Do not generate React, Flutter, a PWA, a WebView wrapper or a web dashboard.
- Use a standard single-activity, single-app-module Gradle project, compatible with Google AI Studio's Android platform. Use Kotlin DSL and compatible stable dependencies available in the build environment.
- Use MVVM, repositories, ViewModels, Kotlin coroutines, StateFlow, lifecycle-aware state collection, Navigation Compose and Room (SQLite). Use DataStore for preferences. Keep the architecture simple; manual dependency injection is acceptable.
- Use Room as the primary source of truth. All core features must work in airplane mode, survive process death and persist after restarting the device.
- No mandatory login, Firebase, Gemini API, remote server, subscription, internet connection or paid service in version 1. Do not provision cloud resources without explicit approval.
- Aim for Android 8.0+ (API 26) if supported by the build environment. Use a compatible target/compile SDK and handle newer Android permission and background-execution requirements. Explain any necessary SDK change.
- Use real database CRUD and business logic, not hardcoded dashboard numbers or in-memory lists. All visible core actions must work. Do not include dead buttons, fake success messages, fabricated AI results or placeholder screens in a release-ready build.
- Store monetary amounts as integer paise, dates as appropriate date/time types, and measurements with explicit units. Do not use floating-point arithmetic for money.
- Provide a clean, buildable source project, README and testing instructions. Make the debug APK installable on a physical Android phone using the available AI Studio device-install workflow or Android Studio.

## 3. Product scope and implementation order

Implement and verify each milestone before expanding the next. Continue implementing rather than stopping after describing the plan. If the platform prevents an optional capability, leave the core app functional and document the exact limitation. Do not silently substitute a web app.

| Milestone | Deliverables | Priority |
| --- | --- | --- |
| A | App shell, localization, Room database, customers, wearers, measurement book | Required |
| B | Orders and order items, statuses, search, delivery calendar, payments, live dashboard | Required |
| C | Local reminders, design photos, WhatsApp sharing, expenses, reports, backup and restore, accessibility | Required |
| D | Workload estimation, manual cloth tags, local voice entry when supported, audio summary | Enhancement after core passes |
| E | QR scanning, handwritten notebook extraction, optional cloud sync and AI | Future/optional; do not enable automatically |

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
2. Optional tailor/business name, working days and default currency INR. Allow skipping all setup except language selection.
3. Open an empty dashboard with an obvious first-order action. Do not insert fake customers into the real database. Offer an explicitly labeled demo mode or sample-data import only if it is kept separate or can be safely removed.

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
4. Review calculated total and optional advance payment; save atomically and show the generated order number.

Default received date to today and quantity to 1. Generate a unique human-friendly identifier such as `NOOL-2026-0001`, ensuring uniqueness even after restore. Allow a simple handwritten cloth tag using that identifier. Do not require a QR printer or scanner.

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
- Copy selected files into private app storage, keep thumbnail and original references as appropriate, and manage lifecycle cleanup. Avoid exposing customer images in public galleries or uploading them automatically.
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

Settings: tailor name, language, appearance, units, currency INR, default rates, templates, working days/hours, reminder preferences, backup/restore, optional app lock using platform device credentials/biometrics where available, and help/about. No mandatory account setup.

## 6. Database specification

Implement normalized Room entities with UUID primary keys (or another collision-resistant stable key), foreign keys and indexes for search, relationships and due dates. Use enums/converters or validated constants. The following schema is a design guide; adapt column names where justified while preserving all relationships and semantics.

| Entity | Essential fields |
| --- | --- |
| Customer | id, name, phone, normalizedPhone, address, notes, createdAt, updatedAt, archivedAt |
| Wearer | id, customerId, name, relationship, notes, archivedAt |
| GarmentType | id, localized labels or custom name, defaultRatePaise, estimatedMinutes, archivedAt |
| MeasurementTemplateField | id, garmentTypeId, label, unitKind, sortOrder, active |
| MeasurementSet | id, wearerId, garmentTypeId, version, measuredAt, notes, previousVersionId |
| MeasurementValue | id, measurementSetId, fieldId, labelSnapshot, canonicalValue, originalUnit |
| Order | id, orderNumber (unique), customerId, receivedDate, notes, draft flag, createdAt, updatedAt, archivedAt |
| OrderItem | id, orderId, wearerId, garmentTypeId, immutableMeasurementSetId (nullable), quantity, unitRatePaise, extrasPaise, discountPaise, dueDate, trialDate, status, instructions, cancellationSettlementPaise (nullable) |
| OrderStatusHistory | id, orderItemId, previousStatus, newStatus, changedAt, reason |
| Payment | id, orderId, amountPaise, type (receipt/refund/reversal), method, paidAt, notes, reversalOfId (nullable) |
| Expense | id, category, amountPaise, expenseDate, notes, createdAt, updatedAt |
| DesignImage | id, orderItemId, relativePrivatePath, caption, type, createdAt |
| Reminder | id, orderItemId, kind, scheduledAt, enabled, schedulingKey |
| WorkLog | id, orderItemId, durationMinutes, loggedAt, notes |

Preferences (language, units, theme, working schedule, reminders, tailor name) can use DataStore. Keep backup format versioned and include relevant preferences.

Relationships: Customer 1:N Wearers and Orders; Wearer 1:N MeasurementSets; MeasurementSet 1:N MeasurementValues; Order 1:N OrderItems and Payments; OrderItem 1:N DesignImages, Reminders, StatusHistory and WorkLogs.

Protect historical references from deletion. Prefer archive/soft deletion for customers and templates. Use explicit transactions for order + items + advance payment creation, measurement revisions, payment corrections and restore. Enforce unique order identifiers and avoid orphaned rows. Use Room migrations; never use destructive migration fallback for real customer data. Define proper foreign-key behavior, export Room schemas and include migration tests when the schema evolves.

## 7. Backup, restore, privacy and reliability

Customer measurements, phone numbers and photos are personal data. Keep them local by default, avoid logging them, request only necessary permissions, and never send them to an AI or cloud service without explicit user authorization.

- Implement explicit user-controlled backup through Android Storage Access Framework. Include structured records, images and preferences in a versioned archive with manifest and checksums. Do not simply copy an open SQLite file while writes are occurring.
- Prefer a password-protected encrypted backup (authenticated encryption and well-established key derivation/crypto APIs). If encryption cannot be implemented and verified, clearly warn that an exported backup contains private information and require explicit confirmation before creating it. Never claim encryption that does not exist.
- Restore validates format version, data types, references, checksums, archive size and safe file paths; reject corrupt or malicious archives. Show a summary before replacing data. Require confirmation and offer a pre-restore backup. Do not merge conflicting IDs silently.
- Stage and validate data and attachments before switching to restored state; on failure leave existing data usable. Rebuild reminders after successful restore. Test restoration on a clean install.
- Configure Android system backup rules intentionally to avoid unintended cloud copies of private records. Explain that uninstalling or losing a phone without an external backup may permanently lose data.
- Handle database failures, storage full, missing image files, invalid input, interrupted saves and denied permissions with actionable localized messages.
- Do not request contacts, location, broad storage or other unnecessary permissions. Use secure platform storage and avoid embedding API keys or passwords.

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

### 8.4 Future optional cloud/AI capabilities

Do not make these part of the required build or create nonfunctional buttons. Document possible later additions: QR scanning, handwritten notebook extraction with human confirmation, multi-device Firebase synchronization and cloud backup. If the user later authorizes Firebase, use authenticated per-owner access, tested security rules, clear conflict resolution and opt-in data migration. If Gemini is later used, use supported Firebase AI Logic/App Check or an appropriate secure architecture, not raw embedded API secrets. Never upload customer notebooks, measurements or photos without explicit authorization and consent as appropriate. All essential local workflows must remain usable without cloud AI.

## 9. Suggested package layout

Use one Gradle app module and organize Kotlin files by responsibility or feature. Example:

```text
app/src/main/java/com/nool/tailoring/
  MainActivity.kt
  NoolApplication.kt
  core/
    database/
    model/
    money/
    localization/
    notifications/
    backup/
    designs/
  data/
    dao/
    entity/
    repository/
    preferences/
  domain/
    usecase/
    validation/
  ui/
    navigation/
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
README.md
```

Use `com.nool.tailoring` as a provisional application ID; document that it can be changed before distribution. Avoid unnecessary abstractions and separate modules that AI Studio does not support.

## 10. Verification and acceptance tests

Implement meaningful automated unit tests for calculations, status derivation, measurement conversion, date rules and workload logic (if included). Add Room/instrumentation tests for persistence and relational integrity and Compose tests for essential user flows where supported. Run available builds and tests; distinguish executed results from tests requiring Android Studio or a physical phone.

| Scenario | Expected result |
| --- | --- |
| Fresh launch without internet | Language selection and empty usable dashboard; no login required |
| Add Malayalam customer and family wearer | Searchable records with separate profiles |
| Save then revise a measurement | New version created; older order measurements unchanged |
| Create order with 3 × ₹450, advance ₹500 | ₹1,350 total; ₹850 outstanding; dashboard updates |
| Add ₹300 then ₹550 | Balance ₹550 then ₹0; all transactions retained |
| Enter an overpayment or refund | Explicit confirmation/validation; correct refund due |
| Create mixed garments with different due dates | Item deadlines/statuses independent; aggregate accurate |
| Mark one item delivered while others are pending | Order not fully delivered; payment status unchanged |
| Edit deadline, cancel, or deliver item | Correct reminder update/cancellation; no duplicate reminders |
| Cancel order with an advance | Explicit settlement/refund recorded; no disappearing money |
| Force stop/relaunch and use airplane mode | Saved records persist; core workflows remain functional |
| Change default garment rate | Existing order totals unchanged |
| Change language and increase font size | Natural translated UI; important actions remain visible |
| Deny notification/mic permission | App remains usable; actionable fallback shown |
| Missing WhatsApp/camera/speech service | Share/manual/text fallback; no crash |
| Export and restore backup including image | Records and image links restored; reminders rebuilt |
| Try corrupt backup or path traversal archive | Restore rejected; existing data unaffected |
| Submit the same payment rapidly twice | No unintended duplicate transaction |
| Archive customer with past orders | Historical orders and financial records retained |
| Workload exceeds available hours (if included) | Clear warning and transparent estimate; manual override possible |

Use synthetic test data only. Verify camera, notification delivery, WhatsApp intents, microphone, speech language support and backup file picker on a real Android phone as needed. Google AI Studio's cloud emulator has hardware and service limitations; do not report device-only tests as passed without actually running them.

## 11. Build instructions for the implementation agent

1. Inspect the generated Android project and available build environment. Establish a compatible dependency set; do not guess unsupported library versions.
2. Create a coherent Material 3 theme, localization resources, navigation and persistent Room/DataStore layer. Build and resolve errors.
3. Implement customers/wearers and versioned measurements, then orders/items and transaction-safe payments. Connect live dashboard and search to repositories.
4. Implement calendar, notifications, photos, WhatsApp sharing, expenses, reports, backup and restore. Verify core scenarios before moving on.
5. Add optional workload/voice/audio features only where the platform supports them and core functionality is stable. Keep unfinished features out of normal navigation.
6. Run Gradle debug build (`./gradlew assembleDebug` when shell access is available) and available tests (e.g., `testDebugUnitTest`, instrumentation tests when an emulator/device is available). Use the AI Studio build/preview mechanism when direct shell commands are not available. Fix compile and runtime errors rather than declaring success prematurely.
7. Provide an implementation summary: features actually built, database schema and migrations, files added/changed, build/test results, limitations, device tests still required, and instructions to install/export the app. Provide a README explaining local storage, backups, permissions and how to build in Android Studio.
8. Preserve all working features and existing records during subsequent iterations. Do not reset the database to solve a migration problem. Do not change application ID or signing identity after installation without explaining update implications.

## 12. Definition of done

The MVP is done only when my mother can open the app, select Malayalam, register a customer, store/reuse measurements, accept an order, attach a design photo on a supported phone, record an advance, find today's due orders, mark an item ready/delivered, share a message, collect the remaining payment, see accurate income/expenses, and create and restore a backup — without needing an internet connection for core operations.

The interface should be understandable without developer assistance. Keep routine order entry fast and the home screen immediately useful. Every core screen must be connected to real persisted data. If any requirement cannot be completed, state it explicitly and keep the rest buildable.

**Start implementation now. Build the actual native Android project in this workspace, beginning with milestones A and B. Iterate through the milestones, compile and test the working app, and do not stop at a design proposal or pseudocode.**

---

## Reference for the implementation platform

Official Google AI Studio Android documentation: https://ai.google.dev/gemini-api/docs/aistudio-android

The specification deliberately uses Kotlin/Compose and a single module rather than the earlier Flutter concept because AI Studio's native Android builder supports that architecture. Room is the local database; Firebase and Gemini are optional future integrations, not prerequisites.
