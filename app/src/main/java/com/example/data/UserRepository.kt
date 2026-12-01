package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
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

class UserRepository(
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

    fun observePublicUser(userId: String): Flow<PublicUser?> = flow {
        if (userId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "publicUsers/$userId"
        emitAll(
            db.collection("publicUsers").document(userId)
                .snapshots()
                .map { it.toObject(PublicUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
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

    fun observeUserPrivate(userId: String): Flow<UserPrivate?> = flow {
        if (userId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { it.toObject(UserPrivate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeDiscoverableUsers(): Flow<List<PublicUser>> = flow {
        val uid = requireUserId()
        val path = "publicUsers"
        emitAll(
            db.collection("publicUsers")
                .whereEqualTo("discoverable", true)
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PublicUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.userId != uid }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeContacts(userId: String): Flow<List<ContactEntry>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/contacts"
        emitAll(
            db.collection("users").document(userId).collection("contacts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ContactEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayName.lowercase() }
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

    fun observeBlockedUsers(userId: String): Flow<List<BlockedUser>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/blocked"
        emitAll(
            db.collection("users").document(userId).collection("blocked")
                .snapshots()
                .map { snap ->
                    snap.toObjects(BlockedUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    suspend fun isUsernameAvailable(username: String, selfUid: String): Result<Boolean> {
        return try {
            val clean = username.trim().lowercase()
            require(clean.length in 3..30 && clean.matches(Regex("^[a-z0-9_]+$"))) {
                "Username must be 3-30 lowercase letters, numbers, or underscores"
            }
            val snap = db.collection("publicUsers")
                .whereEqualTo("discoverable", true)
                .whereEqualTo("username", clean)
                .limit(2)
                .get()
                .await()
            val takenByOther = snap.documents.any { it.id != selfUid }
            Result.success(!takenByOther)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "publicUsers")
            Result.failure(e)
        }
    }

    suspend fun createOrUpdateProfile(
        username: String,
        displayName: String,
        about: String,
        avatarUrl: String?,
        email: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanUsername = username.trim().lowercase()
                .replace(Regex("[^a-z0-9_]"), "")
                .take(30)
            require(cleanUsername.length >= 3) { "Username must be at least 3 characters" }
            val cleanName = displayName.trim().take(60).ifBlank { cleanUsername }
            val cleanAbout = about.trim().take(160)

            val publicRef = db.collection("publicUsers").document(uid)
            val existingPublic = publicRef.get().await()
            if (existingPublic.exists()) {
                val updates = mutableMapOf<String, Any?>(
                    "username" to cleanUsername,
                    "displayName" to cleanName,
                    "about" to cleanAbout,
                    "avatarUrl" to avatarUrl,
                    "emailHash" to if (email.isNotBlank()) sha256Hex(email) else null,
                    "online" to true,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                publicRef.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "username" to cleanUsername,
                    "displayName" to cleanName,
                    "about" to cleanAbout,
                    "avatarUrl" to avatarUrl,
                    "online" to true,
                    "discoverable" to true,
                    "privacyLastSeen" to "everyone",
                    "privacyPhoto" to "everyone",
                    "privacyAbout" to "everyone",
                    "emailHash" to if (email.isNotBlank()) sha256Hex(email) else null,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                publicRef.set(payload).await()
            }

            val privateRef = db.collection("users").document(uid)
            val existingPrivate = privateRef.get().await()
            if (!existingPrivate.exists()) {
                val privatePayload = mapOf(
                    "userId" to uid,
                    "email" to email.take(254),
                    "readReceiptsEnabled" to true,
                    "appLockEnabled" to false,
                    "themeMode" to "system",
                    "wallpaperId" to "emerald_default",
                    "notificationSound" to "chime",
                    "autoDownloadMedia" to "wifi",
                    "languageCode" to "en",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                privateRef.set(privatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "publicUsers")
            Result.failure(e)
        }
    }

    suspend fun searchUsersByUsernameOrEmail(rawQuery: String): Result<List<PublicUser>> {
        val uid = auth.currentUser?.uid ?: return Result.success(emptyList())
        val trimmed = rawQuery.trim()
        if (trimmed.isBlank()) return Result.success(emptyList())
        return try {
            val isEmail = trimmed.contains("@") && !trimmed.startsWith("@") &&
                trimmed.substringAfter("@").contains(".")
            val results = linkedMapOf<String, PublicUser>()
            if (isEmail) {
                val hash = sha256Hex(trimmed)
                val snap = db.collection("publicUsers")
                    .whereEqualTo("discoverable", true)
                    .whereEqualTo("emailHash", hash)
                    .limit(10)
                    .get()
                    .await()
                snap.toObjects(PublicUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.userId != uid }
                    .forEach { results[it.userId] = it }
            } else {
                val clean = trimmed.removePrefix("@").trim().lowercase()
                    .replace(Regex("[^a-z0-9_]"), "")
                if (clean.length >= 2) {
                    val endBound = clean + "\uf8ff"
                    val snap = db.collection("publicUsers")
                        .whereEqualTo("discoverable", true)
                        .whereGreaterThanOrEqualTo("username", clean)
                        .whereLessThanOrEqualTo("username", endBound)
                        .limit(20)
                        .get()
                        .await()
                    snap.toObjects(PublicUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.userId != uid }
                        .forEach { results[it.userId] = it }
                }
            }
            Result.success(results.values.toList())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Fallback to exact username query if range index is unavailable
            return try {
                val clean = trimmed.removePrefix("@").trim().lowercase()
                    .replace(Regex("[^a-z0-9_]"), "")
                if (clean.length >= 3) {
                    val snap = db.collection("publicUsers")
                        .whereEqualTo("discoverable", true)
                        .whereEqualTo("username", clean)
                        .limit(5)
                        .get()
                        .await()
                    val list = snap.toObjects(PublicUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.userId != uid }
                    Result.success(list)
                } else {
                    Result.success(emptyList())
                }
            } catch (fallbackErr: Exception) {
                handleFirestoreError(fallbackErr, OperationType.LIST, "publicUsers")
                Result.failure(fallbackErr)
            }
        }
    }

    suspend fun setOnlineStatus(online: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        return try {
            db.collection("publicUsers").document(uid)
                .update(
                    mapOf(
                        "online" to online,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val fsError = generateSequence<Throwable>(e) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError?.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                return Result.success(Unit)
            }
            handleFirestoreError(e, OperationType.UPDATE, "publicUsers/$uid")
            Result.failure(e)
        }
    }

    suspend fun updatePrivacyControls(
        privacyLastSeen: String? = null,
        privacyPhoto: String? = null,
        privacyAbout: String? = null,
        discoverable: Boolean? = null,
        readReceiptsEnabled: Boolean? = null,
        appLockEnabled: Boolean? = null,
        twoStepPinHash: String? = null
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val pubUpdates = mutableMapOf<String, Any?>()
            if (privacyLastSeen != null) pubUpdates["privacyLastSeen"] = privacyLastSeen
            if (privacyPhoto != null) pubUpdates["privacyPhoto"] = privacyPhoto
            if (privacyAbout != null) pubUpdates["privacyAbout"] = privacyAbout
            if (discoverable != null) pubUpdates["discoverable"] = discoverable
            if (pubUpdates.isNotEmpty()) {
                pubUpdates["updatedAt"] = FieldValue.serverTimestamp()
                db.collection("publicUsers").document(uid).update(pubUpdates.filterValues { it != null }).await()
            }

            val privUpdates = mutableMapOf<String, Any?>()
            if (readReceiptsEnabled != null) privUpdates["readReceiptsEnabled"] = readReceiptsEnabled
            if (appLockEnabled != null) privUpdates["appLockEnabled"] = appLockEnabled
            if (twoStepPinHash != null) privUpdates["twoStepPinHash"] = twoStepPinHash
            if (privUpdates.isNotEmpty()) {
                privUpdates["updatedAt"] = FieldValue.serverTimestamp()
                db.collection("users").document(uid).update(privUpdates.filterValues { it != null }).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users")
            Result.failure(e)
        }
    }

    suspend fun updatePrivatePreferences(
        themeMode: String? = null,
        wallpaperId: String? = null,
        notificationSound: String? = null,
        autoDownloadMedia: String? = null,
        languageCode: String? = null,
        turnServerUrl: String? = null,
        turnUsername: String? = null,
        turnCredential: String? = null,
        fcmToken: String? = null
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val updates = mutableMapOf<String, Any?>()
            if (themeMode != null) updates["themeMode"] = themeMode
            if (wallpaperId != null) updates["wallpaperId"] = wallpaperId
            if (notificationSound != null) updates["notificationSound"] = notificationSound
            if (autoDownloadMedia != null) updates["autoDownloadMedia"] = autoDownloadMedia
            if (languageCode != null) updates["languageCode"] = languageCode
            if (turnServerUrl != null) updates["turnServerUrl"] = turnServerUrl.take(256)
            if (turnUsername != null) updates["turnUsername"] = turnUsername.take(128)
            if (turnCredential != null) updates["turnCredential"] = turnCredential.take(256)
            if (fcmToken != null) updates["fcmToken"] = fcmToken.take(512)
            if (updates.isNotEmpty()) {
                updates["updatedAt"] = FieldValue.serverTimestamp()
                val docRef = db.collection("users").document(uid)
                if (docRef.get().await().exists()) {
                    docRef.update(updates.filterValues { it != null }).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users")
            Result.failure(e)
        }
    }

    suspend fun addOrUpdateContact(target: PublicUser, favorite: Boolean = false): Result<Unit> {
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("contacts").document(target.userId)
            val existing = docRef.get().await()
            if (existing.exists()) {
                val updates = mutableMapOf<String, Any?>(
                    "displayName" to target.displayName.take(60),
                    "username" to target.username.take(30),
                    "avatarUrl" to target.avatarUrl,
                    "favorite" to favorite,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any?>(
                    "contactUid" to target.userId,
                    "displayName" to target.displayName.take(60),
                    "username" to target.username.take(30),
                    "avatarUrl" to target.avatarUrl,
                    "favorite" to favorite,
                    "mutedStatus" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "contacts")
            Result.failure(e)
        }
    }

    suspend fun toggleMuteContactStatus(contactUid: String, muted: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("contacts").document(contactUid)
                .update(mapOf("mutedStatus" to muted, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "contacts/$contactUid")
            Result.failure(e)
        }
    }

    suspend fun blockUser(targetUid: String, displayName: String, reason: String? = null): Result<Unit> {
        return try {
            val uid = requireUserId()
            val payload = mutableMapOf<String, Any?>(
                "blockedUid" to targetUid,
                "displayName" to displayName.take(60).ifBlank { "User" },
                "reason" to reason?.take(200),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("users").document(uid).collection("blocked").document(targetUid)
                .set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "blocked/$targetUid")
            Result.failure(e)
        }
    }

    suspend fun unblockUser(targetUid: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("blocked").document(targetUid)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "blocked/$targetUid")
            Result.failure(e)
        }
    }

    suspend fun reportUser(targetUserId: String, reason: String, details: String?): Result<Unit> {
        return try {
            val uid = requireUserId()
            val payload = mutableMapOf<String, Any?>(
                "reporterId" to uid,
                "targetUserId" to targetUserId,
                "reason" to reason.take(100),
                "details" to details?.take(500),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("reports").document().set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "reports")
            Result.failure(e)
        }
    }

    suspend fun deleteAccountData(): Result<Unit> {
        return try {
            val uid = requireUserId()
            val user = auth.currentUser
                ?: return Result.failure(IllegalStateException("Not authenticated"))
            val lastSignIn = user.metadata?.lastSignInTimestamp ?: 0L
            if (lastSignIn > 0L && (System.currentTimeMillis() - lastSignIn) > 4 * 60_000L) {
                return Result.failure(
                    IllegalStateException("For security, please log out and sign in with Google again before deleting your account.")
                )
            }

            val publicRef = db.collection("publicUsers").document(uid)
            val privateRef = db.collection("users").document(uid)
            val publicBackup = publicRef.get().await().data
            val privateBackup = privateRef.get().await().data

            publicRef.delete().await()
            privateRef.delete().await()
            try {
                user.delete().await()
            } catch (authErr: Exception) {
                // Restore profile documents if Auth delete failed (e.g., recent-login required)
                try {
                    if (publicBackup != null) publicRef.set(publicBackup).await()
                    if (privateBackup != null) privateRef.set(privateBackup).await()
                } catch (_: Exception) {
                }
                throw authErr
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users")
            Result.failure(e)
        }
    }
}
