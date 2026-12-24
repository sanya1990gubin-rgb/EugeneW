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
const CHARLIE_UID = "charlie_789";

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

test("Unauthenticated users cannot read or write groups, invites, folders, or history", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("groups").get());
  await assertFails(unauthDb.collection("groupInvites").doc("K7M9P2Q4").get());
  await assertFails(
    unauthDb.collection("groups").doc("grp_1").set({
      name: "Secret",
      joinCode: "K7M9P2Q4",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(unauthDb.collection("groups").doc("grp_1").collection("history").get());
});

test("Owner can create group + invite atomically; listing invites or unfiltered groups fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  const batch = aliceDb.batch();
  batch.set(aliceDb.collection("groups").doc("grp_1"), {
    name: "Семья",
    joinCode: "K7M9P2Q4",
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID],
    createdAt: now,
    updatedAt: now,
  });
  batch.set(aliceDb.collection("groupInvites").doc("K7M9P2Q4"), {
    groupId: "grp_1",
    groupName: "Семья",
    ownerId: ALICE_UID,
    createdAt: now,
  });
  await assertSucceeds(batch.commit());

  // Filtered query matching Kotlin repository succeeds
  await assertSucceeds(
    aliceDb.collection("groups").where("memberUids", "array-contains", ALICE_UID).get()
  );

  // Unfiltered list on groups and any list on groupInvites must fail
  await assertFails(aliceDb.collection("groups").get());
  await assertFails(aliceDb.collection("groupInvites").get());

  // Tampered future timestamp or extra id field fails
  await assertFails(
    aliceDb.collection("groups").doc("grp_bad_time").set({
      name: "Future",
      joinCode: "A2B3C4D5",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      createdAt: new Date(Date.now() + 60000),
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("groups").doc("grp_bad_id").set({
      id: "grp_bad_id",
      name: "ExtraId",
      joinCode: "A2B3C4D5",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Invite lookup + join + folder/history sync with deviceName + leave flow", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // Alice creates group & invite
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_sync").set({
      name: "Работа",
      joinCode: "M4N5P6Q7",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("groupInvites").doc("M4N5P6Q7").set({
      groupId: "grp_sync",
      groupName: "Работа",
      ownerId: ALICE_UID,
      createdAt: now,
    })
  );

  // Bob looks up invite by exact joinCode
  const inviteSnap = await assertSucceeds(bobDb.collection("groupInvites").doc("M4N5P6Q7").get());
  if (inviteSnap.data().groupId !== "grp_sync") {
    throw new Error("Expected groupId grp_sync");
  }

  // Non-member cannot read group or its subcollections before joining
  await assertFails(bobDb.collection("groups").doc("grp_sync").get());
  await assertFails(bobDb.collection("groups").doc("grp_sync").collection("folders").get());
  await assertFails(bobDb.collection("groups").doc("grp_sync").collection("history").get());

  // Bob cannot add Charlie when joining
  await assertFails(
    bobDb.collection("groups").doc("grp_sync").update({
      memberUids: [ALICE_UID, CHARLIE_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob joins with himself only
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_sync").update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Alice adds a folder bookmark
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_sync").collection("folders").doc("fld_1").set({
      groupId: "grp_sync",
      folderName: "Документация",
      title: "Kotlin Docs",
      url: "https://kotlinlang.org/docs/home.html",
      addedByUid: ALICE_UID,
      deviceName: "POCO F6",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob writes a history entry tagged with his deviceName
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_sync").collection("history").doc("hist_1").set({
      groupId: "grp_sync",
      title: "Jetpack Compose",
      url: "https://developer.android.com/compose",
      authorUid: BOB_UID,
      deviceName: "Pixel 9",
      createdAt: now,
    })
  );

  // Invalid javascript: URL rejected
  await assertFails(
    bobDb.collection("groups").doc("grp_sync").collection("history").doc("hist_bad").set({
      groupId: "grp_sync",
      title: "Bad",
      url: "javascript:alert(1)",
      authorUid: BOB_UID,
      deviceName: "Pixel 9",
      createdAt: now,
    })
  );

  // Both Alice and Bob can list folders & history
  await assertSucceeds(aliceDb.collection("groups").doc("grp_sync").collection("history").get());
  await assertSucceeds(bobDb.collection("groups").doc("grp_sync").collection("folders").get());

  // Bob can rename a folder item (partial update)
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_sync").collection("folders").doc("fld_1").update({
      folderName: "Android",
      title: "Kotlin Docs",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Charlie (non-member) still denied
  await assertFails(charlieDb.collection("groups").doc("grp_sync").collection("history").get());

  // Bob cannot delete Alice's folder item, but Alice (owner) can
  await assertFails(
    bobDb.collection("groups").doc("grp_sync").collection("folders").doc("fld_1").delete()
  );

  // Bob can leave the group
  await assertSucceeds(
    bobDb.collection("groups").doc("grp_sync").update({
      memberUids: [ALICE_UID],
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // After leaving, Bob loses access immediately
  await assertFails(bobDb.collection("groups").doc("grp_sync").collection("history").get());

  // Owner cannot leave (must delete group instead)
  await assertFails(
    aliceDb.collection("groups").doc("grp_sync").update({
      memberUids: [],
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Owner can delete folder & group
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_sync").collection("folders").doc("fld_1").delete()
  );
  await assertSucceeds(aliceDb.collection("groups").doc("grp_sync").delete());
  await assertSucceeds(aliceDb.collection("groupInvites").doc("M4N5P6Q7").delete());
});
