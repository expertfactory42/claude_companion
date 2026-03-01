package com.claudecompanion.app.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Log
import com.claudecompanion.app.config.ApiConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

class AudioRecorder {

    companion object {
        private const val TAG = "AudioRecorder"
    }

    private var audioRecord: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private val _audioChunks = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    val audioChunks: SharedFlow<ByteArray> = _audioChunks.asSharedFlow()

    private val bufferSize = maxOf(
        AudioRecord.getMinBufferSize(
            ApiConfig.SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ),
        ApiConfig.CHUNK_SIZE_BYTES
    )

    @SuppressLint("MissingPermission")
    fun start() {
        audioRecord = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            ApiConfig.SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize * 2
        ).also { recorder ->
            if (recorder.state == AudioRecord.STATE_INITIALIZED) {
                val sessionId = recorder.audioSessionId

                if (AcousticEchoCanceler.isAvailable()) {
                    echoCanceler = AcousticEchoCanceler.create(sessionId)?.also {
                        it.enabled = true
                        Log.d(TAG, "AcousticEchoCanceler enabled")
                    }
                }

                if (NoiseSuppressor.isAvailable()) {
                    noiseSuppressor = NoiseSuppressor.create(sessionId)?.also {
                        it.enabled = true
                        Log.d(TAG, "NoiseSuppressor enabled")
                    }
                }

                recorder.startRecording()
            }
        }
    }

    suspend fun readLoop() = withContext(Dispatchers.IO) {
        val buffer = ByteArray(ApiConfig.CHUNK_SIZE_BYTES)
        val recorder = audioRecord ?: return@withContext

        while (isActive && recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
            val bytesRead = recorder.read(buffer, 0, buffer.size)
            if (bytesRead > 0) {
                _audioChunks.emit(buffer.copyOf(bytesRead))
            }
        }
    }

    fun stop() {
        echoCanceler?.release()
        echoCanceler = null
        noiseSuppressor?.release()
        noiseSuppressor = null
        audioRecord?.apply {
            if (recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                stop()
            }
            release()
        }
        audioRecord = null
    }
}
