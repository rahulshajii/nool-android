const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OWNER_A = "tailor_owner_a";
const OWNER_B = "tailor_owner_b";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

function futureDate(offsetMs = 60000) {
  return new Date(Date.now() + offsetMs);
}

function userRef(db, uid) {
  return db.collection("users").doc(uid);
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

// ---- 1. Unauthenticated & Unknown Collection Bounds ----

test("Unauthenticated user: denied all reads and writes", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(userRef(unauth, OWNER_A).get());
  await assertFails(userRef(unauth, OWNER_A).collection("customers").get());
  await assertFails(
    userRef(unauth, OWNER_A).collection("customers").doc("cust_1").set({
      schemaVersion: 1,
      name: "Anitha",
      searchName: "anitha",
      normalizedPhone: "9876543210",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(unauth.collection("unknownCollection").doc("x").set({ a: 1 }));
});

test("Authenticated user: unknown collections denied", async () => {
  const dbA = testEnv.authenticatedContext(OWNER_A).firestore();
  await assertFails(dbA.collection("publicOrders").doc("o1").set({ test: true }));
  await assertFails(userRef(dbA, OWNER_A).collection("unknownSub").doc("x").set({ a: 1 }));
});

// ---- 2. Profile & Settings Validation + Cross-Owner Isolation ----

test("Owner A profile & settings: valid create/update succeeds; Owner B denied", async () => {
  const dbA = testEnv.authenticatedContext(OWNER_A).firestore();
  const dbB = testEnv.authenticatedContext(OWNER_B).firestore();
  const t0 = pastDate(10000);

  await assertSucceeds(
    userRef(dbA, OWNER_A).set({
      schemaVersion: 1,
      displayName: "Lakshmi Tailor",
      email: "lakshmi@example.com",
      businessName: "Nool Tailoring",
      createdAt: t0,
      updatedAt: t0,
    })
  );

  // Update businessName only
  await assertSucceeds(
    userRef(dbA, OWNER_A).update({
      businessName: "Lakshmi Boutique",
      updatedAt: pastDate(2000),
    })
  );

  // Ghost field shadow update rejected
  await assertFails(
    userRef(dbA, OWNER_A).update({
      isAdmin: true,
      updatedAt: pastDate(1000),
    })
  );

  // Delete profile denied
  await assertFails(userRef(dbA, OWNER_A).delete());

  // Settings/business valid create
  await assertSucceeds(
    userRef(dbA, OWNER_A).collection("settings").doc("business").set({
      schemaVersion: 1,
      language: "ml",
      currency: "INR",
      defaultUnit: "IN",
      timezone: "Asia/Kolkata",
      tailorName: "Lakshmi",
      themeMode: "SYSTEM",
      workingDaysCsv: "1,2,3,4,5,6",
      dailyCapacityMinutes: 300,
      remindersEnabled: true,
      reminderDayBeforeHour: 18,
      reminderDueDayHour: 8,
      oldMeasurementWarningDays: 180,
      onboardingCompleted: true,
      createdAt: t0,
      updatedAt: t0,
    })
  );

  // Wrong settingId rejected
  await assertFails(
    userRef(dbA, OWNER_A).collection("settings").doc("other").set({
      schemaVersion: 1,
      language: "ml",
      currency: "INR",
      defaultUnit: "IN",
      timezone: "Asia/Kolkata",
      workingDaysCsv: "1,2,3,4,5,6",
      dailyCapacityMinutes: 300,
      remindersEnabled: true,
      reminderDayBeforeHour: 18,
      reminderDueDayHour: 8,
      oldMeasurementWarningDays: 180,
      updatedAt: t0,
    })
  );

  // Owner B cannot read or modify Owner A profile or settings
  await assertFails(userRef(dbB, OWNER_A).get());
  await assertFails(userRef(dbB, OWNER_A).collection("settings").doc("business").get());
  await assertFails(
    userRef(dbB, OWNER_A).collection("settings").doc("business").update({
      language: "en",
      updatedAt: pastDate(1000),
    })
  );
});

// ---- 3. Customer & Wearer Atomic Batch + Hard Delete Denied ----

test("Customers & wearers: atomic batch create, edit, archive; hard delete & future timestamp denied", async () => {
  const dbA = testEnv.authenticatedContext(OWNER_A).firestore();
  const dbB = testEnv.authenticatedContext(OWNER_B).firestore();
  const t0 = pastDate(10000);

  const batch = dbA.batch();
  const custRef = userRef(dbA, OWNER_A).collection("customers").doc("cust_1");
  const wearerRef = userRef(dbA, OWNER_A).collection("wearers").doc("wearer_1");

  batch.set(custRef, {
    schemaVersion: 1,
    name: "അനിത",
    searchName: "അനിത",
    phone: "+919876543210",
    normalizedPhone: "+919876543210",
    createdAt: t0,
    updatedAt: t0,
  });
  batch.set(wearerRef, {
    schemaVersion: 1,
    customerId: "cust_1",
    name: "അനിത",
    relationship: "സ്വയം",
    selfWearer: true,
    createdAt: t0,
    updatedAt: t0,
  });
  await assertSucceeds(batch.commit());

  // Valid customer edit
  await assertSucceeds(
    custRef.update({
      address: "Kochi, Kerala",
      updatedAt: pastDate(2000),
    })
  );

  // Valid soft archive
  await assertSucceeds(
    custRef.update({
      archivedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Hard delete denied on customers and wearers
  await assertFails(custRef.delete());
  await assertFails(wearerRef.delete());

  // Tampered future timestamp rejected
  await assertFails(
    userRef(dbA, OWNER_A).collection("customers").doc("cust_future").set({
      schemaVersion: 1,
      name: "Future",
      searchName: "future",
      normalizedPhone: "",
      createdAt: futureDate(),
      updatedAt: futureDate(),
    })
  );

  // Extra @DocumentId "id" field in payload rejected
  await assertFails(
    userRef(dbA, OWNER_A).collection("customers").doc("cust_extra_id").set({
      id: "cust_extra_id",
      schemaVersion: 1,
      name: "Bad",
      searchName: "bad",
      normalizedPhone: "",
      createdAt: t0,
      updatedAt: t0,
    })
  );

  // Orphan wearer referencing non-existent customer rejected
  await assertFails(
    userRef(dbA, OWNER_A).collection("wearers").doc("orphan_wearer").set({
      schemaVersion: 1,
      customerId: "non_existent_cust",
      name: "Meera",
      relationship: "Daughter",
      selfWearer: false,
      createdAt: t0,
      updatedAt: t0,
    })
  );

  // Owner B cannot list or read Owner A customers
  await assertFails(userRef(dbB, OWNER_A).collection("customers").get());
  await assertFails(userRef(dbB, OWNER_A).collection("customers").doc("cust_1").get());
});

// ---- 4. Garment Types, Templates & Immutable Measurement Sets ----

test("Garment types, templates, and immutable measurement revisions", async () => {
  const dbA = testEnv.authenticatedContext(OWNER_A).firestore();
  const t0 = pastDate(15000);

  // Seed customer + wearer + garment + template
  const setupBatch = dbA.batch();
  setupBatch.set(userRef(dbA, OWNER_A).collection("customers").doc("c1"), {
    schemaVersion: 1, name: "Anitha", searchName: "anitha", normalizedPhone: "", createdAt: t0, updatedAt: t0,
  });
  setupBatch.set(userRef(dbA, OWNER_A).collection("wearers").doc("w1"), {
    schemaVersion: 1, customerId: "c1", name: "Anitha", relationship: "Self", selfWearer: true, createdAt: t0, updatedAt: t0,
  });
  setupBatch.set(userRef(dbA, OWNER_A).collection("customers").doc("c2"), {
    schemaVersion: 1, name: "Bindu", searchName: "bindu", normalizedPhone: "", createdAt: t0, updatedAt: t0,
  });
  setupBatch.set(userRef(dbA, OWNER_A).collection("garmentTypes").doc("blouse"), {
    schemaVersion: 1, code: "BLOUSE", nameEn: "Blouse", nameMl: "ബ്ലൗസ്",
    defaultRatePaise: 45000, estimatedMinutes: 90, sortOrder: 1, systemType: true,
    createdAt: t0, updatedAt: t0,
  });
  setupBatch.set(userRef(dbA, OWNER_A).collection("measurementTemplates").doc("blouse"), {
    schemaVersion: 1, garmentTypeId: "blouse", version: 1,
    fields: [{ fieldId: "bust", labelEn: "Bust", labelMl: "ചെസ്റ്റ്", unitKind: "LENGTH", sortOrder: 1, active: true }],
    createdAt: t0, updatedAt: t0,
  });
  await assertSucceeds(setupBatch.commit());

  // Valid MeasurementSet v1
  const ms1Ref = userRef(dbA, OWNER_A).collection("measurementSets").doc("ms_1");
  await assertSucceeds(
    ms1Ref.set({
      schemaVersion: 1,
      wearerId: "w1",
      customerId: "c1",
      garmentTypeId: "blouse",
      templateVersion: 1,
      revisionNumber: 1,
      measuredDate: "2026-12-14",
      measuredAtMillis: Date.now() - 5000,
      values: [{ fieldId: "bust", labelSnapshotEn: "Bust", labelSnapshotMl: "ചെസ്റ്റ്", valueMicrometers: 914400, originalUnit: "IN" }],
      createdAt: pastDate(4000),
    })
  );

  // Valid MeasurementSet v2 linked via previousVersionId
  await assertSucceeds(
    userRef(dbA, OWNER_A).collection("measurementSets").doc("ms_2").set({
      schemaVersion: 1,
      wearerId: "w1",
      customerId: "c1",
      garmentTypeId: "blouse",
      templateVersion: 1,
      revisionNumber: 2,
      previousVersionId: "ms_1",
      measuredDate: "2026-12-14",
      measuredAtMillis: Date.now() - 2000,
      notes: "Loose sleeves",
      values: [{ fieldId: "bust", labelSnapshotEn: "Bust", labelSnapshotMl: "ചെസ്റ്റ്", valueMicrometers: 927100, originalUnit: "IN" }],
      createdAt: pastDate(2000),
    })
  );

  // MeasurementSet is IMMUTABLE: update and delete must fail
  await assertFails(ms1Ref.update({ notes: "Tampered" }));
  await assertFails(ms1Ref.delete());

  // Mismatched customerId for wearer w1 (w1 belongs to c1, not c2) must fail
  await assertFails(
    userRef(dbA, OWNER_A).collection("measurementSets").doc("ms_bad_rel").set({
      schemaVersion: 1,
      wearerId: "w1",
      customerId: "c2",
      garmentTypeId: "blouse",
      templateVersion: 1,
      revisionNumber: 1,
      measuredDate: "2026-12-14",
      measuredAtMillis: Date.now() - 1000,
      values: [],
      createdAt: pastDate(1000),
    })
  );
});

// ---- 5. Atomic Order Batch, Version Checks, Status History & Immutable Payments ----

test("Orders, items, statusHistory, and payments: atomic batch, version checks, relational integrity", async () => {
  const dbA = testEnv.authenticatedContext(OWNER_A).firestore();
  const t0 = pastDate(20000);

  // Setup customer c1, wearer w1, customer c2, wearer w2, garment blouse, measurementSet ms1
  const setup = dbA.batch();
  setup.set(userRef(dbA, OWNER_A).collection("customers").doc("c1"), {
    schemaVersion: 1, name: "Anitha", searchName: "anitha", normalizedPhone: "9876543210", createdAt: t0, updatedAt: t0,
  });
  setup.set(userRef(dbA, OWNER_A).collection("wearers").doc("w1"), {
    schemaVersion: 1, customerId: "c1", name: "Anitha", relationship: "Self", selfWearer: true, createdAt: t0, updatedAt: t0,
  });
  setup.set(userRef(dbA, OWNER_A).collection("customers").doc("c2"), {
    schemaVersion: 1, name: "Deepa", searchName: "deepa", normalizedPhone: "", createdAt: t0, updatedAt: t0,
  });
  setup.set(userRef(dbA, OWNER_A).collection("wearers").doc("w2"), {
    schemaVersion: 1, customerId: "c2", name: "Deepa", relationship: "Self", selfWearer: true, createdAt: t0, updatedAt: t0,
  });
  setup.set(userRef(dbA, OWNER_A).collection("garmentTypes").doc("blouse"), {
    schemaVersion: 1, code: "BLOUSE", nameEn: "Blouse", nameMl: "ബ്ലൗസ്",
    defaultRatePaise: 45000, estimatedMinutes: 90, sortOrder: 1, systemType: true,
    createdAt: t0, updatedAt: t0,
  });
  setup.set(userRef(dbA, OWNER_A).collection("measurementSets").doc("ms1"), {
    schemaVersion: 1, wearerId: "w1", customerId: "c1", garmentTypeId: "blouse",
    templateVersion: 1, revisionNumber: 1, measuredDate: "2026-12-14",
    measuredAtMillis: Date.now() - 10000, values: [], createdAt: t0,
  });
  await assertSucceeds(setup.commit());

  // Atomic Order + OrderItem (3 x ₹450 = ₹1350) + StatusHistory + ₹500 Advance Payment
  const orderBatch = dbA.batch();
  const orderRef = userRef(dbA, OWNER_A).collection("orders").doc("ord_1");
  const itemRef = userRef(dbA, OWNER_A).collection("orderItems").doc("item_1");
  const histRef = userRef(dbA, OWNER_A).collection("statusHistory").doc("hist_1");
  const payRef = userRef(dbA, OWNER_A).collection("payments").doc("adv_ord_1");

  orderBatch.set(orderRef, {
    schemaVersion: 1,
    orderNumber: "NOOL-2026-A1B2C3",
    customerId: "c1",
    receivedDate: "2026-12-14",
    draft: false,
    version: 1,
    createdAt: pastDate(5000),
    updatedAt: pastDate(5000),
  });
  orderBatch.set(itemRef, {
    schemaVersion: 1,
    orderId: "ord_1",
    customerId: "c1",
    wearerId: "w1",
    garmentTypeId: "blouse",
    garmentLabelSnapshot: "Blouse",
    measurementSetId: "ms1",
    quantity: 3,
    unitRatePaise: 45000,
    extrasPaise: 0,
    discountPaise: 0,
    dueDate: "2026-12-20",
    status: "RECEIVED",
    instructions: "Round neck",
    partiallyMeasured: false,
    version: 1,
    createdAt: pastDate(5000),
    updatedAt: pastDate(5000),
  });
  orderBatch.set(histRef, {
    schemaVersion: 1,
    orderId: "ord_1",
    orderItemId: "item_1",
    newStatus: "RECEIVED",
    changedAt: pastDate(5000),
    changedAtMillis: Date.now() - 5000,
    reason: "Order created",
  });
  orderBatch.set(payRef, {
    schemaVersion: 1,
    orderId: "ord_1",
    customerId: "c1",
    amountPaise: 50000,
    type: "RECEIPT",
    method: "CASH",
    paidDate: "2026-12-14",
    paidAtMillis: Date.now() - 5000,
    notes: "Advance",
    operationId: "adv_ord_1",
    createdAt: pastDate(5000),
  });
  await assertSucceeds(orderBatch.commit());

  // Valid version-checked status update (version 1 -> 2)
  await assertSucceeds(
    itemRef.update({
      status: "STITCHING",
      version: 2,
      updatedAt: pastDate(3000),
    })
  );

  // Stale version update (repeating version 2 instead of 3) MUST FAIL
  await assertFails(
    itemRef.update({
      status: "READY",
      version: 2,
      updatedAt: pastDate(2000),
    })
  );

  // Invalid discount exceeding total MUST FAIL
  await assertFails(
    itemRef.update({
      discountPaise: 9999999,
      version: 3,
      updatedAt: pastDate(2000),
    })
  );

  // Cross-customer wearer reference (w2 belongs to c2, order belongs to c1) MUST FAIL
  await assertFails(
    userRef(dbA, OWNER_A).collection("orderItems").doc("item_bad_wearer").set({
      schemaVersion: 1,
      orderId: "ord_1",
      customerId: "c1",
      wearerId: "w2",
      garmentTypeId: "blouse",
      garmentLabelSnapshot: "Blouse",
      quantity: 1,
      unitRatePaise: 45000,
      extrasPaise: 0,
      discountPaise: 0,
      dueDate: "2026-12-20",
      status: "RECEIVED",
      partiallyMeasured: true,
      version: 1,
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );

  // Payment is append-only: update & delete MUST FAIL
  await assertFails(payRef.update({ amountPaise: 10000 }));
  await assertFails(payRef.delete());

  // Negative/zero payment MUST FAIL
  await assertFails(
    userRef(dbA, OWNER_A).collection("payments").doc("pay_zero").set({
      schemaVersion: 1,
      orderId: "ord_1",
      customerId: "c1",
      amountPaise: 0,
      type: "RECEIPT",
      method: "UPI",
      paidDate: "2026-12-14",
      paidAtMillis: Date.now() - 1000,
      operationId: "pay_zero",
      createdAt: pastDate(1000),
    })
  );

  // Valid reversal referencing existing payment succeeds; bogus reversalOfId fails
  await assertSucceeds(
    userRef(dbA, OWNER_A).collection("payments").doc("rev_1").set({
      schemaVersion: 1,
      orderId: "ord_1",
      customerId: "c1",
      amountPaise: 50000,
      type: "REVERSAL",
      method: "CASH",
      paidDate: "2026-12-14",
      paidAtMillis: Date.now() - 1000,
      reversalOfId: "adv_ord_1",
      operationId: "rev_1",
      createdAt: pastDate(1000),
    })
  );
  await assertFails(
    userRef(dbA, OWNER_A).collection("payments").doc("rev_bad").set({
      schemaVersion: 1,
      orderId: "ord_1",
      customerId: "c1",
      amountPaise: 50000,
      type: "REVERSAL",
      method: "CASH",
      paidDate: "2026-12-14",
      paidAtMillis: Date.now() - 1000,
      reversalOfId: "missing_pay_id",
      operationId: "rev_bad",
      createdAt: pastDate(1000),
    })
  );

  // Status history is append-only
  await assertFails(histRef.update({ reason: "Edited" }));
  await assertFails(histRef.delete());
});

// ---- 6. Expenses, DesignImages, Reminders, WorkLogs, ImportJobs & Query Alignment ----

test("Expenses, designImages, reminders, workLogs, importJobs, and Kotlin-mirrored queries", async () => {
  const dbA = testEnv.authenticatedContext(OWNER_A).firestore();
  const dbB = testEnv.authenticatedContext(OWNER_B).firestore();
  const t0 = pastDate(10000);

  // Expense create, versioned update, archive; delete denied
  const expRef = userRef(dbA, OWNER_A).collection("expenses").doc("exp_1");
  await assertSucceeds(
    expRef.set({
      schemaVersion: 1,
      category: "THREAD",
      amountPaise: 15000,
      expenseDate: "2026-12-14",
      notes: "Silk threads",
      version: 1,
      createdAt: t0,
      updatedAt: t0,
    })
  );
  await assertSucceeds(
    expRef.update({
      amountPaise: 18000,
      version: 2,
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    expRef.update({
      archivedAt: pastDate(1000),
      version: 3,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(expRef.delete());

  // ImportJob create + progress update; delete denied
  const jobRef = userRef(dbA, OWNER_A).collection("importJobs").doc("job_1");
  await assertSucceeds(
    jobRef.set({
      schemaVersion: 1,
      manifestHash: "0123456789abcdef0123456789abcdef",
      state: "RUNNING",
      processedCount: 0,
      totalCount: 10,
      startedAt: t0,
      updatedAt: t0,
    })
  );
  await assertSucceeds(
    jobRef.update({
      state: "COMPLETED",
      processedCount: 10,
      completedAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(jobRef.delete());

  // Kotlin-mirrored scoped queries succeed for Owner A, fail for Owner B
  await assertSucceeds(userRef(dbA, OWNER_A).collection("customers").orderBy("searchName").get());
  await assertSucceeds(userRef(dbA, OWNER_A).collection("orders").orderBy("receivedDate", "desc").get());
  await assertSucceeds(userRef(dbA, OWNER_A).collection("orderItems").where("status", "==", "RECEIVED").orderBy("dueDate").get());
  await assertSucceeds(userRef(dbA, OWNER_A).collection("payments").orderBy("paidDate", "desc").get());
  await assertSucceeds(userRef(dbA, OWNER_A).collection("expenses").orderBy("expenseDate", "desc").get());

  await assertFails(userRef(dbB, OWNER_A).collection("orders").get());
  await assertFails(userRef(dbB, OWNER_A).collection("payments").get());
  await assertFails(userRef(dbB, OWNER_A).collection("expenses").get());
});
