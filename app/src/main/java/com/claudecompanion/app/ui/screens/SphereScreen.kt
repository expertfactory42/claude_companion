package com.claudecompanion.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.claudecompanion.app.data.model.Sphere
import com.claudecompanion.app.viewmodel.SphereViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SphereScreen(
    sphere: Sphere,
    sphereViewModel: SphereViewModel,
    onItemClick: (CategoryItem) -> Unit,
    onDeleteTask: (String) -> Unit,
    onDeleteSphere: (String) -> Unit
) {
    val tasks by sphereViewModel.currentSphereTasks.collectAsState()
    val allSpheres by sphereViewModel.allSpheres.collectAsState()
    val subSpheres = allSpheres.filter { it.parentId == sphere.id }
    val isPeopleSphere = sphere.name.equals("People", ignoreCase = true)
    val people = if (isPeopleSphere) subSpheres.filter { it.type == "person" } else emptyList()
    val nonPersonSubSpheres = if (isPeopleSphere) subSpheres.filter { it.type != "person" } else subSpheres

    var searchQuery by remember { mutableStateOf("") }

    val filteredTasks = if (searchQuery.isBlank()) tasks
    else tasks.filter {
        it.name.contains(searchQuery, ignoreCase = true) ||
            (it.notes ?: "").contains(searchQuery, ignoreCase = true)
    }

    val filteredSubSpheres = if (searchQuery.isBlank()) nonPersonSubSpheres
    else nonPersonSubSpheres.filter { it.name.contains(searchQuery, ignoreCase = true) }

    val filteredPeople = if (searchQuery.isBlank()) people
    else people.filter { it.name.contains(searchQuery, ignoreCase = true) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Search box — start padding avoids hamburger menu overlay
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search ${sphere.name}...") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 56.dp, top = 8.dp, bottom = 8.dp)
        )

        // Subsphere chips (non-person)
        if (filteredSubSpheres.isNotEmpty()) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filteredSubSpheres.forEach { sub ->
                    SuggestionChip(
                        onClick = { onItemClick(sub.toCategoryItem()) },
                        label = { Text(sub.name) }
                    )
                }
            }
        }

        // Goals
        if (sphere.goals.isNotEmpty() && searchQuery.isBlank()) {
            Text(
                text = sphere.goals,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        if (isPeopleSphere) {
            // Split layout: tasks top, people bottom
            // Tasks panel
            Text(
                text = "Tasks",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            Box(modifier = Modifier.weight(1f)) {
                CategoryListScreen(
                    items = filteredTasks.map { it.toCategoryItem(tasks) },
                    emptyMessage = if (searchQuery.isBlank()) "No tasks" else "No results",
                    onItemClick = onItemClick,
                    onEditItem = onItemClick,
                    onDeleteItem = { item -> onDeleteTask(item.id) }
                )
            }

            // People panel
            Text(
                text = "People",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            Box(modifier = Modifier.weight(1f)) {
                PeopleList(
                    people = filteredPeople,
                    onItemClick = { onItemClick(it.toCategoryItem()) },
                    onDeletePerson = { onDeleteSphere(it.id) }
                )
            }
        } else {
            // Normal sphere: just tasks
            CategoryListScreen(
                items = filteredTasks.map { it.toCategoryItem(tasks) },
                emptyMessage = if (searchQuery.isBlank()) "No tasks yet. Tell the AI what you need to do."
                    else "No results",
                onItemClick = onItemClick,
                onEditItem = onItemClick,
                onDeleteItem = { item -> onDeleteTask(item.id) }
            )
        }
    }
}

@Composable
private fun PeopleList(
    people: List<Sphere>,
    onItemClick: (Sphere) -> Unit,
    onDeletePerson: (Sphere) -> Unit
) {
    var personToDelete by remember { mutableStateOf<Sphere?>(null) }

    personToDelete?.let { person ->
        AlertDialog(
            onDismissRequest = { personToDelete = null },
            title = { Text("Delete person?") },
            text = { Text("Are you sure you want to delete \"${person.name}\"? This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeletePerson(person)
                    personToDelete = null
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { personToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (people.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No people yet. Tell the AI about someone.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(people, key = { it.id }) { person ->
                var menuExpanded by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { onItemClick(person) }
                        .padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = person.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val notes = person.personData["notes"] as? String
                        if (!notes.isNullOrEmpty()) {
                            Text(
                                text = notes,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                maxLines = 1,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More options",
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Edit") },
                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onItemClick(person)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    personToDelete = person
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun com.claudecompanion.app.data.model.Task.toCategoryItem(
    allTasks: List<com.claudecompanion.app.data.model.Task>
): CategoryItem = CategoryItem(
    id = id,
    collection = "tasks",
    title = if (parentTaskId != null) {
        val parent = allTasks.find { it.id == parentTaskId }
        "${parent?.name ?: "?"}: $name"
    } else name,
    subtitle = buildString {
        if (status != "todo") append("[$status] ")
        if (recurring && recurrenceInterval != null) append("[$recurrenceInterval] ")
        if (!notes.isNullOrEmpty()) append(notes)
    }.trim(),
    importance = importance,
    urgency = urgency,
    details = buildMap {
        put("Status", status)
        if (recurring && recurrenceInterval != null) put("Recurrence", recurrenceInterval.replaceFirstChar { it.uppercase() })
        if (!notes.isNullOrEmpty()) put("Notes", notes)
        if (!toDoDate.isNullOrEmpty()) put("To Do Date", toDoDate)
        if (!doneByDate.isNullOrEmpty()) put("Done By", doneByDate)
    }
)

private fun Sphere.toCategoryItem(): CategoryItem = CategoryItem(
    id = id,
    collection = "spheres",
    title = name,
    subtitle = if (type == "person") {
        (personData["notes"] as? String) ?: ""
    } else goals,
    details = if (type == "person") {
        buildMap {
            val pd = personData
            val firstName = pd["firstName"] as? String ?: ""
            val lastName = pd["lastName"] as? String ?: ""
            if (firstName.isNotEmpty() || lastName.isNotEmpty()) put("Name", "$firstName $lastName".trim())
            (pd["birthday"] as? String)?.let { if (it.isNotEmpty()) put("Birthday", it) }
            (pd["address"] as? String)?.let { if (it.isNotEmpty()) put("Address", it) }
            (pd["notes"] as? String)?.let { if (it.isNotEmpty()) put("Notes", it) }
            for ((key, value) in pd) {
                if (key !in listOf("firstName", "lastName", "birthday", "address", "notes", "relationships", "followUps") && value != null) {
                    put(key.replaceFirstChar { it.uppercase() }, value.toString())
                }
            }
        }
    } else {
        buildMap {
            if (goals.isNotEmpty()) put("Goals", goals)
        }
    }
)
