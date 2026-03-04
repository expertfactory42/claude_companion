package com.claudecompanion.app.data

import com.claudecompanion.app.data.model.Sphere
import com.claudecompanion.app.data.model.Task
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class SphereRepository {

    private val db = FirebaseFirestore.getInstance()

    private fun DocumentSnapshot.getInt(field: String): Int =
        getLong(field)?.toInt() ?: 0

    private fun DocumentSnapshot.getStringList(field: String): List<String> =
        (get(field) as? List<*>)?.mapNotNull { it as? String } ?: emptyList()

    @Suppress("UNCHECKED_CAST")
    private fun DocumentSnapshot.getStringMap(field: String): Map<String, Any?> =
        (get(field) as? Map<String, Any?>) ?: emptyMap()

    val spheres: Flow<List<Sphere>> = callbackFlow {
        val listener = db.collection("spheres")
            .orderBy("order")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                trySend(snapshot.documents.map { doc ->
                    Sphere(
                        id = doc.id,
                        name = doc.getString("name") ?: "",
                        goals = doc.getString("goals") ?: "",
                        parentId = doc.getString("parentId"),
                        type = doc.getString("type") ?: "sphere",
                        order = doc.getInt("order"),
                        personData = doc.getStringMap("personData"),
                        personFields = doc.getStringList("personFields"),
                        lastTouched = doc.getTimestamp("lastTouched")
                    )
                })
            }
        awaitClose { listener.remove() }
    }

    fun tasksForSphere(sphereId: String): Flow<List<Task>> = callbackFlow {
        val listener = db.collection("tasks")
            .whereEqualTo("sphereId", sphereId)
            .orderBy("lastTouched", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                trySend(snapshot.documents.map { doc -> doc.toTask() })
            }
        awaitClose { listener.remove() }
    }

    val allTasks: Flow<List<Task>> = callbackFlow {
        val listener = db.collection("tasks")
            .orderBy("lastTouched", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                trySend(snapshot.documents.map { doc -> doc.toTask() })
            }
        awaitClose { listener.remove() }
    }

    private fun DocumentSnapshot.toTask(): Task = Task(
        id = id,
        name = getString("name") ?: "",
        status = getString("status") ?: "todo",
        notes = getString("notes"),
        importance = getInt("importance"),
        urgency = getInt("urgency"),
        toDoDate = getString("toDoDate"),
        doneByDate = getString("doneByDate"),
        sphereId = getString("sphereId") ?: "",
        parentTaskId = getString("parentTaskId"),
        recurring = getBoolean("recurring") ?: false,
        recurrenceInterval = getString("recurrenceInterval"),
        lastTouched = getTimestamp("lastTouched")
    )

    suspend fun deleteTask(id: String) {
        db.collection("tasks").document(id).delete().await()
    }

    suspend fun updateTask(id: String, fields: Map<String, Any?>) {
        db.collection("tasks").document(id).update(fields).await()
    }

    suspend fun deleteSphere(id: String) {
        db.collection("spheres").document(id).delete().await()
    }

    suspend fun updateSphere(id: String, fields: Map<String, Any?>) {
        db.collection("spheres").document(id).update(fields).await()
    }
}
