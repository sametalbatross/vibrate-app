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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validPatternPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    name: "Akşam Rahatlama",
    category: "RELAX",
    speedMultiplier: 1.25,
    repeatLoop: true,
    favorite: false,
    durationsMs: [180, 140, 320, 260],
    amplitudes: [210, 0, 255, 0],
    totalDurationMs: 900,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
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

test("Unauthenticated user: cannot list, get, create, update, or delete patterns", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("patterns").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("patterns")
      .doc("pat_1")
      .set(validPatternPayload(ALICE_UID))
  );
  await assertFails(unauthDb.collection("patterns").get());
});

test("Authenticated owner: list empty subcollection, create, get, toggleFavorite, edit, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const patternsRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("patterns");

  // Empty subcollection list mirrors PatternRepository.observePatterns
  await assertSucceeds(patternsRef.get());

  // Create mirrors PatternRepository.createPattern (no @DocumentId `id` field)
  const docRef = patternsRef.doc("pat_1");
  await assertSucceeds(docRef.set(validPatternPayload(ALICE_UID)));

  // Read single document and list populated collection
  await assertSucceeds(docRef.get());
  await assertSucceeds(patternsRef.get());

  // Partial update Action 1: toggleFavorite
  await assertSucceeds(
    docRef.update({
      favorite: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Partial update Action 2: edit pattern properties
  await assertSucceeds(
    docRef.update({
      name: "Derin Masaj",
      category: "MASSAGE",
      speedMultiplier: 1.5,
      repeatLoop: false,
      favorite: true,
      durationsMs: [250, 120, 250],
      amplitudes: [240, 0, 240],
      totalDurationMs: 620,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Delete mirrors PatternRepository.deletePattern
  await assertSucceeds(docRef.delete());
});

test("Cross-user isolation: Alice cannot read, list, update, or delete Bob's patterns", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("patterns")
      .doc("bob_pat_1")
      .set(validPatternPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobPatterns = aliceDb
    .collection("users")
    .doc(BOB_UID)
    .collection("patterns");

  await assertFails(bobPatterns.get());
  await assertFails(bobPatterns.doc("bob_pat_1").get());
  await assertFails(
    bobPatterns.doc("bob_pat_1").update({
      favorite: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobPatterns.doc("bob_pat_1").delete());
  await assertFails(
    bobPatterns.doc("alice_inject").set(validPatternPayload(ALICE_UID))
  );
});

test("Red Team: reject shadow fields, @DocumentId id key, identity spoofing, and immutable tampering", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const patternsRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("patterns");

  // Extra @DocumentId `id` field on create
  await assertFails(
    patternsRef
      .doc("pat_with_id")
      .set(validPatternPayload(ALICE_UID, { id: "pat_with_id" }))
  );

  // Ghost field injection
  await assertFails(
    patternsRef
      .doc("pat_ghost")
      .set(validPatternPayload(ALICE_UID, { isVerified: true }))
  );

  // Identity spoofing inside userId field
  await assertFails(
    patternsRef.doc("pat_spoof").set(validPatternPayload(BOB_UID))
  );

  // Valid seed document for update attacks
  const docRef = patternsRef.doc("pat_immutable");
  await assertSucceeds(docRef.set(validPatternPayload(ALICE_UID)));

  // Reject modifying immutable createdAt
  await assertFails(
    docRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject modifying immutable userId
  await assertFails(
    docRef.update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field on update
  await assertFails(
    docRef.update({
      favorite: true,
      role: "admin",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Red Team: reject invalid bounds, mismatched arrays, bad categories, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const patternsRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("patterns");

  // Empty name
  await assertFails(
    patternsRef.doc("pat_empty_name").set(validPatternPayload(ALICE_UID, { name: "" }))
  );

  // Oversized name (> 60 chars)
  await assertFails(
    patternsRef
      .doc("pat_long_name")
      .set(validPatternPayload(ALICE_UID, { name: "a".repeat(61) }))
  );

  // Invalid category enum
  await assertFails(
    patternsRef
      .doc("pat_bad_cat")
      .set(validPatternPayload(ALICE_UID, { category: "UNKNOWN" }))
  );

  // Mismatched durationsMs and amplitudes length
  await assertFails(
    patternsRef.doc("pat_mismatch").set(
      validPatternPayload(ALICE_UID, {
        durationsMs: [100, 100],
        amplitudes: [200],
      })
    )
  );

  // Out-of-range speedMultiplier
  await assertFails(
    patternsRef
      .doc("pat_bad_speed")
      .set(validPatternPayload(ALICE_UID, { speedMultiplier: 9.5 }))
  );

  // Future timestamp tampering
  await assertFails(
    patternsRef.doc("pat_future_ts").set(
      validPatternPayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
    )
  );
});
