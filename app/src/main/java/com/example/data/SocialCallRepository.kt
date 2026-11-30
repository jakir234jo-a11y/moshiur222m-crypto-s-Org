package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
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

class SocialCallRepository(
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

    // --- COMMUNITIES ---

    fun observeCommunities(userId: String): Flow<List<Community>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "communities"
        emitAll(
            db.collection("communities")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Community::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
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

    suspend fun createCommunity(
        name: String,
        description: String,
        memberUids: List<String>,
        chatRepository: ChatRepository
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val members = (listOf(uid) + memberUids).distinct().take(100)
            val communityRef = db.collection("communities").document()
            val announcementChatId = chatRepository.createGroupChat(
                title = "${name.trim().take(60)} Announcements",
                description = "Community announcements channel",
                avatarUrl = null,
                memberUids = members,
                communityId = communityRef.id,
                announcementsOnly = true
            ).getOrThrow()

            val payload = mapOf(
                "name" to name.trim().take(80),
                "description" to description.trim().take(500),
                "creatorId" to uid,
                "adminUids" to listOf(uid),
                "memberUids" to members,
                "announcementChatId" to announcementChatId,
                "linkedGroupIds" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            communityRef.set(payload).await()
            Result.success(communityRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "communities")
            Result.failure(e)
        }
    }

    suspend fun linkGroupToCommunity(community: Community, groupId: String): Result<Unit> {
        return try {
            requireUserId()
            val nextGroups = (community.linkedGroupIds + groupId).distinct().take(30)
            db.collection("communities").document(community.id)
                .update(mapOf("linkedGroupIds" to nextGroups, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "communities/${community.id}")
            Result.failure(e)
        }
    }

    suspend fun leaveCommunity(community: Community): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("communities").document(community.id)
                .update(
                    mapOf(
                        "memberUids" to community.memberUids - uid,
                        "adminUids" to community.adminUids - uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "communities/${community.id}")
            Result.failure(e)
        }
    }

    // --- 24-HOUR STATUS UPDATES ---

    fun observeStatuses(userId: String): Flow<List<StatusUpdate>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "statuses"
        emitAll(
            db.collection("statuses")
                .whereArrayContains("allowedViewerUids", userId)
                .snapshots()
                .map { snap ->
                    val now = System.currentTimeMillis()
                    snap.toObjects(StatusUpdate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.expiresAtMillis > now }
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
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

    fun observeStatusViews(statusId: String, ownerId: String): Flow<List<StatusView>> = flow {
        if (statusId.isBlank() || ownerId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "statuses/$statusId/views"
        emitAll(
            db.collection("statuses").document(statusId).collection("views")
                .whereEqualTo("statusOwnerId", ownerId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(StatusView::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.viewedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == ownerId) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun postStatus(
        ownerName: String,
        ownerAvatarUrl: String?,
        type: String,
        text: String,
        caption: String?,
        mediaUrl: String?,
        backgroundColorHex: String,
        privacyMode: String,
        allowedViewerUids: List<String>
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val viewers = (listOf(uid) + allowedViewerUids).distinct().take(100)
            val expiresAtMillis = System.currentTimeMillis() + 86_400_000L
            val payload = mutableMapOf<String, Any?>(
                "ownerId" to uid,
                "ownerName" to ownerName.take(60).ifBlank { "User" },
                "ownerAvatarUrl" to ownerAvatarUrl,
                "type" to type,
                "text" to text.take(700),
                "caption" to caption?.take(300),
                "mediaUrl" to mediaUrl,
                "backgroundColorHex" to backgroundColorHex.take(16),
                "privacyMode" to privacyMode,
                "allowedViewerUids" to viewers,
                "viewerCount" to 0L,
                "expiresAtMillis" to expiresAtMillis,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("statuses").document().set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "statuses")
            Result.failure(e)
        }
    }

    suspend fun recordStatusView(status: StatusUpdate, viewerName: String, viewerAvatarUrl: String?): Result<Unit> {
        return try {
            val uid = requireUserId()
            if (uid == status.ownerId) return Result.success(Unit)
            val viewRef = db.collection("statuses").document(status.id).collection("views").document(uid)
            if (!viewRef.get().await().exists()) {
                val viewPayload = mutableMapOf<String, Any?>(
                    "viewerId" to uid,
                    "viewerName" to viewerName.take(60).ifBlank { "User" },
                    "viewerAvatarUrl" to viewerAvatarUrl,
                    "statusOwnerId" to status.ownerId,
                    "viewedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                viewRef.set(viewPayload).await()
                db.collection("statuses").document(status.id).update(
                    mapOf(
                        "viewerCount" to FieldValue.increment(1),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "statuses/${status.id}/views")
            Result.failure(e)
        }
    }

    suspend fun deleteStatus(statusId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("statuses").document(statusId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "statuses/$statusId")
            Result.failure(e)
        }
    }

    // --- CALLS & WEBRTC SIGNALING ---

    fun observeCalls(userId: String): Flow<List<CallSession>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "calls"
        emitAll(
            db.collection("calls")
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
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

    fun observeCallSession(callId: String): Flow<CallSession?> = flow {
        if (callId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "calls/$callId"
        emitAll(
            db.collection("calls").document(callId)
                .snapshots()
                .map { it.toObject(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser != null) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeCallSignals(callId: String, userId: String): Flow<List<CallSignal>> = flow {
        if (callId.isBlank() || userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "calls/$callId/signals"
        emitAll(
            db.collection("calls").document(callId).collection("signals")
                .whereArrayContains("participantUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallSignal::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    suspend fun createCallSession(
        chatId: String?,
        callerName: String,
        callerAvatarUrl: String?,
        participantUids: List<String>,
        callType: String,
        groupCall: Boolean
    ): Result<CallSession> {
        return try {
            val uid = requireUserId()
            val participants = (listOf(uid) + participantUids).distinct().take(20)
            val docRef = db.collection("calls").document()
            val payload = mutableMapOf<String, Any?>(
                "chatId" to chatId,
                "callerId" to uid,
                "callerName" to callerName.take(60).ifBlank { "Caller" },
                "callerAvatarUrl" to callerAvatarUrl,
                "participantUids" to participants,
                "activeParticipantUids" to listOf(uid),
                "callType" to callType,
                "groupCall" to groupCall,
                "status" to "ringing",
                "durationSeconds" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            val created = CallSession(
                id = docRef.id,
                chatId = chatId,
                callerId = uid,
                callerName = callerName,
                callerAvatarUrl = callerAvatarUrl,
                participantUids = participants,
                activeParticipantUids = listOf(uid),
                callType = callType,
                groupCall = groupCall,
                status = "ringing"
            )
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "calls")
            Result.failure(e)
        }
    }

    suspend fun updateCallSession(
        callId: String,
        status: String? = null,
        offerSdp: String? = null,
        answerSdp: String? = null,
        activeParticipantUids: List<String>? = null,
        durationSeconds: Long? = null
    ): Result<Unit> {
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any?>()
            if (status != null) updates["status"] = status
            if (offerSdp != null) updates["offerSdp"] = offerSdp
            if (answerSdp != null) updates["answerSdp"] = answerSdp
            if (activeParticipantUids != null) updates["activeParticipantUids"] = activeParticipantUids.distinct()
            if (durationSeconds != null) updates["durationSeconds"] = durationSeconds
            updates["updatedAt"] = FieldValue.serverTimestamp()
            db.collection("calls").document(callId).update(updates.filterValues { it != null }).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
            Result.failure(e)
        }
    }

    suspend fun sendCallSignal(
        callId: String,
        participantUids: List<String>,
        type: String,
        sdpOrCandidate: String,
        targetUid: String? = null,
        sdpMid: String? = null,
        sdpMLineIndex: Long? = null
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val payload = mutableMapOf<String, Any?>(
                "callId" to callId,
                "senderId" to uid,
                "targetUid" to targetUid,
                "participantUids" to participantUids,
                "type" to type,
                "sdpOrCandidate" to sdpOrCandidate,
                "sdpMid" to sdpMid,
                "sdpMLineIndex" to sdpMLineIndex,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("calls").document(callId).collection("signals").document()
                .set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "calls/$callId/signals")
            Result.failure(e)
        }
    }
}
