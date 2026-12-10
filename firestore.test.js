const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

test("Unauthenticated user cannot read or write schedules or overrides", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("schedules").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("overrides").doc("2026-12-01_op1").set({
      userId: ALICE_UID,
      dateISO: "2026-12-01",
      operatorId: "op1",
      code: "FERIE",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create and partially update schedule and overrides; ghost fields and immutable mutations fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  const scheduleRef = aliceDb.collection("users").doc(ALICE_UID).collection("schedules").doc("default");
  await assertSucceeds(
    scheduleRef.set({
      userId: ALICE_UID,
      anchorISO: "2026-12-01",
      themeMode: "DARK",
      operators: [
        { id: "op1", name: "Operatore 1", cycleOffset: 0, isJolly: false, enabled: true },
      ],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    scheduleRef.update({
      themeMode: "LIGHT",
      swapRequests: [
        {
          id: "swap_1",
          requesterId: "op1",
          requesterName: "Operatore 1",
          targetOperatorId: "op2",
          targetOperatorName: "Operatore 2",
          type: "SAME_DAY",
          requesterDateISO: "2026-12-06",
          requesterShiftCode: "M",
          targetDateISO: "2026-12-06",
          targetShiftCode: "P",
          status: "PENDING",
          createdAtEpochMs: 1733500000000,
        },
      ],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    scheduleRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  const ovRef = aliceDb.collection("users").doc(ALICE_UID).collection("overrides").doc("2026-12-06_op1");
  await assertSucceeds(
    ovRef.set({
      userId: ALICE_UID,
      dateISO: "2026-12-06",
      operatorId: "op1",
      code: "EXTRA",
      note: "Copertura turno",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("overrides").doc("2026-12-07_op1").set({
      userId: ALICE_UID,
      dateISO: "2026-12-07",
      operatorId: "op1",
      code: "MAL",
      isAdmin: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject invalid code
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("overrides").doc("2026-12-08_op1").set({
      userId: ALICE_UID,
      dateISO: "2026-12-08",
      operatorId: "op1",
      code: "INVALID",
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Cross-user isolation: Bob cannot read or modify Alice's schedule or overrides", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const now = new Date(Date.now() - 5000);
    await ctx.firestore().collection("users").doc(ALICE_UID).collection("schedules").doc("default").set({
      userId: ALICE_UID,
      anchorISO: "2026-12-01",
      themeMode: "SYSTEM",
      operators: [{ id: "op1", name: "Op 1", cycleOffset: 0, isJolly: false, enabled: true }],
      createdAt: now,
      updatedAt: now,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("schedules").doc("default").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("overrides").get());
});
