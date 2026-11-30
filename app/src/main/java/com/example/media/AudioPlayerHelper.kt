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
import kotlinx.coroutines.withContext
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
    private var prepareJob: Job? = null
    private var playGeneration: Long = 0L

    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

    fun togglePlay(messageId: String, mediaUrl: String, scope: CoroutineScope) {
        val current = _state.value
        val activePlayer = mediaPlayer
        if (current.activeMessageId == messageId && activePlayer != null) {
            try {
                if (current.isPlaying) {
                    activePlayer.pause()
                    _state.value = current.copy(isPlaying = false)
                } else {
                    activePlayer.start()
                    applySpeed(current.speed)
                    _state.value = current.copy(isPlaying = true)
                    startProgressLoop(scope)
                }
            } catch (e: Exception) {
                Log.w("AudioPlayer", "Toggle playback failed: ${e.message}")
                stop()
            }
            return
        }

        stop()
        val generation = ++playGeneration
        _state.value = _state.value.copy(activeMessageId = messageId, isPlaying = false, positionMs = 0L)

        prepareJob = scope.launch(Dispatchers.Main) {
            try {
                val dataSourcePath: String?
                val dataSourceUri: Uri?
                if (mediaUrl.startsWith("data:")) {
                    dataSourcePath = withContext(Dispatchers.IO) {
                        val base64Part = mediaUrl.substringAfter("base64,", "")
                        if (base64Part.isBlank()) return@withContext null
                        val bytes = Base64.decode(base64Part, Base64.DEFAULT)
                        val tempFile = File(context.cacheDir, "play_${messageId.take(12)}.m4a")
                        tempFile.writeBytes(bytes)
                        tempFile.absolutePath
                    }
                    if (dataSourcePath == null) {
                        stop()
                        return@launch
                    }
                    dataSourceUri = null
                } else {
                    dataSourcePath = null
                    dataSourceUri = Uri.parse(mediaUrl)
                }

                if (!isActive || generation != playGeneration) return@launch

                val mp = MediaPlayer()
                if (dataSourcePath != null) {
                    mp.setDataSource(dataSourcePath)
                } else if (dataSourceUri != null) {
                    mp.setDataSource(context, dataSourceUri)
                }
                mp.setOnErrorListener { _, what, extra ->
                    Log.e("AudioPlayer", "MediaPlayer error what=$what extra=$extra")
                    if (generation == playGeneration) {
                        stop()
                    }
                    true
                }
                mp.setOnPreparedListener { player ->
                    if (generation != playGeneration) {
                        try {
                            player.release()
                        } catch (_: Exception) {
                        }
                        return@setOnPreparedListener
                    }
                    try {
                        player.start()
                        applySpeed(_state.value.speed)
                        _state.value = _state.value.copy(
                            activeMessageId = messageId,
                            isPlaying = true,
                            durationMs = player.duration.toLong().coerceAtLeast(1L),
                            positionMs = 0L
                        )
                        startProgressLoop(scope)
                    } catch (e: Exception) {
                        Log.e("AudioPlayer", "Failed to start prepared audio", e)
                        stop()
                    }
                }
                mp.setOnCompletionListener {
                    if (generation == playGeneration) {
                        _state.value = _state.value.copy(isPlaying = false, positionMs = 0L)
                        progressJob?.cancel()
                    }
                }
                mediaPlayer = mp
                mp.prepareAsync()
            } catch (e: Exception) {
                Log.e("AudioPlayer", "Failed to play audio", e)
                if (generation == playGeneration) {
                    stop()
                }
            }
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
                val pos = try {
                    mediaPlayer?.currentPosition?.toLong() ?: 0L
                } catch (_: Exception) {
                    0L
                }
                _state.value = _state.value.copy(positionMs = pos)
                delay(120L)
            }
        }
    }

    fun stop() {
        playGeneration++
        prepareJob?.cancel()
        prepareJob = null
        progressJob?.cancel()
        progressJob = null
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            try {
                if (mp.isPlaying) {
                    mp.stop()
                }
            } catch (_: Exception) {
            }
            try {
                mp.reset()
            } catch (_: Exception) {
            }
            try {
                mp.release()
            } catch (_: Exception) {
            }
        }
        _state.value = AudioPlaybackState(speed = _state.value.speed)
    }
}
