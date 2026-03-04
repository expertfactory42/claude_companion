package com.claudecompanion.app.data.model

import com.google.firebase.Timestamp

data class Sphere(
    val id: String = "",
    val name: String = "",
    val goals: String = "",
    val parentId: String? = null,
    val type: String = "sphere", // "sphere" or "person"
    val order: Int = 0,
    val personData: Map<String, Any?> = emptyMap(),
    val personFields: List<String> = emptyList(),
    val lastTouched: Timestamp? = null
)

data class Task(
    val id: String = "",
    val name: String = "",
    val status: String = "todo", // "todo", "done", "abandoned"
    val notes: String? = null,
    val importance: Int = 0,
    val urgency: Int = 0,
    val toDoDate: String? = null,
    val doneByDate: String? = null,
    val sphereId: String = "",
    val parentTaskId: String? = null,
    val recurring: Boolean = false,
    val recurrenceInterval: String? = null, // "weekly", "monthly", "annually"
    val lastTouched: Timestamp? = null
)
