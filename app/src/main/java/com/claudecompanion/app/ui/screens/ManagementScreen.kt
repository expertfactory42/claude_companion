package com.claudecompanion.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.claudecompanion.app.data.model.Sphere
import com.claudecompanion.app.viewmodel.SphereViewModel

@Composable
fun ManagementScreen(
    sphereViewModel: SphereViewModel,
    onSphereClick: (Sphere) -> Unit
) {
    var selectedSphere by remember { mutableStateOf<Sphere?>(null) }

    if (selectedSphere != null) {
        SphereDetailScreen(
            sphere = selectedSphere!!,
            sphereViewModel = sphereViewModel,
            onBack = { selectedSphere = null }
        )
    } else {
        SphereListScreen(
            sphereViewModel = sphereViewModel,
            onSphereClick = { sphere -> selectedSphere = sphere }
        )
    }
}

@Composable
private fun SphereListScreen(
    sphereViewModel: SphereViewModel,
    onSphereClick: (Sphere) -> Unit
) {
    val allSpheres by sphereViewModel.allSpheres.collectAsState()
    val nonPersonSpheres = allSpheres.filter { it.type != "person" }

    val rootSpheres = nonPersonSpheres.filter { it.parentId == null }
    val orderedSpheres = buildList {
        for (root in rootSpheres) {
            add(root)
            val children = nonPersonSpheres.filter { it.parentId == root.id }
            addAll(children)
        }
    }

    var sphereToDelete by remember { mutableStateOf<Sphere?>(null) }

    sphereToDelete?.let { sphere ->
        AlertDialog(
            onDismissRequest = { sphereToDelete = null },
            title = { Text("Delete sphere?") },
            text = { Text("Are you sure you want to delete \"${sphere.name}\"? This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    sphereViewModel.deleteSphere(sphere.id)
                    sphereToDelete = null
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { sphereToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(orderedSpheres, key = { it.id }) { sphere ->
            val isChild = sphere.parentId != null
            var menuExpanded by remember { mutableStateOf(false) }

            Row(
                modifier = Modifier
                    .padding(start = if (isChild) 32.dp else 0.dp)
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant,
                        RoundedCornerShape(12.dp)
                    )
                    .clickable { onSphereClick(sphere) }
                    .padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = sphere.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isChild) FontWeight.Normal else FontWeight.Bold,
                    color = if (isChild) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        else MaterialTheme.colorScheme.onSurface
                )
                if (sphere.goals.isNotEmpty()) {
                    Text(
                        text = sphere.goals,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 12.dp)
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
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
                                onSphereClick(sphere)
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
                                // sphereToDelete = sphere
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SphereDetailScreen(
    sphere: Sphere,
    sphereViewModel: SphereViewModel,
    onBack: () -> Unit
) {
    val allSpheres by sphereViewModel.allSpheres.collectAsState()
    // Use live data instead of stale parameter
    val liveSphere = allSpheres.find { it.id == sphere.id } ?: sphere
    val subSpheres = allSpheres.filter { it.parentId == liveSphere.id && it.type != "person" }

    var editing by remember { mutableStateOf(false) }
    var editName by remember(liveSphere.name) { mutableStateOf(liveSphere.name) }
    var editGoals by remember(liveSphere.goals) { mutableStateOf(liveSphere.goals) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 16.dp)
    ) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Default.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = if (editing) "Edit Sphere" else liveSphere.name,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f)
            )
            if (!editing) {
                IconButton(onClick = { editing = true }) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            // Sphere properties
            if (editing) {
                Text(
                    text = "Name",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                OutlinedTextField(
                    value = editName,
                    onValueChange = { editName = it },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                )

                Text(
                    text = "Goals",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                OutlinedTextField(
                    value = editGoals,
                    onValueChange = { editGoals = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    minLines = 3
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = {
                        editName = liveSphere.name
                        editGoals = liveSphere.goals
                        editing = false
                    }) {
                        Text("Cancel")
                    }
                    Button(onClick = {
                        val fields = mutableMapOf<String, Any?>()
                        if (editName != liveSphere.name) fields["name"] = editName
                        if (editGoals != liveSphere.goals) fields["goals"] = editGoals
                        if (fields.isNotEmpty()) {
                            sphereViewModel.updateSphere(liveSphere.id, fields)
                        }
                        editing = false
                    }) {
                        Text("Save")
                    }
                }
            } else {
                // Read-only view
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(12.dp)
                        )
                        .padding(16.dp)
                ) {
                    Text(
                        text = "Name",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = liveSphere.name,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    Text(
                        text = "Goals",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = liveSphere.goals.ifEmpty { "—" },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    Text(
                        text = "Type",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = liveSphere.type.replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            // Subspheres section
            if (subSpheres.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "SubSpheres",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                subSpheres.forEach { sub ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(12.dp)
                            )
                            .padding(12.dp)
                    ) {
                        Text(
                            text = sub.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (sub.goals.isNotEmpty()) {
                            Text(
                                text = sub.goals,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
