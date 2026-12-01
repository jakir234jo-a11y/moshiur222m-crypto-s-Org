package com.example.notifications

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.ChatRepository
import com.example.data.PreferencesManager
import com.example.data.PublicUser
import com.example.data.SocialCallRepository
import com.example.data.UserRepository
import com.example.data.authStateFlow
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Persistent foreground service keeping Firestore message & call listeners active
 * even when MS Messenger is closed or in the background.
 */
class BackgroundMessagingService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null
    private var uidListenersJob: Job? = null
    private var observingUid: String? = null
    @Volatile
    private var shouldStayAlive = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!promoteToForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        IncomingAlertCoordinator.setServiceRunning(true)
        ensureMonitoringStarted()
        return START_STICKY
    }

    private fun promoteToForeground(): Boolean {
        return try {
            val notification = NotificationHelper.buildBackgroundServiceNotification(applicationContext)
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Unable to promote BackgroundMessagingService to foreground: ${e.message}")
            false
        }
    }

    private fun ensureMonitoringStarted() {
        if (monitorJob?.isActive == true) return
        val prefs = PreferencesManager(applicationContext)
        val firestore = FirebaseFirestore.getInstance(applicationContext.getString(R.string.firestore_database_id))
        val userRepo = UserRepository(firestore)
        val chatRepo = ChatRepository(firestore)
        val callRepo = SocialCallRepository(firestore)

        monitorJob = serviceScope.launch {
            combine(
                Firebase.auth.authStateFlow(),
                prefs.alwaysOnBackgroundFlow,
                prefs.callRingtoneEnabledFlow
            ) { user, alwaysOn, ringtoneEnabled ->
                Triple(user?.uid, alwaysOn, ringtoneEnabled)
            }.collect { (uid, alwaysOn, ringtoneEnabled) ->
                IncomingAlertCoordinator.setCallRingtoneEnabled(ringtoneEnabled)
                shouldStayAlive = alwaysOn && !uid.isNullOrBlank()

                if (uid.isNullOrBlank() || !alwaysOn) {
                    observingUid = null
                    uidListenersJob?.cancel()
                    uidListenersJob = null
                    IncomingAlertCoordinator.setServiceRunning(false)
                    if (uid.isNullOrBlank()) {
                        IncomingAlertCoordinator.resetSession()
                    }
                    ServiceCompat.stopForeground(this@BackgroundMessagingService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return@collect
                }

                if (observingUid != uid || uidListenersJob?.isActive != true) {
                    observingUid = uid
                    startUidListeners(uid, userRepo, chatRepo, callRepo)
                }
            }
        }
    }

    private fun startUidListeners(
        uid: String,
        userRepo: UserRepository,
        chatRepo: ChatRepository,
        callRepo: SocialCallRepository
    ) {
        uidListenersJob?.cancel()
        uidListenersJob = serviceScope.launch {
            val usersMap = mutableMapOf<String, PublicUser>()

            launch {
                while (true) {
                    try {
                        userRepo.observeDiscoverableUsers()
                            .catch { e ->
                                if (e is CancellationException) throw e
                                Log.w(TAG, "Discoverable users observer error: ${e.message}")
                            }
                            .collect { list ->
                                synchronized(usersMap) {
                                    usersMap.clear()
                                    list.forEach { usersMap[it.userId] = it }
                                }
                            }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Users listener retry after error: ${e.message}")
                    }
                    delay(5000L)
                }
            }

            launch {
                while (true) {
                    try {
                        chatRepo.observeChats(uid)
                            .catch { e ->
                                if (e is CancellationException) throw e
                                Log.w(TAG, "Chats observer error: ${e.message}")
                            }
                            .collect { chats ->
                                val snapshotUsers = synchronized(usersMap) { usersMap.toMap() }
                                IncomingAlertCoordinator.processChatsSnapshot(
                                    context = applicationContext,
                                    currentUserId = uid,
                                    chats = chats,
                                    usersById = snapshotUsers
                                )
                            }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Chats listener retry after error: ${e.message}")
                    }
                    delay(5000L)
                }
            }

            launch {
                while (true) {
                    try {
                        callRepo.observeCalls(uid)
                            .catch { e ->
                                if (e is CancellationException) throw e
                                Log.w(TAG, "Calls observer error: ${e.message}")
                            }
                            .collect { calls ->
                                IncomingAlertCoordinator.processCallsSnapshot(
                                    context = applicationContext,
                                    currentUserId = uid,
                                    calls = calls,
                                    hasActiveCall = IncomingAlertCoordinator.hasActiveCallInProgress()
                                )
                            }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Calls listener retry after error: ${e.message}")
                    }
                    delay(5000L)
                }
            }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (shouldStayAlive && Firebase.auth.currentUser != null) {
            Log.d(TAG, "Task removed; ensuring BackgroundMessagingService remains active")
            start(applicationContext)
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.w(TAG, "Foreground service timeout reached; stopping cleanly")
        IncomingAlertCoordinator.setServiceRunning(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        IncomingAlertCoordinator.setServiceRunning(false)
        uidListenersJob?.cancel()
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "BgMessagingService"
        private const val NOTIFICATION_ID = 4402

        fun start(context: Context) {
            val appContext = context.applicationContext
            try {
                val intent = Intent(appContext, BackgroundMessagingService::class.java)
                ContextCompat.startForegroundService(appContext, intent)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to start BackgroundMessagingService: ${e.message}")
            }
        }

        fun stop(context: Context) {
            val appContext = context.applicationContext
            try {
                IncomingAlertCoordinator.setServiceRunning(false)
                appContext.stopService(Intent(appContext, BackgroundMessagingService::class.java))
            } catch (_: Exception) {
            }
        }
    }
}
