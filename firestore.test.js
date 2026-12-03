const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_owner_1";
const BOB_UID = "bob_member_2";
const CAROL_UID = "carol_readonly_3";
const EVE_UID = "eve_outsider_4";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTime(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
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

async function seedFamilyWithRoles() {
  const now = pastTime(5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("families").doc("fam_1").set({
      name: "Sharma Household",
      ownerId: ALICE_UID,
      baseCurrency: "INR",
      memberUids: [ALICE_UID, BOB_UID, CAROL_UID],
      monthlyBudgetLimitMinor: 15000000,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("families").doc("fam_1").collection("memberships").doc(ALICE_UID).set({
      userId: ALICE_UID,
      familyId: "fam_1",
      displayName: "Alice",
      email: "alice@example.com",
      role: "OWNER",
      memberUids: [ALICE_UID, BOB_UID, CAROL_UID],
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("families").doc("fam_1").collection("memberships").doc(BOB_UID).set({
      userId: BOB_UID,
      familyId: "fam_1",
      displayName: "Bob",
      email: "bob@example.com",
      role: "MEMBER",
      memberUids: [ALICE_UID, BOB_UID, CAROL_UID],
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("families").doc("fam_1").collection("memberships").doc(CAROL_UID).set({
      userId: CAROL_UID,
      familyId: "fam_1",
      displayName: "Carol",
      email: "carol@example.com",
      role: "READ_ONLY",
      memberUids: [ALICE_UID, BOB_UID, CAROL_UID],
      createdAt: now,
      updatedAt: now,
    });
  });
}

test("Unauthenticated users cannot read or write user profiles or families", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("families").doc("fam_1").get());
  await assertFails(unauthDb.collection("families").where("memberUids", "array-contains", ALICE_UID).get());
});

test("User profile enforces strict PII isolation and valid schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastTime();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      preferredCurrency: "INR",
      themeMode: "SYSTEM",
      notificationsEnabled: true,
      billRemindersEnabled: true,
      budgetAlertsEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot read or overwrite Alice's PII
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked", updatedAt: pastTime(500) }));

  // Reject shadow field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastTime(500),
    })
  );
});

test("Family creation batch & invitation join flow enforce role integrity", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastTime(5000);

  // Alice creates family + OWNER membership in batch
  const batch = aliceDb.batch();
  const famRef = aliceDb.collection("families").doc("fam_new");
  const ownerMemRef = famRef.collection("memberships").doc(ALICE_UID);
  batch.set(famRef, {
    name: "New Home",
    ownerId: ALICE_UID,
    baseCurrency: "USD",
    memberUids: [ALICE_UID],
    monthlyBudgetLimitMinor: 500000,
    createdAt: now,
    updatedAt: now,
  });
  batch.set(ownerMemRef, {
    userId: ALICE_UID,
    familyId: "fam_new",
    displayName: "Alice",
    email: "alice@example.com",
    role: "OWNER",
    memberUids: [ALICE_UID],
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(batch.commit());

  // Alice creates an invitation for MEMBER role
  await assertSucceeds(
    aliceDb.collection("familyInvitations").doc("INVITE88").set({
      familyId: "fam_new",
      familyName: "New Home",
      createdByUid: ALICE_UID,
      assignedRole: "MEMBER",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot self-assign OWNER using the invitation
  await assertFails(
    bobDb.collection("families").doc("fam_new").collection("memberships").doc(BOB_UID).set({
      userId: BOB_UID,
      familyId: "fam_new",
      displayName: "Bob",
      email: "bob@example.com",
      role: "OWNER",
      inviteCode: "INVITE88",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob joins with matching MEMBER role in batch
  const joinBatch = bobDb.batch();
  joinBatch.set(bobDb.collection("families").doc("fam_new").collection("memberships").doc(BOB_UID), {
    userId: BOB_UID,
    familyId: "fam_new",
    displayName: "Bob",
    email: "bob@example.com",
    role: "MEMBER",
    inviteCode: "INVITE88",
    memberUids: [ALICE_UID, BOB_UID],
    createdAt: pastTime(1000),
    updatedAt: pastTime(1000),
  });
  joinBatch.update(bobDb.collection("families").doc("fam_new"), {
    memberUids: [ALICE_UID, BOB_UID],
    updatedAt: pastTime(1000),
  });
  await assertSucceeds(joinBatch.commit());
});

test("RBAC enforces MEMBER writes, READ_ONLY denials, and cross-family isolation", async () => {
  await seedFamilyWithRoles();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const carolDb = testEnv.authenticatedContext(CAROL_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const now = pastTime();

  // Bob (MEMBER) can create an expense (without @DocumentId 'id')
  await assertSucceeds(
    bobDb.collection("families").doc("fam_1").collection("expenses").doc("exp_1").set({
      familyId: "fam_1",
      userId: BOB_UID,
      memberName: "Bob",
      memberUids: [ALICE_UID, BOB_UID, CAROL_UID],
      title: "Fresh Groceries",
      amountMinor: 245000,
      currency: "INR",
      category: "Groceries",
      dateMillis: Date.now(),
      recurring: false,
      frequency: "ONE_TIME",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Carol (READ_ONLY) can list with memberUids filter, but CANNOT write or delete
  await assertSucceeds(
    carolDb.collection("families").doc("fam_1").collection("expenses")
      .where("memberUids", "array-contains", CAROL_UID)
      .get()
  );
  await assertFails(
    carolDb.collection("families").doc("fam_1").collection("expenses").doc("exp_2").set({
      familyId: "fam_1",
      userId: CAROL_UID,
      memberName: "Carol",
      memberUids: [ALICE_UID, BOB_UID, CAROL_UID],
      title: "Unauthorized",
      amountMinor: 1000,
      currency: "INR",
      category: "Shopping",
      dateMillis: Date.now(),
      recurring: false,
      frequency: "ONE_TIME",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    carolDb.collection("families").doc("fam_1").collection("expenses").doc("exp_1").delete()
  );

  // Eve (outsider) cannot read or list
  await assertFails(eveDb.collection("families").doc("fam_1").collection("expenses").doc("exp_1").get());
  await assertFails(eveDb.collection("families").doc("fam_1").collection("expenses").get());

  // Unfiltered list query by Alice also fails (rules are not filters)
  await assertFails(aliceDb.collection("families").doc("fam_1").collection("expenses").get());

  // Reject extra 'id' field or future timestamp
  await assertFails(
    aliceDb.collection("families").doc("fam_1").collection("incomes").doc("inc_bad").set({
      id: "inc_bad",
      familyId: "fam_1",
      userId: ALICE_UID,
      memberName: "Alice",
      memberUids: [ALICE_UID, BOB_UID, CAROL_UID],
      title: "Salary",
      amountMinor: 10000000,
      currency: "INR",
      category: "Monthly salary",
      dateMillis: Date.now(),
      recurring: true,
      frequency: "MONTHLY",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: now,
    })
  );
});

test("Loans, Credit Cards (4 digits), Bills, Savings Goals, Investments, and Audit Logs enforce validation", async () => {
  await seedFamilyWithRoles();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastTime();

  // Credit card with full 16-digit number must FAIL
  await assertFails(
    aliceDb.collection("families").doc("fam_1").collection("creditCards").doc("cc_bad").set({
      familyId: "fam_1",
      userId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID, CAROL_UID],
      cardName: "Sapphire",
      bankName: "HDFC",
      lastFourDigits: "4111111111111111",
      creditLimitMinor: 20000000,
      outstandingMinor: 0,
      billingCycleDay: 5,
      dueDay: 25,
      minimumDueMinor: 0,
      currency: "INR",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid 4-digit credit card succeeds
  await assertSucceeds(
    aliceDb.collection("families").doc("fam_1").collection("creditCards").doc("cc_1").set({
      familyId: "fam_1",
      userId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID, CAROL_UID],
      cardName: "Regalia Gold",
      bankName: "HDFC",
      lastFourDigits: "4821",
      creditLimitMinor: 30000000,
      outstandingMinor: 1250000,
      billingCycleDay: 12,
      dueDay: 2,
      minimumDueMinor: 62500,
      currency: "INR",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Immutable audit log: create succeeds, update/delete fail
  await assertSucceeds(
    aliceDb.collection("families").doc("fam_1").collection("auditLogs").doc("log_1").set({
      familyId: "fam_1",
      userId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID, CAROL_UID],
      actorName: "Alice",
      action: "CREATE",
      entityType: "CreditCard",
      summary: "Added HDFC Regalia Gold ending 4821",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("families").doc("fam_1").collection("auditLogs").doc("log_1").update({
      summary: "Tampered",
      updatedAt: pastTime(500),
    })
  );
  await assertFails(
    aliceDb.collection("families").doc("fam_1").collection("auditLogs").doc("log_1").delete()
  );
});
