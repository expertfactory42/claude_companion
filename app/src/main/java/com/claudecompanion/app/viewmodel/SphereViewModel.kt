package com.claudecompanion.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.claudecompanion.app.data.SphereRepository
import com.claudecompanion.app.data.model.Sphere
import com.claudecompanion.app.data.model.Task
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class SphereViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SphereRepository()

    private val _allSpheres = MutableStateFlow<List<Sphere>>(emptyList())
    val allSpheres: StateFlow<List<Sphere>> = _allSpheres.asStateFlow()

    val rootSpheres: StateFlow<List<Sphere>> = _allSpheres
        .map { spheres -> spheres.filter { it.parentId == null } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val people: StateFlow<List<Sphere>> = _allSpheres
        .map { spheres -> spheres.filter { it.type == "person" } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _selectedSphereId = MutableStateFlow<String?>(null)
    val selectedSphereId: StateFlow<String?> = _selectedSphereId.asStateFlow()

    val currentSphereTasks: StateFlow<List<Task>> = _selectedSphereId
        .flatMapLatest { id ->
            if (id != null) repository.tasksForSphere(id) else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _allTasks = MutableStateFlow<List<Task>>(emptyList())
    val allTasks: StateFlow<List<Task>> = _allTasks.asStateFlow()

    init {
        viewModelScope.launch { repository.spheres.collect { _allSpheres.value = it } }
        viewModelScope.launch { repository.allTasks.collect { _allTasks.value = it } }
    }

    fun selectSphere(sphereId: String?) {
        _selectedSphereId.value = sphereId
    }

    fun subSpheresOf(parentId: String): List<Sphere> =
        _allSpheres.value.filter { it.parentId == parentId }

    fun deleteTask(id: String) {
        viewModelScope.launch { repository.deleteTask(id) }
    }

    fun deleteSphere(id: String) {
        viewModelScope.launch { repository.deleteSphere(id) }
    }

    fun updateTask(id: String, fields: Map<String, Any?>) {
        viewModelScope.launch { repository.updateTask(id, fields) }
    }

    fun updateSphere(id: String, fields: Map<String, Any?>) {
        viewModelScope.launch { repository.updateSphere(id, fields) }
    }
}
