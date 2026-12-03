const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfilePayload(uid, ts) {
  return {
    userId: uid,
    displayName: "Raka Runner",
    coins: 150,
    highScore: 0,
    totalRuns: 0,
    totalDistanceMeters: 0,
    multiplierLevel: 1,
    selectedCharacterId: "raka",
    selectedBoardId: "classic",
    ownedCharacters: ["raka"],
    ownedBoards: ["classic"],
    hoverboardCount: 3,
    magnetLevel: 1,
    jetpackLevel: 1,
    sneakersLevel: 1,
    doubleScoreLevel: 1,
    soundEnabled: true,
    hapticsEnabled: true,
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated user: denied across profiles, missions, runs, and leaderboard", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, ts)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("missions").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("runs").get());
  await assertFails(unauthDb.collection("leaderboard").where("bestScore", ">=", 0).get());
});

test("Owner profile create & partial update succeed; cross-user & ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  // Create Alice's profile
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, ts))
  );

  // Partial update on allowed mutable fields
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      coins: 320,
      highScore: 4200,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject createdAt tampering
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set(validProfilePayload(BOB_UID, new Date(Date.now() + 60000)))
  );

  // Cross-user read/write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ coins: 999999, updatedAt: new Date(Date.now() - 1000) }));
});

test("User missions & runs subcollections enforce owner isolation and schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("missions").doc("m_coins_100").set({
      userId: ALICE_UID,
      title: "Pemburu Koin Pemula",
      description: "Kumpulkan 100 koin emas di rel metro",
      type: "COLLECT_COINS",
      targetValue: 100,
      currentProgress: 25,
      rewardCoins: 120,
      claimed: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("missions").doc("m_coins_100").update({
      currentProgress: 100,
      claimed: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("missions").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("runs").doc("run_1").set({
      userId: ALICE_UID,
      score: 4200,
      coinsEarned: 45,
      distanceMeters: 620,
      characterId: "raka",
      createdAt: ts,
    })
  );

  // Reject @DocumentId `id` inside run payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("runs").doc("run_2").set({
      id: "run_2",
      userId: ALICE_UID,
      score: 100,
      coinsEarned: 5,
      distanceMeters: 40,
      characterId: "raka",
      createdAt: ts,
    })
  );

  // Cross-user subcollection reads/writes fail
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("missions").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("runs").get());
});

test("Global leaderboard allows authenticated query-aligned read and owner-only write", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 4000);

  await assertSucceeds(
    aliceDb.collection("leaderboard").doc(ALICE_UID).set({
      userId: ALICE_UID,
      playerName: "Raka",
      bestScore: 5200,
      bestDistanceMeters: 800,
      characterId: "raka",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Query aligned with rule (`bestScore >= 0`) succeeds for any signed-in player
  await assertSucceeds(
    bobDb.collection("leaderboard").where("bestScore", ">=", 0).orderBy("bestScore", "desc").limit(25).get()
  );

  // Unfiltered list query without bestScore >= 0 filter is rejected
  await assertFails(bobDb.collection("leaderboard").get());

  // Bob cannot overwrite Alice's leaderboard entry
  await assertFails(
    bobDb.collection("leaderboard").doc(ALICE_UID).update({
      bestScore: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
