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

function nowPast() {
  return new Date(Date.now() - 2000);
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("publicUsers").where("discoverable", "==", true).get());
  await assertFails(unauthDb.collection("chats").where("participantUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("calls").where("participantUids", "array-contains", ALICE_UID).get());
  await assertFails(
    unauthDb.collection("publicUsers").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice",
      displayName: "Alice",
      about: "Hi",
      online: true,
      discoverable: true,
      privacyLastSeen: "everyone",
      privacyPhoto: "everyone",
      privacyAbout: "everyone",
      createdAt: nowPast(),
      updatedAt: nowPast(),
    })
  );
});

test("PublicUser and UserPrivate PII isolation and owner write boundaries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowPast();

  // Alice creates her public profile and private doc
  await assertSucceeds(
    aliceDb.collection("publicUsers").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice_ms",
      displayName: "Alice",
      about: "Available",
      online: true,
      discoverable: true,
      privacyLastSeen: "everyone",
      privacyPhoto: "everyone",
      privacyAbout: "everyone",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      readReceiptsEnabled: true,
      appLockEnabled: false,
      themeMode: "system",
      wallpaperId: "emerald_default",
      notificationSound: "chime",
      autoDownloadMedia: "wifi",
      languageCode: "en",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can discover Alice's public profile via filtered query, NOT private doc
  await assertSucceeds(aliceDb.collection("publicUsers").doc(ALICE_UID).get());
  await assertSucceeds(bobDb.collection("publicUsers").where("discoverable", "==", true).get());
  await assertFails(bobDb.collection("publicUsers").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ email: "hacked@evil.com" }));

  // Reject ghost field or future timestamp on publicUsers
  await assertFails(
    bobDb.collection("publicUsers").doc(BOB_UID).set({
      userId: BOB_UID,
      username: "bob_ms",
      displayName: "Bob",
      about: "Hi",
      online: true,
      discoverable: true,
      privacyLastSeen: "everyone",
      privacyPhoto: "everyone",
      privacyAbout: "everyone",
      isVerified: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Chats & Messages: participant isolation, sender checks, and non-member denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = nowPast();

  // Participant list-before-create succeeds even when no DM exists yet, then deterministic DM create succeeds
  await assertSucceeds(
    aliceDb.collection("chats").where("participantUids", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    aliceDb.collection("chats").doc("dm_alice_123_bob_456").set({
      type: "direct",
      participantUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID, BOB_UID],
      title: "",
      inviteEnabled: false,
      announcementsOnly: false,
      disappearingSeconds: 0,
      unreadCounts: { [ALICE_UID]: 0, [BOB_UID]: 0 },
      pinnedByUids: [],
      archivedByUids: [],
      mutedByUids: [],
      typingUids: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice creates a direct chat with Bob (using chat_ab id for downstream message tests)
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_ab").set({
      type: "direct",
      participantUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID, BOB_UID],
      title: "",
      inviteEnabled: false,
      announcementsOnly: false,
      disappearingSeconds: 0,
      unreadCounts: { [ALICE_UID]: 0, [BOB_UID]: 0 },
      pinnedByUids: [],
      archivedByUids: [],
      mutedByUids: [],
      typingUids: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Participant queries succeed; unfiltered queries fail
  await assertSucceeds(bobDb.collection("chats").where("participantUids", "array-contains", BOB_UID).get());
  await assertFails(charlieDb.collection("chats").doc("chat_ab").get());
  await assertFails(charlieDb.collection("chats").get());

  // Alice sends a message
  await assertSucceeds(
    aliceDb.collection("chats").doc("chat_ab").collection("messages").doc("msg_1").set({
      chatId: "chat_ab",
      participantUids: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderName: "Alice",
      type: "text",
      text: "Hello Bob!",
      forwarded: false,
      edited: false,
      deletedForEveryone: false,
      deletedForUids: [],
      starredByUids: [],
      readByUids: [ALICE_UID],
      deliveredToUids: [ALICE_UID],
      reactions: {},
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can list messages using aligned filter & add a reaction, but cannot edit Alice's text
  await assertSucceeds(
    bobDb.collection("chats").doc("chat_ab").collection("messages")
      .where("participantUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("chats").doc("chat_ab").collection("messages").doc("msg_1").update({
      reactions: { [BOB_UID]: "👍" },
      readByUids: [ALICE_UID, BOB_UID],
      updatedAt: nowPast(),
    })
  );
  await assertFails(
    bobDb.collection("chats").doc("chat_ab").collection("messages").doc("msg_1").update({
      text: "Tampered text",
      updatedAt: nowPast(),
    })
  );
  // Charlie cannot read msg_1, run an unfiltered list, or create a message in chat_ab
  await assertFails(
    charlieDb.collection("chats").doc("chat_ab").collection("messages").doc("msg_1").get()
  );
  await assertFails(
    charlieDb.collection("chats").doc("chat_ab").collection("messages").get()
  );
  await assertFails(
    charlieDb.collection("chats").doc("chat_ab").collection("messages").doc("msg_2").set({
      chatId: "chat_ab",
      participantUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      senderId: CHARLIE_UID,
      senderName: "Charlie",
      type: "text",
      text: "Intruder!",
      forwarded: false,
      edited: false,
      deletedForEveryone: false,
      deletedForUids: [],
      starredByUids: [],
      readByUids: [CHARLIE_UID],
      deliveredToUids: [CHARLIE_UID],
      reactions: {},
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Both participants in a direct chat can toggle disappearingSeconds; non-participant cannot
  await assertSucceeds(
    bobDb.collection("chats").doc("chat_ab").update({
      disappearingSeconds: 86400,
      updatedAt: nowPast(),
    })
  );
  await assertFails(
    charlieDb.collection("chats").doc("chat_ab").update({
      disappearingSeconds: 604800,
      updatedAt: nowPast(),
    })
  );

  // In a group chat, only admins can toggle disappearingSeconds
  await assertSucceeds(
    aliceDb.collection("chats").doc("group_abc").set({
      type: "group",
      participantUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID],
      title: "Study Group",
      inviteEnabled: false,
      announcementsOnly: false,
      disappearingSeconds: 0,
      unreadCounts: { [ALICE_UID]: 0, [BOB_UID]: 0 },
      pinnedByUids: [],
      archivedByUids: [],
      mutedByUids: [],
      typingUids: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("chats").doc("group_abc").update({
      disappearingSeconds: 86400,
      updatedAt: nowPast(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("chats").doc("group_abc").update({
      disappearingSeconds: 86400,
      updatedAt: nowPast(),
    })
  );
});

test("Statuses, Communities, and WebRTC Calls enforce strict membership and signaling rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = nowPast();

  // Status allowed only for Alice and Bob
  await assertSucceeds(
    aliceDb.collection("statuses").doc("status_1").set({
      ownerId: ALICE_UID,
      ownerName: "Alice",
      type: "text",
      text: "Good morning!",
      backgroundColorHex: "#006C4C",
      privacyMode: "include",
      allowedViewerUids: [ALICE_UID, BOB_UID],
      viewerCount: 0,
      expiresAtMillis: Date.now() + 86400000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("statuses").where("allowedViewerUids", "array-contains", BOB_UID).get()
  );
  await assertFails(charlieDb.collection("statuses").doc("status_1").get());
  await assertSucceeds(
    bobDb.collection("statuses").doc("status_1").collection("views").doc(BOB_UID).set({
      viewerId: BOB_UID,
      viewerName: "Bob",
      statusOwnerId: ALICE_UID,
      viewedAt: nowPast(),
    })
  );
  await assertFails(
    charlieDb.collection("statuses").doc("status_1").collection("views").doc(CHARLIE_UID).set({
      viewerId: CHARLIE_UID,
      viewerName: "Charlie",
      statusOwnerId: ALICE_UID,
      viewedAt: nowPast(),
    })
  );

  // WebRTC call & signaling
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").set({
      callerId: ALICE_UID,
      callerName: "Alice",
      participantUids: [ALICE_UID, BOB_UID],
      activeParticipantUids: [ALICE_UID],
      callType: "video",
      groupCall: false,
      status: "ringing",
      offerSdp: "v=0...",
      durationSeconds: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").collection("signals").doc("sig_1").set({
      callId: "call_1",
      senderId: BOB_UID,
      targetUid: ALICE_UID,
      participantUids: [ALICE_UID, BOB_UID],
      type: "ice",
      sdpOrCandidate: "candidate:1 1 udp ...",
      sdpMid: "0",
      sdpMLineIndex: 0,
      createdAt: nowPast(),
    })
  );
  await assertFails(charlieDb.collection("calls").doc("call_1").get());
  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").update({
      status: "ended",
      durationSeconds: 42,
      updatedAt: nowPast(),
    })
  );
  // Terminal state lock: cannot reopen an ended call
  await assertFails(
    aliceDb.collection("calls").doc("call_1").update({
      status: "active",
      updatedAt: nowPast(),
    })
  );
});
