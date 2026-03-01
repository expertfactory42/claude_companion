package com.claudecompanion.app.realtime

data class RealtimeToolDefinition(
    val name: String,
    val description: String,
    val parameters: Map<String, Any>
)

data class RealtimeSessionConfig(
    val voice: String = "alloy",
    val instructions: String = "You are a helpful AI assistant. Be concise and conversational.",
    val model: String = "gpt-4o-realtime-preview-2024-12-17",
    val noiseReductionType: String = "far_field",
    val vadEagerness: String = "medium",
    val tools: List<RealtimeToolDefinition> = emptyList()
)
