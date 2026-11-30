import * as admin from "firebase-admin";
import { onDocumentCreated } from "firebase-functions/v2/firestore";
import { onSchedule } from "firebase-functions/v2/scheduler";

admin.initializeApp();

const DATABASE_ID = "ai-studio-android-msmessen-a7abc6f8-bf80-4515-9777-a4727ff466b2";
const db = admin.firestore();
db.settings({ databaseId: DATABASE_ID });

/**
 * Send FCM push notification when a new message is created in a chat.
 */
export const onMessageCreated = onDocumentCreated(
  { document: "chats/{chatId}/messages/{messageId}", database: DATABASE_ID },
  async (event) => {
    const message = event.data?.data();
    if (!message) return;

    const participantUids: string[] = Array.isArray(message.participantUids)
      ? message.participantUids
      : [];
    const senderId: string = message.senderId ?? "";
    const senderName: string = message.senderName ?? "New Message";
    const recipients = participantUids.filter((uid) => uid !== senderId);
    if (recipients.length === 0) return;

    const chatSnap = await db.collection("chats").doc(event.params.chatId).get();
    const mutedBy: string[] = chatSnap.data()?.mutedByUids ?? [];

    const tokens: string[] = [];
    for (const uid of recipients) {
      if (mutedBy.includes(uid)) continue;
      const blockedSnap = await db
        .collection("users")
        .doc(uid)
        .collection("blocked")
        .doc(senderId)
        .get();
      if (blockedSnap.exists) continue;

      const userPrivate = await db.collection("users").doc(uid).get();
      const token = userPrivate.data()?.fcmToken;
      if (typeof token === "string" && token.length > 0) {
        tokens.push(token);
      }
    }

    if (tokens.length === 0) return;

    const bodyPreview =
      message.type === "text"
        ? String(message.text ?? "")
        : `Sent a ${String(message.type ?? "media")}`;

    await admin.messaging().sendEachForMulticast({
      tokens,
      notification: {
        title: senderName,
        body: bodyPreview.slice(0, 140),
      },
      data: {
        kind: "chat_message",
        chatId: event.params.chatId,
        senderId,
      },
    });
  }
);

/**
 * Send high-priority FCM notification for incoming voice/video WebRTC calls.
 */
export const onCallCreated = onDocumentCreated(
  { document: "calls/{callId}", database: DATABASE_ID },
  async (event) => {
    const call = event.data?.data();
    if (!call || call.status !== "ringing") return;

    const callerId: string = call.callerId ?? "";
    const callerName: string = call.callerName ?? "Incoming Call";
    const callType: string = call.callType === "video" ? "Video Call" : "Voice Call";
    const recipients: string[] = (call.participantUids ?? []).filter(
      (uid: string) => uid !== callerId
    );

    const tokens: string[] = [];
    for (const uid of recipients) {
      const userPrivate = await db.collection("users").doc(uid).get();
      const token = userPrivate.data()?.fcmToken;
      if (typeof token === "string" && token.length > 0) {
        tokens.push(token);
      }
    }
    if (tokens.length === 0) return;

    await admin.messaging().sendEachForMulticast({
      tokens,
      android: { priority: "high" },
      notification: {
        title: `Incoming ${callType}`,
        body: `${callerName} is calling you on MS Messenger`,
      },
      data: {
        kind: "incoming_call",
        callId: event.params.callId,
        callType: String(call.callType ?? "voice"),
        callerId,
      },
    });
  }
);

/**
 * Scheduled hourly job to purge expired 24-hour statuses.
 */
export const cleanupExpiredStatuses = onSchedule("every 60 minutes", async () => {
  const nowMillis = Date.now();
  const expired = await db
    .collection("statuses")
    .where("expiresAtMillis", "<=", nowMillis)
    .limit(200)
    .get();

  if (expired.empty) return;

  const batch = db.batch();
  expired.docs.forEach((doc) => batch.delete(doc.ref));
  await batch.commit();
});
