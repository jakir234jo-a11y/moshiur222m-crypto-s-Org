package com.example.media

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class AudioPlaybackState(
    val activeMessageId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1.0f
)

class AudioPlayerHelper(private val context: Context) {
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

    fun togglePlay(messageId: String, mediaUrl: String, scope: CoroutineScope) {
        val current = _state.value
        if (current.activeMessageId == messageId && mediaPlayer != null) {
            if (current.isPlaying) {
                mediaPlayer?.pause()
                _state.value = current.copy(isPlaying = false)
            } else {
                mediaPlayer?.start()
                applySpeed(current.speed)
                _state.value = current.copy(isPlaying = true)
                startProgressLoop(scope)
            }
            return
        }

        stop()
        try {
            val mp = MediaPlayer()
            if (mediaUrl.startsWith("data:")) {
                val base64Part = mediaUrl.substringAfter("base64,", "")
                val bytes = Base64.decode(base64Part, Base64.DEFAULT)
                val tempFile = File(context.cacheDir, "play_${messageId.take(12)}.m4a")
                tempFile.writeBytes(bytes)
                mp.setDataSource(tempFile.absolutePath)
            } else {
                mp.setDataSource(context, Uri.parse(mediaUrl))
            }
            mp.prepareAsync()
            mp.setOnPreparedListener { player ->
                player.start()
                applySpeed(_state.value.speed)
                _state.value = _state.value.copy(
                    activeMessageId = messageId,
                    isPlaying = true,
                    durationMs = player.duration.toLong().coerceAtLeast(1L),
                    positionMs = 0L
                )
                startProgressLoop(scope)
            }
            mp.setOnCompletionListener {
                _state.value = _state.value.copy(isPlaying = false, positionMs = 0L)
                progressJob?.cancel()
            }
            mediaPlayer = mp
            _state.value = _state.value.copy(activeMessageId = messageId)
        } catch (e: Exception) {
            Log.e("AudioPlayer", "Failed to play audio", e)
            stop()
        }
    }

    fun cycleSpeed() {
        val nextSpeed = when (_state.value.speed) {
            1.0f -> 1.5f
            1.5f -> 2.0f
            else -> 1.0f
        }
        _state.value = _state.value.copy(speed = nextSpeed)
        applySpeed(nextSpeed)
    }

    private fun applySpeed(speed: Float) {
        try {
            val mp = mediaPlayer ?: return
            if (mp.isPlaying) {
                mp.playbackParams = mp.playbackParams.setSpeed(speed)
            }
        } catch (e: Exception) {
            Log.w("AudioPlayer", "Playback speed change failed: ${e.message}")
        }
    }

    private fun startProgressLoop(scope: CoroutineScope) {
        progressJob?.cancel()
        progressJob = scope.launch(Dispatchers.Main) {
            while (isActive && _state.value.isPlaying) {
                val pos = mediaPlayer?.currentPosition?.toLong() ?: 0L
                _state.value = _state.value.copy(positionMs = pos)
                delay(120L)
            }
        }
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        _state.value = AudioPlaybackState(speed = _state.value.speed)
    }
}
