package com.claudecompanion.app.config

import com.claudecompanion.app.BuildConfig

object ApiConfig {
    val openAiApiKey: String get() = BuildConfig.OPENAI_API_KEY
    val realtimeUrl: String get() = BuildConfig.OPENAI_REALTIME_URL

    // Audio constants required by OpenAI Realtime API
    const val SAMPLE_RATE = 24000
    const val AUDIO_FORMAT_BITS = 16
    const val CHANNELS = 1 // mono
    const val AUDIO_CHUNK_DURATION_MS = 100

    // Derived
    const val BYTES_PER_SAMPLE = AUDIO_FORMAT_BITS / 8
    val CHUNK_SIZE_BYTES = SAMPLE_RATE * BYTES_PER_SAMPLE * CHANNELS * AUDIO_CHUNK_DURATION_MS / 1000

    const val REALTIME_MODEL = "gpt-4o-realtime-preview-2024-12-17"

    const val SEND_DATA_URL = "https://us-central1-claude-companion-app.cloudfunctions.net/sendData"
}
