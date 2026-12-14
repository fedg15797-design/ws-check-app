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

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("check_backups")
      .get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cloud_notes")
      .doc("note_1")
      .set({
        userId: ALICE_UID,
        title: "Hack",
        content: "Unauthorized",
        category: "numbers",
        pinned: false,
        createdAt: past,
        updatedAt: past,
      })
  );
});

test("User profile: owner create, partial update, no listing, cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      waUsername: "alice_wa",
      waUserId: "1001",
      language: "en",
      themeMode: "system",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Partial update allowed fields while preserving createdAt/userId
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      language: "bn",
      themeMode: "dark",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Listing /users is strictly forbidden
  await assertFails(aliceDb.collection("users").get());

  // Cross-user read/write forbidden
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ghost field / privilege escalation rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Check backups: owner create, list, partial update, delete; reject invalid payloads & cross-user", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  const backupsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("check_backups");

  // Empty subcollection list query succeeds (Kotlin observeBackups parity)
  await assertSucceeds(backupsCol.orderBy("createdAt", "desc").get());

  // Valid create payload (no @DocumentId `id` field, optional `note` omitted or valid)
  await assertSucceeds(
    backupsCol.doc("backup_1").set({
      userId: ALICE_UID,
      title: "Morning BD Batch",
      checkedAt: "2026-12-14 09:05",
      hasWaCount: 2,
      noWaCount: 1,
      errorCount: 0,
      hasWaPreview: ["+8801711111111", "+8801822222222"],
      noWaPreview: ["+8801933333333"],
      note: "Verified batch",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Partial update of title/note succeeds
  await assertSucceeds(
    backupsCol.doc("backup_1").update({
      title: "Morning BD Batch (Synced)",
      note: "Updated note",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject extra `id` field from @DocumentId trap
  await assertFails(
    backupsCol.doc("backup_bad_id").set({
      id: "backup_bad_id",
      userId: ALICE_UID,
      title: "Bad ID",
      checkedAt: "2026-12-14 09:05",
      hasWaCount: 0,
      noWaCount: 0,
      errorCount: 0,
      hasWaPreview: [],
      noWaPreview: [],
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject future timestamp
  await assertFails(
    backupsCol.doc("backup_future").set({
      userId: ALICE_UID,
      title: "Future",
      checkedAt: "2026-12-14 09:05",
      hasWaCount: 0,
      noWaCount: 0,
      errorCount: 0,
      hasWaPreview: [],
      noWaPreview: [],
      createdAt: new Date(Date.now() + 60000),
      updatedAt: past,
    })
  );

  // Reject immutable createdAt mutation on update
  await assertFails(
    backupsCol.doc("backup_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read/list/delete denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("check_backups")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("check_backups")
      .doc("backup_1")
      .delete()
  );

  // Owner delete succeeds
  await assertSucceeds(backupsCol.doc("backup_1").delete());
});

test("Cloud notes: owner create, toggle pin, edit, list, delete; reject invalid enum & cross-user", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  const notesCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("cloud_notes");

  await assertSucceeds(
    notesCol.doc("note_1").set({
      userId: ALICE_UID,
      title: "VIP Numbers",
      content: "+8801711111111\n+8801822222222",
      category: "numbers",
      pinned: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Toggle pin partial update
  await assertSucceeds(
    notesCol.doc("note_1").update({
      pinned: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // List query matching Kotlin repository
  await assertSucceeds(notesCol.orderBy("updatedAt", "desc").get());

  // Invalid category rejected
  await assertFails(
    notesCol.doc("note_bad_cat").set({
      userId: ALICE_UID,
      title: "Invalid",
      content: "Body",
      category: "invalid_category",
      pinned: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Cross-user access denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cloud_notes")
      .doc("note_1")
      .get()
  );

  await assertSucceeds(notesCol.doc("note_1").delete());
});
