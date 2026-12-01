package com.example.notifications

import android.util.Log
import com.example.data.UserRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MsMessagingService : FirebaseMessagingService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d("MsMessagingService", "FCM token refreshed")
        if (Firebase.auth.currentUser != null) {
            val repo = UserRepository(applicationContext)
            serviceScope.launch {
                repo.updatePrivatePreferences(fcmToken = token)
            }
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        val kind = remoteMessage.data["kind"] ?: "chat_message"
        val channel = when (kind) {
            "incoming_call" -> NotificationHelper.CHANNEL_CALLS
            "status_update", "missed_call" -> NotificationHelper.CHANNEL_UPDATES
            else -> NotificationHelper.CHANNEL_MESSAGES
        }
        val title = remoteMessage.notification?.title ?: remoteMessage.data["title"] ?: "MS Messenger"
        val body = remoteMessage.notification?.body ?: remoteMessage.data["body"] ?: "New activity"
        if (kind == "incoming_call") {
            val callId = remoteMessage.data["callId"]
            IncomingAlertCoordinator.markFcmIncomingCallNotified(
                context = applicationContext,
                callId = callId,
                title = title,
                body = body
            )
            return
        }
        NotificationHelper.showNotification(
            context = applicationContext,
            channelId = channel,
            notificationId = System.currentTimeMillis().toInt(),
            title = title,
            body = body,
            ongoing = false,
            category = if (channel == NotificationHelper.CHANNEL_MESSAGES) "msg" else null
        )
    }
}
