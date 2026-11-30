const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_scholar_123";
const BOB_UID = "bob_scholar_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

function buildValidProfilePayload(uid, timestamp) {
  return {
    userId: uid,
    displayName: "Rahul Thakur",
    email: "rahul@example.com",
    targetExam: "CSIR_NET",
    dailyGoalMinutes: 45,
    streakDays: 0,
    githubPagesUrl: "https://rahulthakurpatan.github.io/lifescienceacademy/",
    subscriptionTier: "FREE",
    createdAt: timestamp,
    updatedAt: timestamp,
  };
}

function buildValidProgressPayload(timestamp) {
  return {
    unitId: 1,
    status: "IN_PROGRESS",
    scrollPercent: 25,
    bookmarked: false,
    createdAt: timestamp,
    updatedAt: timestamp,
  };
}

test("Unauthenticated user: denied all reads and writes on users and chapterProgress", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .set(buildValidProfilePayload(ALICE_UID, past))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chapterProgress")
      .get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chapterProgress")
      .doc("u01_s01_c01")
      .set(buildValidProgressPayload(past))
  );
});

test("UserProfile: Kotlin create, preferences update, Play Billing update, and account delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Mirror UserCloudRepository.ensureProfileInitialized
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .set(buildValidProfilePayload(ALICE_UID, created))
  );

  // Read own profile succeeds; listing /users is denied (PII isolation)
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("users").get());

  // Mirror UserCloudRepository.updateStudyPreferences
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      targetExam: "MH_SET",
      dailyGoalMinutes: 60,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Mirror streak update inside UserCloudRepository.recordChapterStudy
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      streakDays: 3,
      lastStudiedChapterId: "u01_s01_c01",
      lastStudiedDateKey: "2026-11-30",
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  // Mirror UserCloudRepository.syncSubscriptionEntitlement
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      subscriptionTier: "PRO",
      subscriptionProductId: "lsa_pro_yearly",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Mirror UserCloudRepository.deleteAllUserCloudData
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).delete());
});

test("UserProfile: rejects cross-user access, ghost fields, immutable mutation, future timestamps, and invalid enums", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .set(buildValidProfilePayload(BOB_UID, created));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .set(buildValidProfilePayload(ALICE_UID, created))
  );

  // Cross-user isolation
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).delete());

  // Ghost field / shadow update rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Immutable createdAt mutation rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      dailyGoalMinutes: 90,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Invalid exam enum & out-of-bounds daily goal rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      targetExam: "INVALID_EXAM",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      dailyGoalMinutes: 5,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("ChapterProgress subcollection: owner list/create/update/delete succeed; cross-user and invalid writes fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Empty subcollection list query succeeds (mirrors UserCloudRepository.observeChapterProgress)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("chapterProgress").get()
  );

  // Create chapterProgress (NO @DocumentId `chapterId` or `id` key in map)
  const docRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("chapterProgress")
    .doc("u01_s01_c01");
  await assertSucceeds(docRef.set(buildValidProgressPayload(created)));

  // Partial update to MASTERED + bookmarked
  await assertSucceeds(
    docRef.update({
      status: "MASTERED",
      scrollPercent: 100,
      bookmarked: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject extra `id` field on fresh create
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chapterProgress")
      .doc("u01_s01_c02")
      .set({
        id: "u01_s01_c02",
        ...buildValidProgressPayload(created),
      })
  );

  // Reject mutating immutable unitId on update
  await assertFails(
    docRef.update({
      unitId: 2,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject out-of-range scrollPercent or invalid status
  await assertFails(
    docRef.update({
      scrollPercent: 150,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    docRef.update({
      status: "SKIPPED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user Bob denied read/list/update/delete on Alice's progress
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("chapterProgress").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chapterProgress")
      .doc("u01_s01_c01")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chapterProgress")
      .doc("u01_s01_c01")
      .delete()
  );

  // Owner delete succeeds (Account Deletion batch cleanup)
  await assertSucceeds(docRef.delete());
});
