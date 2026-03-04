package com.claudecompanion.app.ui.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.claudecompanion.app.ChatRequest
import com.claudecompanion.app.ui.screens.CategoryItem
import com.claudecompanion.app.ui.screens.EntryDetailScreen
import com.claudecompanion.app.ui.screens.ManagementScreen
import com.claudecompanion.app.ui.screens.OrbChatScreen
import com.claudecompanion.app.ui.screens.SphereScreen
import com.claudecompanion.app.viewmodel.ChatViewModel
import com.claudecompanion.app.viewmodel.SphereViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNavigation(
    chatRequest: ChatRequest = ChatRequest()
) {
    val activity = LocalContext.current as ComponentActivity
    val chatViewModel: ChatViewModel = viewModel(activity)
    val sphereViewModel: SphereViewModel = viewModel(activity)

    val rootSpheres by sphereViewModel.rootSpheres.collectAsState()

    var selectedTab by rememberSaveable { mutableStateOf("chat") }
    var detailItem by remember { mutableStateOf<CategoryItem?>(null) }

    // Menu state
    var menuExpanded by remember { mutableStateOf(false) }
    var showSpheres by remember { mutableStateOf(false) }
    val spheresSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    val validTab = if (selectedTab == "chat" || rootSpheres.any { it.id == selectedTab }) {
        selectedTab
    } else {
        "chat"
    }

    val openDetail: (CategoryItem) -> Unit = { item ->
        detailItem = item
        if (chatViewModel.isConnected) {
            val contextParts = item.details.entries.joinToString(", ") { "${it.key}: ${it.value}" }
            chatViewModel.injectContext("Viewing ${item.collection} entry: ${item.title} (id=${item.id}, collection=${item.collection}) — $contextParts")
        }
        selectedTab = "chat"
    }

    // Spheres bottom sheet
    if (showSpheres) {
        ModalBottomSheet(
            onDismissRequest = { showSpheres = false },
            sheetState = spheresSheetState
        ) {
            ManagementScreen(
                sphereViewModel = sphereViewModel,
                onSphereClick = { sphere ->
                    scope.launch { spheresSheetState.hide() }
                    showSpheres = false
                    if (chatViewModel.isConnected) {
                        chatViewModel.injectContext("Viewing sphere: ${sphere.name}")
                    }
                }
            )
        }
    }

    Scaffold(
        bottomBar = {
            Surface(
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    item(key = "chat") {
                        TabChip(
                            label = "Chat",
                            icon = Icons.AutoMirrored.Filled.Chat,
                            selected = validTab == "chat",
                            onClick = {
                                detailItem = null
                                selectedTab = "chat"
                            }
                        )
                    }

                    items(rootSpheres, key = { it.id }) { sphere ->
                        TabChip(
                            label = sphere.name,
                            icon = sphereIcon(sphere.name),
                            selected = validTab == sphere.id,
                            onClick = {
                                detailItem = null
                                selectedTab = sphere.id
                                sphereViewModel.selectSphere(sphere.id)
                            }
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            when {
                validTab == "chat" && detailItem != null -> {
                    EntryDetailScreen(
                        item = detailItem!!,
                        chatViewModel = chatViewModel,
                        onBack = { detailItem = null }
                    )
                }
                validTab == "chat" -> OrbChatScreen(
                    chatRequest = chatRequest,
                    viewModel = chatViewModel
                )
                else -> {
                    val sphere = rootSpheres.find { it.id == validTab }
                    if (sphere != null) {
                        SphereScreen(
                            sphere = sphere,
                            sphereViewModel = sphereViewModel,
                            onItemClick = { item -> openDetail(item) },
                            onDeleteTask = { id -> sphereViewModel.deleteTask(id) },
                            onDeleteSphere = { id -> sphereViewModel.deleteSphere(id) }
                        )
                    }
                }
            }

            // Menu icon — upper right, on all tabs
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            ) {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = "Menu",
                        tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Spheres") },
                        onClick = {
                            menuExpanded = false
                            showSpheres = true
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Settings") },
                        onClick = {
                            menuExpanded = false
                            // TODO: open settings
                        }
                    )
                }
            }
        }
    }
}

private fun sphereIcon(name: String): ImageVector = when (name.lowercase()) {
    "people" -> Icons.Default.People
    "health" -> Icons.Default.Favorite
    "work" -> Icons.Default.Work
    "ideas" -> Icons.Outlined.Lightbulb
    "projects" -> Icons.Default.Build
    "leisure" -> Icons.Default.Flight
    "assets" -> Icons.Default.AccountBalance
    else -> Icons.Outlined.Lightbulb
}

@Composable
private fun TabChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bgColor = if (selected) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surface
    val textColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = bgColor,
        modifier = Modifier
            .height(56.dp)
            .clickable { onClick() }
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = textColor
            )
        }
    }
}
