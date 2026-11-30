package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class PublicUser(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val about: String = "Hey there! I am using MS Messenger.",
    val avatarUrl: String? = null,
    val online: Boolean = false,
    val discoverable: Boolean = true,
    val privacyLastSeen: String = "everyone",
    val privacyPhoto: String = "everyone",
    val privacyAbout: String = "everyone",
    val emailHash: String? = null,
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserPrivate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val readReceiptsEnabled: Boolean = true,
    val appLockEnabled: Boolean = false,
    val twoStepPinHash: String? = null,
    val themeMode: String = "system",
    val wallpaperId: String = "emerald_default",
    val notificationSound: String = "chime",
    val autoDownloadMedia: String = "wifi",
    val turnServerUrl: String? = null,
    val turnUsername: String? = null,
    val turnCredential: String? = null,
    val fcmToken: String? = null,
    val languageCode: String = "en",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ContactEntry(
    @DocumentId val id: String = "",
    val contactUid: String = "",
    val displayName: String = "",
    val username: String = "",
    val avatarUrl: String? = null,
    val favorite: Boolean = false,
    val mutedStatus: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BlockedUser(
    @DocumentId val id: String = "",
    val blockedUid: String = "",
    val displayName: String = "",
    val reason: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Chat(
    @DocumentId val id: String = "",
    val type: String = "direct",
    val participantUids: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    val title: String = "",
    val description: String? = null,
    val avatarUrl: String? = null,
    val communityId: String? = null,
    val inviteCode: String? = null,
    val inviteEnabled: Boolean = false,
    val announcementsOnly: Boolean = false,
    val disappearingSeconds: Long = 0L,
    val lastMessageText: String? = null,
    val lastMessageSenderId: String? = null,
    val lastMessageType: String? = null,
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val unreadCounts: Map<String, Long> = emptyMap(),
    val pinnedByUids: List<String> = emptyList(),
    val archivedByUids: List<String> = emptyList(),
    val mutedByUids: List<String> = emptyList(),
    val typingUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val participantUids: List<String> = emptyList(),
    val senderId: String = "",
    val senderName: String = "",
    val type: String = "text",
    val text: String = "",
    val mediaUrl: String? = null,
    val mediaName: String? = null,
    val mediaMime: String? = null,
    val mediaSizeBytes: Long? = null,
    val mediaDurationMs: Long? = null,
    val locationLat: Double? = null,
    val locationLng: Double? = null,
    val locationLabel: String? = null,
    val contactName: String? = null,
    val contactUid: String? = null,
    val replyToId: String? = null,
    val replyToText: String? = null,
    val replyToSender: String? = null,
    val forwarded: Boolean = false,
    val edited: Boolean = false,
    val deletedForEveryone: Boolean = false,
    val deletedForUids: List<String> = emptyList(),
    val starredByUids: List<String> = emptyList(),
    val readByUids: List<String> = emptyList(),
    val deliveredToUids: List<String> = emptyList(),
    val reactions: Map<String, String> = emptyMap(),
    val expiresAtMillis: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Community(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val avatarUrl: String? = null,
    val creatorId: String = "",
    val adminUids: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    val announcementChatId: String? = null,
    val linkedGroupIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StatusUpdate(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val ownerAvatarUrl: String? = null,
    val type: String = "text",
    val text: String = "",
    val caption: String? = null,
    val mediaUrl: String? = null,
    val backgroundColorHex: String = "#006C4C",
    val privacyMode: String = "contacts",
    val allowedViewerUids: List<String> = emptyList(),
    val viewerCount: Long = 0L,
    val expiresAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StatusView(
    @DocumentId val id: String = "",
    val viewerId: String = "",
    val viewerName: String = "",
    val viewerAvatarUrl: String? = null,
    val statusOwnerId: String = "",
    @ServerTimestamp val viewedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val id: String = "",
    val chatId: String? = null,
    val callerId: String = "",
    val callerName: String = "",
    val callerAvatarUrl: String? = null,
    val participantUids: List<String> = emptyList(),
    val activeParticipantUids: List<String> = emptyList(),
    val callType: String = "voice",
    val groupCall: Boolean = false,
    val status: String = "ringing",
    val offerSdp: String? = null,
    val answerSdp: String? = null,
    val durationSeconds: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallSignal(
    @DocumentId val id: String = "",
    val callId: String = "",
    val senderId: String = "",
    val targetUid: String? = null,
    val participantUids: List<String> = emptyList(),
    val type: String = "ice",
    val sdpOrCandidate: String = "",
    val sdpMid: String? = null,
    val sdpMLineIndex: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class ChatWallpaperOption(val id: String, val label: String) {
    EMERALD_DEFAULT("emerald_default", "Emerald Mist"),
    OBSIDIAN_GRID("obsidian_grid", "Obsidian Minimal"),
    SAGE_BOTANICAL("sage_botanical", "Sage Canvas"),
    MIDNIGHT_AURORA("midnight_aurora", "Midnight Aurora"),
    SAND_WARM("sand_warm", "Warm Parchment");

    companion object {
        fun fromId(id: String): ChatWallpaperOption =
            entries.firstOrNull { it.id == id } ?: EMERALD_DEFAULT
    }
}
