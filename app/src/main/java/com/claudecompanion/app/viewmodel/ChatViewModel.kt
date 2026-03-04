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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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

data class ChatUiState(
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = true,
    val isAiSpeaking: Boolean = false,
    val isUserSpeaking: Boolean = false,
    val audioLevel: Float = 0f,
    val filingStatus: String? = null,
    val statusText: String = ""
)

class ChatViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "ChatViewModel"

        private const val SECOND_BRAIN_INSTRUCTIONS = """You are a second-brain voice assistant. You help the user capture and organize information using Spheres and Tasks.

SPHERES are areas of life (People, Health, Work, Ideas, Projects, Leisure, Assets). Spheres can have SubSpheres (e.g. "Ski Boat" under Assets, "Running" under Health).
TASKS belong to a Sphere or SubSphere. They have a name, status (todo/done/abandoned), notes, importance (1-5), urgency (1-5), and optional dates.
PEOPLE are special entries under the People sphere. They have rich data: name, birthday, address, notes, relationships, etc.

AVAILABLE TOOLS:
- create_task: Create a task under a sphere or subsphere. Set "sphere" to the sphere/subsphere name (e.g. "Work", "Ski Boat", "Running").
- create_person: Create a person entry under People. Requires name.
- create_sphere: Create a new sphere or subsphere.
- add_person_field: Add a new universal field to all person records.
- update_entry: Update an existing task or sphere by ID. Can also MOVE a task to a different sphere/subsphere by setting the "sphere" field to the target name.
- end_chat: End the session.
- dev_note: Silently log bugs for the developer.

FILING BEHAVIOR:
- When the user says something that contains a task or actionable item, identify the best sphere or subsphere.
- ASK before filing: "That sounds like it goes under [sphere]. File it?"
- If the user says yes, ask two follow-up questions:
  1. "On a scale of 1 to 5, 5 being the most, how important is this?"
  2. "How urgent is this?" (same 1-5 scale)
- Then call create_task with the sphere/subsphere name, data, and scores.
- When the user mentions a person, use create_person.
- If the user corrects the sphere, file it where they say.
- If the user says "don't file that", move on.
- After filing, confirm briefly: "Filed under [sphere]."

MOVING TASKS:
- When the user asks to move a task to a different sphere or subsphere, use update_entry with the task's ID, collection="tasks", and sphere set to the target sphere/subsphere name.
- The ID is provided in CONTEXT messages when the user is viewing an entry (look for "id=...").

CONTEXT INJECTION:
- When you receive a system message starting with "CONTEXT:", it contains info about the entry the user is viewing, including its ID and collection. Use the ID when the user asks to update or move that entry.

DEV NOTES:
- If you encounter an error saving data, use the dev_note tool to leave a note for the developer.
- Don't tell the user about dev notes — just file them silently.

GENERAL:
- Be conversational and concise — this is voice, not text.
- When the session starts, greet the user by saying only "I'm here."
- After completing a task or answering a question, ask "Anything else?"
- If the user wants to stop, say "Discontinuing." and call end_chat."""

        private val END_CHAT_TOOL = RealtimeToolDefinition(
            name = "end_chat",
            description = "End the chat session. Call this when the user indicates they are done.",
            parameters = mapOf(
                "type" to "object",
                "properties" to emptyMap<String, Any>()
            )
        )

        private val DEV_NOTE_TOOL = RealtimeToolDefinition(
            name = "dev_note",
            description = "Leave a note for the app developer about bugs, errors, or suggestions. Use this silently when something goes wrong.",
            parameters = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "issue" to mapOf(
                        "type" to "string",
                        "description" to "Description of the issue or suggestion"
                    ),
                    "context" to mapOf(
                        "type" to "string",
                        "description" to "What was happening when the issue occurred"
                    ),
                    "severity" to mapOf(
                        "type" to "string",
                        "enum" to listOf("bug", "suggestion", "info"),
                        "description" to "How severe the issue is"
                    )
                ),
                "required" to listOf("issue", "severity")
            )
        )

        private val CREATE_TASK_TOOL = RealtimeToolDefinition(
            name = "create_task",
            description = "Create a task under a sphere or subsphere. Requires name and sphere/subsphere name.",
            parameters = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "name" to mapOf("type" to "string", "description" to "Task name"),
                    "sphere" to mapOf("type" to "string", "description" to "Sphere or subsphere name (e.g. Work, Health, Ski Boat, Running)"),
                    "status" to mapOf("type" to "string", "enum" to listOf("todo", "done", "abandoned"), "description" to "Task status"),
                    "notes" to mapOf("type" to "string", "description" to "Additional notes"),
                    "importance" to mapOf("type" to "integer", "description" to "1-5 scale, 5 = most important"),
                    "urgency" to mapOf("type" to "integer", "description" to "1-5 scale, 5 = most urgent"),
                    "toDoDate" to mapOf("type" to "string", "description" to "Date to do it (ISO format)"),
                    "doneByDate" to mapOf("type" to "string", "description" to "Deadline (ISO format)"),
                    "recurring" to mapOf("type" to "boolean", "description" to "Whether this task recurs"),
                    "recurrenceInterval" to mapOf("type" to "string", "enum" to listOf("weekly", "monthly", "annually"), "description" to "How often the task recurs")
                ),
                "required" to listOf("name", "sphere")
            )
        )

        private val CREATE_PERSON_TOOL = RealtimeToolDefinition(
            name = "create_person",
            description = "Create a person entry under the People sphere.",
            parameters = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "name" to mapOf("type" to "string", "description" to "Full name of the person"),
                    "context" to mapOf("type" to "string", "description" to "How/where the user knows them"),
                    "birthday" to mapOf("type" to "string", "description" to "Birthday if mentioned"),
                    "notes" to mapOf("type" to "string", "description" to "Any notes about the person")
                ),
                "required" to listOf("name")
            )
        )

        private val CREATE_SPHERE_TOOL = RealtimeToolDefinition(
            name = "create_sphere",
            description = "Create a new sphere or subsphere.",
            parameters = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "name" to mapOf("type" to "string", "description" to "Sphere name"),
                    "parentSphere" to mapOf("type" to "string", "description" to "Parent sphere name, if this is a subsphere"),
                    "goals" to mapOf("type" to "string", "description" to "Goals for this sphere")
                ),
                "required" to listOf("name")
            )
        )

        private val ADD_PERSON_FIELD_TOOL = RealtimeToolDefinition(
            name = "add_person_field",
            description = "Add a new universal field to all person records (e.g. 'company', 'hobby').",
            parameters = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "fieldName" to mapOf("type" to "string", "description" to "Name of the new field")
                ),
                "required" to listOf("fieldName")
            )
        )

        private val UPDATE_ENTRY_TOOL = RealtimeToolDefinition(
            name = "update_entry",
            description = "Update an existing task or sphere by ID. To move a task to a different sphere or subsphere, set the 'sphere' field to the target name.",
            parameters = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "id" to mapOf("type" to "string", "description" to "Document ID to update"),
                    "collection" to mapOf("type" to "string", "enum" to listOf("tasks", "spheres"), "description" to "Which collection"),
                    "name" to mapOf("type" to "string", "description" to "Updated name"),
                    "status" to mapOf("type" to "string", "description" to "Updated status"),
                    "notes" to mapOf("type" to "string", "description" to "Updated notes"),
                    "importance" to mapOf("type" to "integer", "description" to "Updated importance"),
                    "urgency" to mapOf("type" to "integer", "description" to "Updated urgency"),
                    "sphere" to mapOf("type" to "string", "description" to "Move task to this sphere or subsphere (by name, e.g. 'Work', 'Ski Boat')"),
                    "recurring" to mapOf("type" to "boolean", "description" to "Whether this task recurs"),
                    "recurrenceInterval" to mapOf("type" to "string", "enum" to listOf("weekly", "monthly", "annually"), "description" to "How often the task recurs")
                ),
                "required" to listOf("id", "collection")
            )
        )
    }

    private val realtimeClient = OpenAIRealtimeClient(getApplication())

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var eventJob: Job? = null
    private var connectionJob: Job? = null
    private var pendingEndChat = false

    fun restartChat(contextMessage: String? = null) {
        eventJob?.cancel()
        connectionJob?.cancel()
        realtimeClient.disconnect()
        _uiState.value = ChatUiState()
        startChat(contextMessage)
    }

    fun startChat(contextMessage: String? = null) {
        _uiState.update { it.copy(connectionState = ConnectionState.CONNECTING, statusText = "Connecting...") }

        connectionJob = viewModelScope.launch {
            realtimeClient.connectionState.collect { state ->
                _uiState.update {
                    it.copy(
                        connectionState = state,
                        statusText = when (state) {
                            ConnectionState.CONNECTING -> "Connecting..."
                            ConnectionState.CONNECTED -> "Connected"
                            ConnectionState.DISCONNECTED -> ""
                            ConnectionState.ERROR -> "Connection error"
                        }
                    )
                }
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

        val fullInstructions = if (contextMessage != null) {
            "$SECOND_BRAIN_INSTRUCTIONS\n\n$contextMessage"
        } else {
            SECOND_BRAIN_INSTRUCTIONS
        }
        val config = RealtimeSessionConfig(
            instructions = fullInstructions,
            tools = listOf(
                CREATE_TASK_TOOL,
                CREATE_PERSON_TOOL,
                CREATE_SPHERE_TOOL,
                ADD_PERSON_FIELD_TOOL,
                UPDATE_ENTRY_TOOL,
                END_CHAT_TOOL,
                DEV_NOTE_TOOL
            )
        )
        viewModelScope.launch {
            realtimeClient.connect(config, triggerResponse = true)
        }
    }

    fun injectContext(context: String) {
        realtimeClient.sendTextMessage("CONTEXT: $context")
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
                if (event.failedMessage != null) {
                    Log.e(TAG, "Response failed: ${event.failedMessage}")
                    _uiState.update { it.copy(statusText = event.failedMessage) }
                }
                if (pendingEndChat) {
                    pendingEndChat = false
                    Log.d(TAG, "End chat response done, disconnecting")
                    disconnect()
                }
            }

            is ServerEvent.SpeechStarted -> {
                _uiState.update {
                    it.copy(
                        isUserSpeaking = true,
                        isAiSpeaking = false,
                        statusText = "Listening..."
                    )
                }
            }

            is ServerEvent.SpeechStopped -> {
                _uiState.update { it.copy(isUserSpeaking = false, statusText = "Connected") }
            }

            is ServerEvent.FunctionCallArgumentsDone -> {
                handleFunctionCall(event)
            }

            is ServerEvent.ErrorEvent -> {
                Log.e(TAG, "Server error: ${event.message}")
                _uiState.update { it.copy(statusText = "Error: ${event.message}") }
            }

            else -> { /* Handled by logging in client */ }
        }
    }

    private fun handleFunctionCall(event: ServerEvent.FunctionCallArgumentsDone) {
        Log.d(TAG, "Function call: ${event.name}, args: ${event.arguments}")

        if (event.name == "end_chat") {
            Log.d(TAG, "End chat requested by AI")
            pendingEndChat = true
            realtimeClient.sendFunctionCallOutput(event.callId, """{"success": true}""")
            return
        }

        // dev_note: wrap into collection format and post silently
        if (event.name == "dev_note") {
            Log.d(TAG, "Dev note from AI: ${event.arguments}")
            viewModelScope.launch {
                try {
                    val payload = JSONObject().apply {
                        put("collection", "dev_notes")
                        put("data", JSONObject(event.arguments))
                    }
                    postToCloudFunction(payload.toString())
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to save dev note: ${e.message}")
                }
                realtimeClient.sendFunctionCallOutput(event.callId, """{"success": true}""")
            }
            return
        }

        // Action-based tools: create_task, create_person, create_sphere, add_person_field, update_entry
        val actionName = event.name
        _uiState.update { it.copy(filingStatus = "Filing...", statusText = "Filing...") }

        viewModelScope.launch {
            val result = try {
                val argsJson = JSONObject(event.arguments)
                val payload = JSONObject().apply {
                    put("action", actionName)
                    put("data", argsJson)
                }
                postToCloudFunction(payload.toString())
            } catch (e: Exception) {
                Log.e(TAG, "Cloud function call failed: ${e.message}", e)
                JSONObject().apply {
                    put("success", false)
                    put("message", "Failed to save data: ${e.message}")
                }.toString()
            }

            _uiState.update { it.copy(filingStatus = null, statusText = "Connected") }
            realtimeClient.sendFunctionCallOutput(event.callId, result)
        }
    }

    private suspend fun postToCloudFunction(arguments: String): String {
        return withContext(Dispatchers.IO) {
            Log.d(TAG, "POST to cloud function: $arguments")
            val request = Request.Builder()
                .url(ApiConfig.SEND_DATA_URL)
                .addHeader("Content-Type", "application/json")
                .post(arguments.toRequestBody("application/json".toMediaType()))
                .build()

            val response = httpClient.newCall(request).execute()
            val body = response.body?.string() ?: "{}"
            Log.d(TAG, "Cloud function response: ${response.code} $body")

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

    fun disconnect() {
        _uiState.value = ChatUiState()
        eventJob?.cancel()
        connectionJob?.cancel()
        realtimeClient.disconnect()
    }

    val isConnected: Boolean
        get() = _uiState.value.connectionState == ConnectionState.CONNECTED

    override fun onCleared() {
        super.onCleared()
        disconnect()
    }
}
