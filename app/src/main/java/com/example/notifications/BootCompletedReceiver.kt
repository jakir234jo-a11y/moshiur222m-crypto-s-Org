package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.PreferencesManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = PreferencesManager(appContext)
                val alwaysOn = prefs.alwaysOnBackgroundFlow.first()
                val signedIn = Firebase.auth.currentUser != null
                if (alwaysOn && signedIn) {
                    Log.d("BootCompletedReceiver", "Restarting BackgroundMessagingService after $action")
                    BackgroundMessagingService.start(appContext)
                }
            } catch (e: Exception) {
                Log.w("BootCompletedReceiver", "Error starting background service on $action: ${e.message}")
            } finally {
                pendingResult.finish()
            }
        }
    }
}
