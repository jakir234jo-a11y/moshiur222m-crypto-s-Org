package com.example.notifications

import android.content.Context
import android.util.Log
import com.example.data.CallSession
import com.example.data.Chat
import com.example.data.PublicUser
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Coordinates incoming message notifications and call ringtones across the UI and
 * BackgroundMessagingService without duplicate alerts.
 */
object IncomingAlertCoordinator {
    private const val TAG = "IncomingAlertCoordinator"
    private val lock = Any()

    private val appForeground = AtomicBoolean(false)
    private val serviceRunning = AtomicBoolean(false)
    private val activeCallInProgress = AtomicBoolean(false)
    private val activeChatId = AtomicReference<String?>(null)
    private val callRingtoneEnabled = AtomicBoolean(true)

    private var seededUid: String? = null
    private val knownUnreadMap = mutableMapOf<String, Long>()
    private val knownLastMsgTimestampMap = mutableMapOf<String, Long>()
    private val activeRingingCallIds = mutableSetOf<String>()
    private val notifiedCallIds = mutableSetOf<String>()

    fun setAppForeground(inForeground: Boolean) {
        appForeground.set(inForeground)
        if (!inForeground) {
            // When backgrounded or screen off, no chat is actively visible to the user
            activeChatId.set(null)
        }
    }

    fun setActiveChat(chatId: String?) {
        activeChatId.set(if (appForeground.get()) chatId else null)
    }

    fun setServiceRunning(running: Boolean) {
        serviceRunning.set(running)
    }

    fun isServiceRunning(): Boolean = serviceRunning.get()

    fun setActiveCallInProgress(inCall: Boolean) {
        activeCallInProgress.set(inCall)
        if (inCall) {
            CallRingtonePlayer.stopIncomingRingtone()
        }
    }

    fun hasActiveCallInProgress(): Boolean = activeCallInProgress.get()

    fun setCallRingtoneEnabled(enabled: Boolean) {
        callRingtoneEnabled.set(enabled)
        if (!enabled) {
            CallRingtonePlayer.stopIncomingRingtone()
        }
    }

    fun isCallRingtoneEnabled(): Boolean = callRingtoneEnabled.get()

    fun resetSession() {
        synchronized(lock) {
            seededUid = null
            knownUnreadMap.clear()
            knownLastMsgTimestampMap.clear()
            activeRingingCallIds.clear()
            notifiedCallIds.clear()
        }
        CallRingtonePlayer.stopIncomingRingtone()
    }

    fun processChatsSnapshot(
        context: Context,
        currentUserId: String,
        chats: List<Chat>,
        usersById: Map<String, PublicUser>
    ) {
        if (currentUserId.isBlank()) return
        val toNotify = mutableListOf<Triple<Int, String, String>>()

        synchronized(lock) {
            if (seededUid != currentUserId) {
                seededUid = currentUserId
                knownUnreadMap.clear()
                knownLastMsgTimestampMap.clear()
                chats.forEach { chat ->
                    knownUnreadMap[chat.id] = chat.unreadCounts[currentUserId] ?: 0L
                    knownLastMsgTimestampMap[chat.id] = chat.lastMessageAt?.seconds ?: 0L
                }
                return
            }

            val visibleChatId = if (appForeground.get()) activeChatId.get() else null

            chats.forEach { chat ->
                val prevUnread = knownUnreadMap[chat.id] ?: 0L
                val curUnread = chat.unreadCounts[currentUserId] ?: 0L
                val prevMsgTs = knownLastMsgTimestampMap[chat.id] ?: 0L
                val curMsgTs = chat.lastMessageAt?.seconds ?: 0L

                knownUnreadMap[chat.id] = curUnread
                knownLastMsgTimestampMap[chat.id] = curMsgTs

                val hasNewUnread = curUnread > prevUnread ||
                    (curMsgTs > prevMsgTs && curUnread > 0L)
                val fromOtherUser = chat.lastMessageSenderId != currentUserId
                val isMuted = currentUserId in chat.mutedByUids
                val isCurrentlyViewing = visibleChatId != null && chat.id == visibleChatId

                if (hasNewUnread && fromOtherUser && !isMuted && !isCurrentlyViewing) {
                    val peer = chat.participantUids
                        .firstOrNull { it != currentUserId }
                        ?.let { usersById[it] }
                    val title = if (chat.type == "group") {
                        chat.title.ifBlank { "Group Message" }
                    } else {
                        peer?.displayName ?: "New Message"
                    }
                    val body = chat.lastMessageText?.takeIf { it.isNotBlank() } ?: "Sent a message"
                    toNotify.add(Triple(chat.id.hashCode(), title, body))
                }
            }
        }

        toNotify.forEach { (notifId, title, body) ->
            NotificationHelper.showNotification(
                context = context,
                channelId = NotificationHelper.CHANNEL_MESSAGES,
                notificationId = notifId,
                title = title,
                body = body,
                ongoing = false,
                category = "msg"
            )
        }
    }

    fun processCallsSnapshot(
        context: Context,
        currentUserId: String,
        calls: List<CallSession>,
        hasActiveCall: Boolean
    ) {
        if (currentUserId.isBlank()) return
        val ringingCall = if (hasActiveCall) {
            null
        } else {
            calls.firstOrNull { it.status == "ringing" && it.callerId != currentUserId }
        }

        val staleNotifIds = mutableListOf<Int>()
        var notifyCall: CallSession? = null

        synchronized(lock) {
            val activeIdsNow = calls.filter { it.status == "ringing" && it.callerId != currentUserId }
                .map { it.id }
                .toSet()

            val stoppedIds = activeRingingCallIds.filter { it !in activeIdsNow || hasActiveCall }
            stoppedIds.forEach { id ->
                staleNotifIds.add(id.hashCode())
                activeRingingCallIds.remove(id)
            }

            if (ringingCall != null) {
                activeRingingCallIds.add(ringingCall.id)
                if (notifiedCallIds.add(ringingCall.id)) {
                    notifyCall = ringingCall
                }
            }
        }

        staleNotifIds.forEach { id ->
            NotificationHelper.cancelNotification(context, id)
        }

        if (ringingCall != null) {
            Log.d(TAG, "Incoming ringing call detected: ${ringingCall.id}")
            CallRingtonePlayer.startIncomingRingtone(
                context = context,
                callId = ringingCall.id,
                soundEnabled = callRingtoneEnabled.get()
            )
            notifyCall?.let { call ->
                NotificationHelper.showNotification(
                    context = context,
                    channelId = NotificationHelper.CHANNEL_CALLS,
                    notificationId = call.id.hashCode(),
                    title = "Incoming ${if (call.callType == "video") "Video" else "Voice"} Call",
                    body = "${call.callerName.ifBlank { "Someone" }} is calling you on MS Messenger",
                    ongoing = true,
                    category = "call"
                )
            }
        } else {
            CallRingtonePlayer.stopIncomingRingtone()
        }
    }

    fun markFcmIncomingCallNotified(context: Context, callId: String?, title: String, body: String) {
        val effectiveId = callId?.takeIf { it.isNotBlank() } ?: "fcm_call_${System.currentTimeMillis()}"
        val shouldNotify = synchronized(lock) {
            activeRingingCallIds.add(effectiveId)
            notifiedCallIds.add(effectiveId)
        }
        CallRingtonePlayer.startIncomingRingtone(
            context = context,
            callId = effectiveId,
            soundEnabled = callRingtoneEnabled.get()
        )
        if (shouldNotify) {
            NotificationHelper.showNotification(
                context = context,
                channelId = NotificationHelper.CHANNEL_CALLS,
                notificationId = effectiveId.hashCode(),
                title = title,
                body = body,
                ongoing = true,
                category = "call"
            )
        }
    }

    fun clearCallAlerts(context: Context, callId: String) {
        synchronized(lock) {
            activeRingingCallIds.remove(callId)
        }
        NotificationHelper.cancelNotification(context, callId.hashCode())
        CallRingtonePlayer.stopIncomingRingtone(callId)
    }
}
