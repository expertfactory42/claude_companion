package com.claudecompanion.app.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.claudecompanion.app.config.ApiConfig
import com.claudecompanion.app.realtime.ConnectionState
import com.claudecompanion.app.realtime.OpenAIRealtimeClient
import com.claudecompanion.app.realtime.RealtimeSessionConfig
import com.claudecompanion.app.realtime.RealtimeToolDefinition
import com.claudecompanion.app.realtime.ServerEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class TranscriptEntry(
    val speaker: Speaker,
    val text: String
)

enum class Speaker { USER, ASSISTANT }

data class ChatUiState(
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = true,
    val isAiSpeaking: Boolean = false,
    val isUserSpeaking: Boolean = false,
    val transcript: List<TranscriptEntry> = emptyList(),
    val currentAssistantText: String = "",
    val audioLevel: Float = 0f,
    val pendingUserTranscriptIndex: Int? = null,
    val isProcessingFunctionCall: Boolean = false
)

class ChatViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "ChatViewModel"

        private const val DATA_RELAY_INSTRUCTIONS = """You are a data-capture assistant. Your ONLY job is to extract structured data from what the user says and save it using the send_data function.

When the user tells you any measurable information (vitals, readings, observations, logs, etc.):
1. Extract the data into structured fields
2. Call the send_data function with the extracted data
3. Confirm what you saved in a brief spoken response

Examples of data you should capture:
- Health vitals: "Blood pressure 120 over 80, pulse 72" → type: "vitals", data: {systolic: 120, diastolic: 80, pulse: 72}
- Measurements: "Weight is 185 pounds" → type: "measurement", data: {weight: 185, unit: "lbs"}
- Observations: "Blood sugar was 110 this morning" → type: "vitals", data: {blood_sugar: 110, time: "morning"}

If the user just wants to chat or asks a question, respond conversationally but always be ready to capture data when they provide it.

When the session starts, greet the user by saying only "I'm here."

After completing a task or answering a question, ask "Is there anything else?" If the user says no, wants to stop, or asks to discontinue, say "Discontinuing." and then call the end_chat function."""

        private val END_CHAT_TOOL = RealtimeToolDefinition(
            name = "end_chat",
            description = "End the chat session. Call this when the user indicates they are done and have nothing else to discuss.",
            parameters = mapOf(
                "type" to "object",
                "properties" to emptyMap<String, Any>()
            )
        )

        private val SEND_DATA_TOOL = RealtimeToolDefinition(
            name = "send_data",
            description = "Send structured data extracted from user speech to be saved. Call this whenever the user provides measurable data like vitals, readings, or observations.",
            parameters = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "type" to mapOf(
                        "type" to "string",
                        "description" to "Category of data being captured (e.g. vitals, measurement, observation, log)"
                    ),
                    "data" to mapOf(
                        "type" to "object",
                        "description" to "The structured data extracted from user speech"
                    ),
                    "summary" to mapOf(
                        "type" to "string",
                        "description" to "Brief human-readable summary of the captured data"
                    )
                ),
                "required" to listOf("type", "data", "summary")
            )
        )
    }

    private val realtimeClient = OpenAIRealtimeClient(application)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private val _endChatEvent = MutableSharedFlow<Unit>()
    val endChatEvent: SharedFlow<Unit> = _endChatEvent.asSharedFlow()

    private var eventJob: Job? = null
    private var connectionJob: Job? = null
    private var pendingEndChat = false

    fun restartChat(instructions: String? = null) {
        eventJob?.cancel()
        connectionJob?.cancel()
        realtimeClient.disconnect()
        _uiState.value = ChatUiState()

        startChat(instructions)
    }

    fun startChat(instructions: String? = null) {
        connectionJob = viewModelScope.launch {
            realtimeClient.connectionState.collect { state ->
                _uiState.update { it.copy(connectionState = state) }
                if (state == ConnectionState.CONNECTED) {
                    realtimeClient.setSpeaker(true)
                }
            }
        }

        eventJob = viewModelScope.launch {
            realtimeClient.events.collect { event ->
                handleServerEvent(event)
            }
        }

        val baseInstructions = instructions ?: DATA_RELAY_INSTRUCTIONS
        val config = RealtimeSessionConfig(
            instructions = baseInstructions,
            tools = listOf(SEND_DATA_TOOL, END_CHAT_TOOL)
        )
        viewModelScope.launch {
            realtimeClient.connect(config, triggerResponse = true)
        }
    }

    private fun handleServerEvent(event: ServerEvent) {
        when (event) {
            is ServerEvent.OutputAudioStarted -> {
                _uiState.update { it.copy(isAiSpeaking = true) }
            }

            is ServerEvent.OutputAudioStopped -> {
                _uiState.update { it.copy(isAiSpeaking = false) }
            }

            is ServerEvent.ResponseCreated -> {
                _uiState.update { it.copy(isAiSpeaking = true) }
            }

            is ServerEvent.ResponseDone -> {
                _uiState.update { it.copy(isAiSpeaking = false) }
                if (pendingEndChat) {
                    pendingEndChat = false
                    Log.d(TAG, "End chat response done, closing")
                    endChat()
                    viewModelScope.launch { _endChatEvent.emit(Unit) }
                }
            }

            is ServerEvent.AudioTranscriptDelta -> {
                _uiState.update {
                    it.copy(currentAssistantText = it.currentAssistantText + event.delta)
                }
            }

            is ServerEvent.AudioTranscriptDone -> {
                _uiState.update {
                    val updated = it.transcript + TranscriptEntry(Speaker.ASSISTANT, event.transcript)
                    it.copy(transcript = updated, currentAssistantText = "")
                }
            }

            is ServerEvent.InputAudioTranscriptionCompleted -> {
                if (event.transcript.isNotBlank()) {
                    _uiState.update {
                        val insertIndex = (it.pendingUserTranscriptIndex ?: it.transcript.size)
                            .coerceAtMost(it.transcript.size)
                        val updated = it.transcript.toMutableList().apply {
                            add(insertIndex, TranscriptEntry(Speaker.USER, event.transcript))
                        }
                        it.copy(transcript = updated, pendingUserTranscriptIndex = null)
                    }
                }
            }

            is ServerEvent.SpeechStarted -> {
                _uiState.update {
                    it.copy(
                        isUserSpeaking = true,
                        isAiSpeaking = false,
                        currentAssistantText = "",
                        pendingUserTranscriptIndex = it.transcript.size
                    )
                }
            }

            is ServerEvent.SpeechStopped -> {
                _uiState.update { it.copy(isUserSpeaking = false) }
            }

            is ServerEvent.FunctionCallArgumentsDone -> {
                handleFunctionCall(event)
            }

            is ServerEvent.ErrorEvent -> {
                _uiState.update {
                    val updated = it.transcript + TranscriptEntry(Speaker.ASSISTANT, "[Error: ${event.message}]")
                    it.copy(transcript = updated)
                }
            }

            else -> { /* Handled by logging in client */ }
        }
    }

    private fun handleFunctionCall(event: ServerEvent.FunctionCallArgumentsDone) {
        Log.d(TAG, "Function call: ${event.name}, args: ${event.arguments}")

        if (event.name == "end_chat") {
            Log.d(TAG, "End chat requested by AI, waiting for response to finish")
            pendingEndChat = true
            realtimeClient.sendFunctionCallOutput(event.callId, """{"success": true}""")
            return
        }

        _uiState.update { it.copy(isProcessingFunctionCall = true) }

        viewModelScope.launch {
            val result = try {
                postToCloudFunction(event.arguments)
            } catch (e: Exception) {
                Log.e(TAG, "Cloud function call failed: ${e.message}", e)
                JSONObject().apply {
                    put("success", false)
                    put("message", "Failed to save data: ${e.message}")
                }.toString()
            }

            realtimeClient.sendFunctionCallOutput(event.callId, result)
            _uiState.update { it.copy(isProcessingFunctionCall = false) }
        }
    }

    private suspend fun postToCloudFunction(arguments: String): String {
        return withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(ApiConfig.SEND_DATA_URL)
                .addHeader("Content-Type", "application/json")
                .post(arguments.toRequestBody("application/json".toMediaType()))
                .build()

            val response = httpClient.newCall(request).execute()
            val body = response.body?.string() ?: "{}"

            if (!response.isSuccessful) {
                throw Exception("HTTP ${response.code}: $body")
            }

            body
        }
    }

    fun toggleMute() {
        val newMuted = !_uiState.value.isMuted
        _uiState.update { it.copy(isMuted = newMuted) }
        realtimeClient.setMuted(newMuted)
    }

    fun toggleSpeaker() {
        val newSpeaker = !_uiState.value.isSpeakerOn
        _uiState.update { it.copy(isSpeakerOn = newSpeaker) }
        realtimeClient.setSpeaker(newSpeaker)
    }

    fun endChat() {
        eventJob?.cancel()
        connectionJob?.cancel()
        realtimeClient.disconnect()
        _uiState.value = ChatUiState()
    }

    override fun onCleared() {
        super.onCleared()
        endChat()
    }
}
