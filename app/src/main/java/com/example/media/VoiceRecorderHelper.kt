package com.example.media

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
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

data class VoiceRecordingState(
    val isRecording: Boolean = false,
    val durationMs: Long = 0L,
    val amplitudes: List<Float> = emptyList(),
    val recordedFile: File? = null
)

class VoiceRecorderHelper(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var timerJob: Job? = null
    private var startTimeMs: Long = 0L

    private val _state = MutableStateFlow(VoiceRecordingState())
    val state: StateFlow<VoiceRecordingState> = _state.asStateFlow()

    fun startRecording(scope: CoroutineScope): Boolean {
        if (_state.value.isRecording) return false
        return try {
            val file = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            outputFile = file
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioSamplingRate(24000)
            mr.setAudioEncodingBitRate(32000)
            mr.setOutputFile(file.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            startTimeMs = System.currentTimeMillis()
            _state.value = VoiceRecordingState(isRecording = true, durationMs = 0L, amplitudes = emptyList())

            timerJob = scope.launch(Dispatchers.Default) {
                while (isActive && _state.value.isRecording) {
                    val amp = try {
                        ((recorder?.maxAmplitude ?: 0) / 32767f).coerceIn(0.08f, 1f)
                    } catch (_: Exception) {
                        0.1f
                    }
                    val current = _state.value
                    _state.value = current.copy(
                        durationMs = System.currentTimeMillis() - startTimeMs,
                        amplitudes = (current.amplitudes + amp).takeLast(32)
                    )
                    delay(120L)
                }
            }
            true
        } catch (e: Exception) {
            Log.e("VoiceRecorder", "Failed to start recording", e)
            cleanupRecorder()
            false
        }
    }

    fun stopRecording(): Pair<File, Long>? {
        timerJob?.cancel()
        timerJob = null
        val duration = System.currentTimeMillis() - startTimeMs
        return try {
            recorder?.stop()
            recorder?.release()
            recorder = null
            val file = outputFile
            _state.value = VoiceRecordingState(
                isRecording = false,
                durationMs = duration,
                amplitudes = _state.value.amplitudes,
                recordedFile = file
            )
            if (file != null && file.exists() && file.length() > 0) file to duration else null
        } catch (e: Exception) {
            Log.w("VoiceRecorder", "Stop recording error: ${e.message}")
            cleanupRecorder()
            null
        }
    }

    fun discardRecording() {
        timerJob?.cancel()
        timerJob = null
        cleanupRecorder()
        outputFile?.delete()
        outputFile = null
        _state.value = VoiceRecordingState()
    }

    private fun cleanupRecorder() {
        try {
            recorder?.reset()
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        _state.value = _state.value.copy(isRecording = false)
    }
}
