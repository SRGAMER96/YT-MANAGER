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

test("Unauthenticated requests are denied across all collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("channels").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("uploadJobs").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("notifications").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("activityLogs").get());
});

test("Owner can create and partially update UserProfile; cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Creator",
      email: "alice@example.com",
      darkTheme: true,
      reducedMotion: false,
      compactMetrics: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      activeChannelId: "UC_CHANNEL_1",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt mutation and ghost fields
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob cannot read or write Alice's profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can create, update, list, and delete ConnectedChannel; cross-user & @DocumentId id rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("channels").doc("UC_12345").set({
      userId: ALICE_UID,
      channelId: "UC_12345",
      title: "Alice Tech Studio",
      customUrl: "@alicetech",
      connectionStatus: "CONNECTED",
      defaultChannel: true,
      subscriberCount: 15000,
      viewCount: 420000,
      videoCount: 42,
      hiddenSubscriberCount: false,
      lastSyncedAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("channels").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("channels").doc("UC_12345").update({
      subscriberCount: 15250,
      connectionStatus: "CONNECTED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject extra `id` field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("channels").doc("UC_999").set({
      id: "UC_999",
      userId: ALICE_UID,
      channelId: "UC_999",
      title: "Bad Doc",
      connectionStatus: "CONNECTED",
      defaultChannel: false,
      subscriberCount: 0,
      viewCount: 0,
      videoCount: 0,
      hiddenSubscriberCount: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("channels").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("channels").doc("UC_12345").delete());
});

test("UploadJob enforces terminal COMPLETED lock and owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("uploadJobs").doc("job_1").set({
      userId: ALICE_UID,
      channelId: "UC_12345",
      sourceType: "LOCAL_FILE",
      sourceLabel: "launch_trailer.mp4",
      title: "Launch Trailer",
      privacyStatus: "private",
      status: "UPLOADING",
      progressPercent: 45,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("uploadJobs").doc("job_1").update({
      status: "COMPLETED",
      progressPercent: 100,
      youtubeVideoId: "dQw4w9WgXcQ",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Terminal COMPLETED state cannot be modified
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("uploadJobs").doc("job_1").update({
      status: "FAILED",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Notifications and immutable ActivityLogs enforce schema and ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_1").set({
      userId: ALICE_UID,
      channelId: "UC_12345",
      severity: "INFO",
      title: "Channel Connected",
      message: "OAuth token encrypted and stored.",
      read: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_1").update({
      read: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("activityLogs").doc("log_1").set({
      userId: ALICE_UID,
      channelId: "UC_12345",
      action: "OAUTH_CONNECT",
      summary: "Connected Alice Tech Studio",
      outcome: "SUCCESS",
      createdAt: now,
    })
  );

  // ActivityLog cannot be updated after creation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("activityLogs").doc("log_1").update({
      outcome: "FAILED",
    })
  );
});
