package com.claudecompanion.app.realtime

import org.json.JSONArray
import org.json.JSONObject

// --- Client events (sent to OpenAI via data channel) ---

sealed class ClientEvent {
    abstract fun toJson(): String

    class ResponseCreate : ClientEvent() {
        override fun toJson(): String {
            return JSONObject().apply {
                put("type", "response.create")
            }.toString()
        }
    }

    data class SessionUpdate(val config: RealtimeSessionConfig) : ClientEvent() {
        override fun toJson(): String {
            val json = JSONObject().apply {
                put("type", "session.update")
                put("session", JSONObject().apply {
                    put("modalities", JSONArray(listOf("text", "audio")))
                    put("voice", config.voice)
                    put("input_audio_transcription", JSONObject().apply {
                        put("model", "whisper-1")
                    })
                    put("turn_detection", JSONObject().apply {
                        put("type", "semantic_vad")
                        put("eagerness", config.vadEagerness)
                        put("create_response", true)
                        put("interrupt_response", true)
                    })
                    put("input_audio_noise_reduction", JSONObject().apply {
                        put("type", config.noiseReductionType)
                    })
                    if (config.instructions.isNotEmpty()) {
                        put("instructions", config.instructions)
                    }
                    if (config.tools.isNotEmpty()) {
                        put("tools", JSONArray().apply {
                            config.tools.forEach { tool ->
                                put(JSONObject().apply {
                                    put("type", "function")
                                    put("name", tool.name)
                                    put("description", tool.description)
                                    put("parameters", JSONObject(tool.parameters))
                                })
                            }
                        })
                    }
                })
            }
            return json.toString()
        }
    }

    data class ConversationItemCreate(val text: String, val role: String = "user") : ClientEvent() {
        override fun toJson(): String {
            return JSONObject().apply {
                put("type", "conversation.item.create")
                put("item", JSONObject().apply {
                    put("type", "message")
                    put("role", role)
                    put("content", JSONArray().apply {
                        put(JSONObject().apply {
                            put("type", "input_text")
                            put("text", text)
                        })
                    })
                })
            }.toString()
        }
    }

    data class FunctionCallOutput(val callId: String, val output: String) : ClientEvent() {
        override fun toJson(): String {
            return JSONObject().apply {
                put("type", "conversation.item.create")
                put("item", JSONObject().apply {
                    put("type", "function_call_output")
                    put("call_id", callId)
                    put("output", output)
                })
            }.toString()
        }
    }
}

// --- Server events (received from OpenAI via data channel) ---

sealed class ServerEvent {
    data class SessionCreated(val sessionId: String) : ServerEvent()
    data class SessionUpdated(val sessionId: String) : ServerEvent()
    data class AudioTranscriptDelta(val delta: String, val itemId: String) : ServerEvent()
    data class AudioTranscriptDone(val transcript: String, val itemId: String) : ServerEvent()
    data class InputAudioTranscriptionCompleted(val transcript: String, val itemId: String) : ServerEvent()
    data class SpeechStarted(val audioStartMs: Int) : ServerEvent()
    data class SpeechStopped(val audioEndMs: Int) : ServerEvent()
    data class OutputAudioStarted(val responseId: String) : ServerEvent()
    data class OutputAudioStopped(val responseId: String) : ServerEvent()
    data class ResponseCreated(val responseId: String) : ServerEvent()
    data class ResponseDone(val responseId: String, val failedMessage: String? = null) : ServerEvent()
    data class RateLimitsUpdated(val raw: String) : ServerEvent()
    data class ErrorEvent(val message: String, val code: String?) : ServerEvent()
    data class FunctionCallArgumentsDone(
        val callId: String,
        val name: String,
        val arguments: String,
        val itemId: String
    ) : ServerEvent()
    data class FunctionCallArgumentsDelta(
        val callId: String,
        val delta: String,
        val itemId: String
    ) : ServerEvent()
    data class Unknown(val type: String, val raw: String) : ServerEvent()

    companion object {
        fun parse(text: String): ServerEvent {
            val json = JSONObject(text)
            val type = json.optString("type", "")
            return when (type) {
                "session.created" -> SessionCreated(
                    sessionId = json.optJSONObject("session")?.optString("id") ?: ""
                )
                "session.updated" -> SessionUpdated(
                    sessionId = json.optJSONObject("session")?.optString("id") ?: ""
                )
                "response.audio_transcript.delta" -> AudioTranscriptDelta(
                    delta = json.optString("delta", ""),
                    itemId = json.optString("item_id", "")
                )
                "response.audio_transcript.done" -> AudioTranscriptDone(
                    transcript = json.optString("transcript", ""),
                    itemId = json.optString("item_id", "")
                )
                "conversation.item.input_audio_transcription.completed" -> InputAudioTranscriptionCompleted(
                    transcript = json.optString("transcript", ""),
                    itemId = json.optString("item_id", "")
                )
                "input_audio_buffer.speech_started" -> SpeechStarted(
                    audioStartMs = json.optInt("audio_start_ms", 0)
                )
                "input_audio_buffer.speech_stopped" -> SpeechStopped(
                    audioEndMs = json.optInt("audio_end_ms", 0)
                )
                "output_audio_buffer.started" -> OutputAudioStarted(
                    responseId = json.optString("response_id", "")
                )
                "output_audio_buffer.stopped" -> OutputAudioStopped(
                    responseId = json.optString("response_id", "")
                )
                "response.created" -> ResponseCreated(
                    responseId = json.optJSONObject("response")?.optString("id") ?: ""
                )
                "response.done" -> {
                    val resp = json.optJSONObject("response")
                    val status = resp?.optString("status", "")
                    val errorMsg = if (status == "failed") {
                        resp?.optJSONObject("status_details")
                            ?.optJSONObject("error")
                            ?.optString("message")
                    } else null
                    ResponseDone(
                        responseId = resp?.optString("id") ?: "",
                        failedMessage = errorMsg
                    )
                }
                "rate_limits.updated" -> RateLimitsUpdated(raw = text)
                "error" -> ErrorEvent(
                    message = json.optJSONObject("error")?.optString("message") ?: "Unknown error",
                    code = json.optJSONObject("error")?.optString("code")
                )
                "response.function_call_arguments.done" -> FunctionCallArgumentsDone(
                    callId = json.optString("call_id", ""),
                    name = json.optString("name", ""),
                    arguments = json.optString("arguments", ""),
                    itemId = json.optString("item_id", "")
                )
                "response.function_call_arguments.delta" -> FunctionCallArgumentsDelta(
                    callId = json.optString("call_id", ""),
                    delta = json.optString("delta", ""),
                    itemId = json.optString("item_id", "")
                )
                else -> Unknown(type = type, raw = text)
            }
        }
    }
}
