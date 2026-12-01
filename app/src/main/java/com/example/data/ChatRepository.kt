package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun observeChats(userId: String): Flow<List<Chat>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "chats"
        emitAll(
            db.collection("chats")
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<Chat> { userId in it.pinnedByUids }
                                .thenByDescending { it.lastMessageAt ?: it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                        )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeChat(chatId: String, userId: String = auth.currentUser?.uid.orEmpty()): Flow<Chat?> = flow {
        if (chatId.isBlank() || userId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "chats"
        emitAll(
            db.collection("chats")
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snap ->
                    snap.documents.firstOrNull { it.id == chatId }
                        ?.toObject(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(chatId: String, userId: String): Flow<List<ChatMessage>> = flow {
        if (chatId.isBlank() || userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "chats/$chatId/messages"
        emitAll(
            db.collection("chats").document(chatId).collection("messages")
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snap ->
                    val now = System.currentTimeMillis()
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { msg ->
                            userId !in msg.deletedForUids &&
                                (msg.expiresAtMillis == null || msg.expiresAtMillis > now)
                        }
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getOrCreateDirectChat(peerUid: String): Result<String> {
        return try {
            val uid = requireUserId()
            require(peerUid.isNotBlank() && peerUid != uid) { "Invalid peer user" }
            val ordered = listOf(uid, peerUid).sorted()
            val deterministicId = "dm_${ordered[0].take(20)}_${ordered[1].take(20)}"

            val existingSnap = db.collection("chats")
                .whereArrayContains("participantUids", uid)
                .get()
                .await()
            val existingChat = existingSnap.documents.firstOrNull { doc ->
                doc.id == deterministicId ||
                    (doc.getString("type") == "direct" &&
                        (doc.get("participantUids") as? List<*>)?.contains(peerUid) == true)
            }
            if (existingChat != null) {
                return Result.success(existingChat.id)
            }

            val docRef = db.collection("chats").document(deterministicId)
            val payload = mapOf(
                "type" to "direct",
                "participantUids" to ordered,
                "adminUids" to ordered,
                "title" to "",
                "inviteEnabled" to false,
                "announcementsOnly" to false,
                "disappearingSeconds" to 0L,
                "unreadCounts" to mapOf(uid to 0L, peerUid to 0L),
                "pinnedByUids" to emptyList<String>(),
                "archivedByUids" to emptyList<String>(),
                "mutedByUids" to emptyList<String>(),
                "typingUids" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            try {
                docRef.set(payload).await()
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    val retrySnap = db.collection("chats")
                        .whereArrayContains("participantUids", uid)
                        .get()
                        .await()
                    val concurrentDoc = retrySnap.documents.firstOrNull { it.id == deterministicId }
                    if (concurrentDoc != null) {
                        return Result.success(concurrentDoc.id)
                    }
                }
                throw e
            }
            Result.success(deterministicId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats")
            Result.failure(e)
        }
    }

    suspend fun createGroupChat(
        title: String,
        description: String?,
        avatarUrl: String?,
        memberUids: List<String>,
        communityId: String? = null,
        announcementsOnly: Boolean = false
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val participants = (listOf(uid) + memberUids).distinct().take(50)
            val cleanTitle = title.trim().take(100).ifBlank { "New Group" }
            val inviteCode = UUID.randomUUID().toString().replace("-", "").take(10).uppercase()
            val unreadMap = participants.associateWith { 0L }
            val docRef = db.collection("chats").document()
            val payload = mutableMapOf<String, Any?>(
                "type" to "group",
                "participantUids" to participants,
                "adminUids" to listOf(uid),
                "title" to cleanTitle,
                "description" to description?.trim()?.take(500),
                "avatarUrl" to avatarUrl,
                "communityId" to communityId,
                "inviteCode" to inviteCode,
                "inviteEnabled" to true,
                "announcementsOnly" to announcementsOnly,
                "disappearingSeconds" to 0L,
                "lastMessageText" to "Group created",
                "lastMessageSenderId" to uid,
                "lastMessageType" to "system",
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "unreadCounts" to unreadMap,
                "pinnedByUids" to emptyList<String>(),
                "archivedByUids" to emptyList<String>(),
                "mutedByUids" to emptyList<String>(),
                "typingUids" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats")
            Result.failure(e)
        }
    }

    suspend fun joinGroupByInviteCode(code: String): Result<String> {
        return try {
            val uid = requireUserId()
            val normalized = code.trim().uppercase()
            require(normalized.isNotBlank()) { "Invite code cannot be empty" }
            val snap = db.collection("chats")
                .whereEqualTo("type", "group")
                .whereEqualTo("inviteEnabled", true)
                .get()
                .await()
            val match = snap.toObjects(Chat::class.java).firstOrNull {
                it.inviteCode.equals(normalized, ignoreCase = true)
            } ?: return Result.failure(IllegalArgumentException("No active group found for invite code $normalized"))

            if (uid !in match.participantUids) {
                if (match.participantUids.size >= 50) {
                    return Result.failure(IllegalStateException("This group is full (max 50 members)."))
                }
                db.collection("chats").document(match.id).update(
                    mapOf(
                        "participantUids" to (match.participantUids + uid).distinct(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(match.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats")
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        chat: Chat,
        senderName: String,
        type: String,
        text: String,
        mediaUrl: String? = null,
        mediaName: String? = null,
        mediaMime: String? = null,
        mediaSizeBytes: Long? = null,
        mediaDurationMs: Long? = null,
        locationLat: Double? = null,
        locationLng: Double? = null,
        locationLabel: String? = null,
        contactName: String? = null,
        contactUid: String? = null,
        replyTo: ChatMessage? = null,
        forwarded: Boolean = false
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val msgRef = db.collection("chats").document(chat.id).collection("messages").document()
            val expiresAtMillis = if (chat.disappearingSeconds > 0L) {
                System.currentTimeMillis() + (chat.disappearingSeconds * 1000L)
            } else null

            val payload = mutableMapOf<String, Any?>(
                "chatId" to chat.id,
                "participantUids" to chat.participantUids,
                "senderId" to uid,
                "senderName" to senderName.take(60).ifBlank { "User" },
                "type" to type,
                "text" to text.take(4000),
                "mediaUrl" to mediaUrl,
                "mediaName" to mediaName?.take(200),
                "mediaMime" to mediaMime?.take(128),
                "mediaSizeBytes" to mediaSizeBytes,
                "mediaDurationMs" to mediaDurationMs,
                "locationLat" to locationLat,
                "locationLng" to locationLng,
                "locationLabel" to locationLabel?.take(200),
                "contactName" to contactName?.take(100),
                "contactUid" to contactUid,
                "replyToId" to replyTo?.id,
                "replyToText" to replyTo?.text?.take(180),
                "replyToSender" to replyTo?.senderName?.take(60),
                "forwarded" to forwarded,
                "edited" to false,
                "deletedForEveryone" to false,
                "deletedForUids" to emptyList<String>(),
                "starredByUids" to emptyList<String>(),
                "readByUids" to listOf(uid),
                "deliveredToUids" to listOf(uid),
                "reactions" to emptyMap<String, String>(),
                "expiresAtMillis" to expiresAtMillis,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            msgRef.set(payload).await()

            val preview = when (type) {
                "text" -> text.take(120)
                "image" -> "📷 Photo"
                "video" -> "🎥 Video"
                "voice" -> "🎤 Voice message"
                "audio" -> "🎵 Audio"
                "document" -> "📄 ${mediaName ?: "Document"}"
                "location" -> "📍 ${locationLabel ?: "Location"}"
                "contact" -> "👤 ${contactName ?: "Contact"}"
                "sticker" -> text.ifBlank { "Sticker" }
                "gif" -> "GIF"
                else -> text.take(120)
            }
            val updatedUnread = chat.unreadCounts.toMutableMap()
            chat.participantUids.forEach { p ->
                updatedUnread[p] = if (p == uid) 0L else (updatedUnread[p] ?: 0L) + 1L
            }
            val updatedTyping = chat.typingUids.filter { it != uid }

            db.collection("chats").document(chat.id).update(
                mapOf(
                    "lastMessageText" to preview.take(500),
                    "lastMessageSenderId" to uid,
                    "lastMessageType" to type,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "unreadCounts" to updatedUnread,
                    "typingUids" to updatedTyping,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats/${chat.id}/messages")
            Result.failure(e)
        }
    }

    suspend fun editMessage(chatId: String, messageId: String, newText: String): Result<Unit> {
        return try {
            requireUserId()
            require(newText.isNotBlank()) { "Edited message cannot be empty" }
            db.collection("chats").document(chatId).collection("messages").document(messageId)
                .update(
                    mapOf(
                        "text" to newText.trim().take(4000),
                        "edited" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/$messageId")
            Result.failure(e)
        }
    }

    suspend fun deleteMessageForEveryone(chatId: String, messageId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("chats").document(chatId).collection("messages").document(messageId)
                .update(
                    mapOf(
                        "text" to "This message was deleted",
                        "deletedForEveryone" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/$messageId")
            Result.failure(e)
        }
    }

    suspend fun deleteMessageForMe(chat: Chat, message: ChatMessage): Result<Unit> {
        return try {
            val uid = requireUserId()
            val updated = (message.deletedForUids + uid).distinct()
            db.collection("chats").document(chat.id).collection("messages").document(message.id)
                .update(mapOf("deletedForUids" to updated, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/${chat.id}/messages/${message.id}")
            Result.failure(e)
        }
    }

    suspend fun toggleReaction(chatId: String, message: ChatMessage, emoji: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val next = message.reactions.toMutableMap()
            if (next[uid] == emoji) next.remove(uid) else next[uid] = emoji
            db.collection("chats").document(chatId).collection("messages").document(message.id)
                .update(mapOf("reactions" to next, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/${message.id}")
            Result.failure(e)
        }
    }

    suspend fun toggleStarMessage(chatId: String, message: ChatMessage): Result<Unit> {
        return try {
            val uid = requireUserId()
            val next = if (uid in message.starredByUids) {
                message.starredByUids - uid
            } else {
                (message.starredByUids + uid).distinct()
            }
            db.collection("chats").document(chatId).collection("messages").document(message.id)
                .update(mapOf("starredByUids" to next, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/${message.id}")
            Result.failure(e)
        }
    }

    suspend fun markChatRead(chat: Chat, messages: List<ChatMessage>, sendReadReceipts: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            val currentUnread = chat.unreadCounts[uid] ?: 0L
            if (currentUnread > 0L) {
                val nextCounts = chat.unreadCounts.toMutableMap()
                nextCounts[uid] = 0L
                db.collection("chats").document(chat.id)
                    .update(mapOf("unreadCounts" to nextCounts, "updatedAt" to FieldValue.serverTimestamp()))
                    .await()
            }
            val unreadMsgs = messages.filter { it.senderId != uid && uid !in it.readByUids }.takeLast(20)
            unreadMsgs.forEach { msg ->
                val delivered = (msg.deliveredToUids + uid).distinct()
                val read = if (sendReadReceipts) (msg.readByUids + uid).distinct() else msg.readByUids
                db.collection("chats").document(chat.id).collection("messages").document(msg.id)
                    .update(
                        mapOf(
                            "deliveredToUids" to delivered,
                            "readByUids" to read,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/${chat.id}")
            Result.failure(e)
        }
    }

    suspend fun setTypingStatus(chat: Chat, typing: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        return try {
            val already = uid in chat.typingUids
            if (already == typing) return Result.success(Unit)
            val next = if (typing) (chat.typingUids + uid).distinct() else chat.typingUids - uid
            db.collection("chats").document(chat.id)
                .update(mapOf("typingUids" to next, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleChatFlag(chat: Chat, flag: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val (field, list) = when (flag) {
                "pin" -> "pinnedByUids" to chat.pinnedByUids
                "archive" -> "archivedByUids" to chat.archivedByUids
                else -> "mutedByUids" to chat.mutedByUids
            }
            val next = if (uid in list) list - uid else (list + uid).distinct()
            db.collection("chats").document(chat.id)
                .update(mapOf(field to next, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/${chat.id}")
            Result.failure(e)
        }
    }

    suspend fun updateGroupSettings(
        chatId: String,
        title: String? = null,
        description: String? = null,
        participantUids: List<String>? = null,
        adminUids: List<String>? = null,
        announcementsOnly: Boolean? = null,
        inviteEnabled: Boolean? = null,
        disappearingSeconds: Long? = null
    ): Result<Unit> {
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any?>()
            if (title != null) updates["title"] = title.trim().take(100)
            if (description != null) updates["description"] = description.trim().take(500)
            if (participantUids != null) updates["participantUids"] = participantUids.distinct().take(50)
            if (adminUids != null) updates["adminUids"] = adminUids.distinct().take(50)
            if (announcementsOnly != null) updates["announcementsOnly"] = announcementsOnly
            if (inviteEnabled != null) updates["inviteEnabled"] = inviteEnabled
            if (disappearingSeconds != null) updates["disappearingSeconds"] = disappearingSeconds
            updates["updatedAt"] = FieldValue.serverTimestamp()
            db.collection("chats").document(chatId).update(updates.filterValues { it != null }).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
            Result.failure(e)
        }
    }

    suspend fun leaveGroup(chat: Chat): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("chats").document(chat.id).update(
                mapOf(
                    "participantUids" to chat.participantUids - uid,
                    "adminUids" to chat.adminUids - uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/${chat.id}")
            Result.failure(e)
        }
    }

    suspend fun deleteGroup(chatId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("chats").document(chatId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "chats/$chatId")
            Result.failure(e)
        }
    }

    suspend fun exportChatBackupJson(userId: String): Result<String> {
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val chatsSnap = db.collection("chats").whereArrayContains("participantUids", uid).get().await()
            val chatsArray = JSONArray()
            for (chatDoc in chatsSnap.documents) {
                val chatJson = JSONObject().apply {
                    put("chatId", chatDoc.id)
                    put("type", chatDoc.getString("type") ?: "direct")
                    put("title", chatDoc.getString("title") ?: "")
                }
                val msgsSnap = db.collection("chats").document(chatDoc.id).collection("messages")
                    .whereArrayContains("participantUids", uid).get().await()
                val msgsArr = JSONArray()
                msgsSnap.toObjects(ChatMessage::class.java).forEach { msg ->
                    msgsArr.put(
                        JSONObject().apply {
                            put("senderName", msg.senderName)
                            put("type", msg.type)
                            put("text", msg.text)
                            put("createdAtSeconds", msg.createdAt?.seconds ?: 0L)
                        }
                    )
                }
                chatJson.put("messages", msgsArr)
                chatsArray.put(chatJson)
            }
            val root = JSONObject().apply {
                put("app", "MS Messenger")
                put("exportedAtMillis", System.currentTimeMillis())
                put("userId", uid)
                put("chats", chatsArray)
            }
            Result.success(root.toString(2))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "chats")
            Result.failure(e)
        }
    }
}
