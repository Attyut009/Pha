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

test("Unauthenticated user cannot read or write profile or levelScores", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("levelScores").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Ghost",
      highestUnlockedLevel: 1,
      totalCoins: 0,
      totalScore: 0,
      soundEnabled: true,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create and update PlayerProfile with Kotlin-aligned payload", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Phantom Ace",
      highestUnlockedLevel: 1,
      totalCoins: 0,
      totalScore: 0,
      soundEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      highestUnlockedLevel: 2,
      totalCoins: 125,
      totalScore: 4200,
      soundEnabled: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject out-of-range level
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      highestUnlockedLevel: 99,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can create, update, and list levelScores; rejects extra id field", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("levelScores").doc("level_1").set({
      userId: ALICE_UID,
      levelNumber: 1,
      bestScore: 1850,
      stars: 2,
      completed: true,
      maxWeaponTier: 3,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("levelScores").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("levelScores").doc("level_1").update({
      bestScore: 3200,
      stars: 3,
      completed: true,
      maxWeaponTier: 4,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject @DocumentId `id` written into document body
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("levelScores").doc("level_2").set({
      id: "level_2",
      userId: ALICE_UID,
      levelNumber: 2,
      bestScore: 500,
      stars: 1,
      completed: true,
      maxWeaponTier: 2,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Cross-user access to profile and levelScores is denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const now = new Date(Date.now() - 5000);
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      highestUnlockedLevel: 3,
      totalCoins: 50,
      totalScore: 900,
      soundEnabled: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(BOB_UID).collection("levelScores").doc("level_1").set({
      userId: BOB_UID,
      levelNumber: 1,
      bestScore: 900,
      stars: 2,
      completed: true,
      maxWeaponTier: 2,
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("levelScores").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("levelScores").doc("level_1").update({
      bestScore: 99999,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
