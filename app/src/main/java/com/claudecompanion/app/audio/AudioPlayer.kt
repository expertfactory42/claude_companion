package com.claudecompanion.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.claudecompanion.app.config.ApiConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

class AudioPlayer {

    private var audioTrack: AudioTrack? = null
    private val audioQueue = Channel<ByteArray>(Channel.UNLIMITED)

    fun start() {
        val minBufSize = AudioTrack.getMinBufferSize(
            ApiConfig.SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )

        audioTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(ApiConfig.SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build()
            )
            .setBufferSizeInBytes(minBufSize * 4)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
            .also { it.play() }
    }

    fun enqueue(pcmData: ByteArray) {
        audioQueue.trySend(pcmData)
    }

    suspend fun playbackLoop() = withContext(Dispatchers.IO) {
        val track = audioTrack ?: return@withContext

        while (isActive) {
            val chunk = audioQueue.receive()
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.write(chunk, 0, chunk.size)
            }
        }
    }

    fun clearQueue() {
        while (audioQueue.tryReceive().isSuccess) { /* discard */ }
        audioTrack?.flush()
    }

    fun stop() {
        audioTrack?.apply {
            if (playState == AudioTrack.PLAYSTATE_PLAYING) {
                stop()
            }
            release()
        }
        audioTrack = null
        audioQueue.close()
    }
}
