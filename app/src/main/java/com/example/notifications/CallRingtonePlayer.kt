package com.example.notifications

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Plays device ringtone + vibration for incoming calls and subtle ringback tone for outgoing calls.
 */
object CallRingtonePlayer {
    private const val TAG = "CallRingtonePlayer"
    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var activeCallId: String? = null
    private var mediaPlayer: MediaPlayer? = null
    private var fallbackRingtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var previewStopJob: Job? = null

    private var ringbackJob: Job? = null
    private var toneGenerator: ToneGenerator? = null

    fun startIncomingRingtone(context: Context, callId: String, soundEnabled: Boolean = true) {
        val appContext = context.applicationContext
        synchronized(lock) {
            if (activeCallId == callId && (mediaPlayer != null || fallbackRingtone != null || vibrator != null)) {
                return
            }
            stopIncomingRingtoneLocked()
            activeCallId = callId

            val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL

            if (soundEnabled && ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                startRingtoneAudioLocked(appContext)
            }
            if (ringerMode != AudioManager.RINGER_MODE_SILENT) {
                startVibrationLocked(appContext)
            }
        }
    }

    fun playTestRingtone(context: Context, durationMs: Long = 3000L) {
        val appContext = context.applicationContext
        synchronized(lock) {
            stopIncomingRingtoneLocked()
            activeCallId = "__test_ringtone__"
            startRingtoneAudioLocked(appContext)
            startVibrationLocked(appContext)
            previewStopJob?.cancel()
            previewStopJob = scope.launch {
                delay(durationMs)
                stopIncomingRingtone("__test_ringtone__")
            }
        }
    }

    fun stopIncomingRingtone(onlyForCallId: String? = null) {
        synchronized(lock) {
            if (onlyForCallId != null && activeCallId != onlyForCallId) return
            stopIncomingRingtoneLocked()
        }
    }

    fun startOutgoingRingback(soundEnabled: Boolean = true) {
        if (!soundEnabled) return
        synchronized(lock) {
            stopOutgoingRingbackLocked()
            ringbackJob = scope.launch {
                try {
                    val tg = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 55)
                    synchronized(lock) { toneGenerator = tg }
                    while (isActive) {
                        try {
                            tg.startTone(ToneGenerator.TONE_SUP_RINGTONE, 1400)
                        } catch (_: Exception) {
                            break
                        }
                        delay(3600L)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Unable to play outgoing ringback tone: ${e.message}")
                } finally {
                    synchronized(lock) {
                        releaseToneGeneratorLocked()
                    }
                }
            }
        }
    }

    fun stopOutgoingRingback() {
        synchronized(lock) {
            stopOutgoingRingbackLocked()
        }
    }

    private fun startRingtoneAudioLocked(appContext: Context) {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: return

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(appContext, uri)
                isLooping = true
                prepare()
                start()
            }
            mediaPlayer = player
        } catch (e: Exception) {
            Log.w(TAG, "MediaPlayer ringtone failed, trying RingtoneManager fallback: ${e.message}")
            try {
                val ringtone = RingtoneManager.getRingtone(appContext, uri)?.apply {
                    audioAttributes = attrs
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        isLooping = true
                    }
                    play()
                }
                fallbackRingtone = ringtone
            } catch (ex: Exception) {
                Log.w(TAG, "Ringtone fallback failed: ${ex.message}")
            }
        }
    }

    private fun startVibrationLocked(appContext: Context) {
        try {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vib != null && vib.hasVibrator()) {
                val pattern = longArrayOf(0L, 800L, 600L, 800L, 600L)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
                } else {
                    @Suppress("DEPRECATION")
                    vib.vibrate(pattern, 0)
                }
                vibrator = vib
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vibration unavailable: ${e.message}")
        }
    }

    private fun stopIncomingRingtoneLocked() {
        previewStopJob?.cancel()
        previewStopJob = null
        activeCallId = null
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null

        try {
            fallbackRingtone?.stop()
        } catch (_: Exception) {
        }
        fallbackRingtone = null

        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        vibrator = null
    }

    private fun stopOutgoingRingbackLocked() {
        ringbackJob?.cancel()
        ringbackJob = null
        releaseToneGeneratorLocked()
    }

    private fun releaseToneGeneratorLocked() {
        try {
            toneGenerator?.stopTone()
        } catch (_: Exception) {
        }
        try {
            toneGenerator?.release()
        } catch (_: Exception) {
        }
        toneGenerator = null
    }
}
