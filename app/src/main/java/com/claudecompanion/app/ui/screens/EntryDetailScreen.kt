package com.claudecompanion.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.claudecompanion.app.R
import com.claudecompanion.app.realtime.ConnectionState
import com.claudecompanion.app.ui.components.VoiceOrb
import com.claudecompanion.app.ui.theme.Error
import com.claudecompanion.app.ui.theme.Primary
import com.claudecompanion.app.ui.theme.Success
import com.claudecompanion.app.viewmodel.ChatViewModel

@Composable
fun EntryDetailScreen(
    item: CategoryItem,
    chatViewModel: ChatViewModel,
    onBack: () -> Unit
) {
    val uiState by chatViewModel.uiState.collectAsState()

    // Start chat with context if not already connected
    LaunchedEffect(item.id) {
        if (!chatViewModel.isConnected) {
            val contextParts = item.details.entries.joinToString(", ") { "${it.key}: ${it.value}" }
            chatViewModel.startChat("CONTEXT: Viewing ${item.collection} entry: ${item.title} (id=${item.id}, collection=${item.collection}) — $contextParts")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top bar with back button and title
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
                text = item.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Entry details card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .background(
                    MaterialTheme.colorScheme.surfaceVariant,
                    RoundedCornerShape(12.dp)
                )
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            item.details.forEach { (label, value) ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }

            if (item.importance > 0 || item.urgency > 0) {
                Row {
                    if (item.importance > 0) {
                        Text(
                            text = "Importance: ${item.importance}/5",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                    }
                    if (item.urgency > 0) {
                        Text(
                            text = "Urgency: ${item.urgency}/5",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        // Orb + status
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            VoiceOrb(
                isUserSpeaking = uiState.isUserSpeaking,
                isAiSpeaking = uiState.isAiSpeaking,
                isConnected = uiState.connectionState == ConnectionState.CONNECTED,
                size = 140.dp
            )

            Spacer(modifier = Modifier.height(16.dp))

            val statusText = when {
                uiState.filingStatus != null -> uiState.filingStatus!!
                uiState.isUserSpeaking -> "Listening..."
                uiState.isAiSpeaking -> "Speaking..."
                uiState.connectionState == ConnectionState.CONNECTED -> "Connected"
                else -> ""
            }

            if (statusText.isNotEmpty()) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = when {
                        uiState.filingStatus != null -> Primary
                        uiState.isUserSpeaking -> Primary
                        uiState.isAiSpeaking -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                    }
                )
            }
        }

        // Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 96.dp, start = 32.dp, end = 32.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { chatViewModel.toggleMute() },
                modifier = Modifier
                    .size(48.dp)
                    .background(
                        color = if (uiState.isMuted) Error.copy(alpha = 0.2f)
                        else MaterialTheme.colorScheme.surfaceVariant,
                        shape = CircleShape
                    )
            ) {
                Icon(
                    imageVector = if (uiState.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                    contentDescription = if (uiState.isMuted) stringResource(R.string.unmute)
                    else stringResource(R.string.mute),
                    tint = if (uiState.isMuted) Error else MaterialTheme.colorScheme.onSurface
                )
            }

            val stateActive = uiState.connectionState == ConnectionState.CONNECTED ||
                uiState.connectionState == ConnectionState.CONNECTING
            var buttonActive by remember { mutableStateOf(stateActive) }
            LaunchedEffect(stateActive) { buttonActive = stateActive }

            FloatingActionButton(
                onClick = {
                    buttonActive = !buttonActive
                    if (stateActive) chatViewModel.disconnect()
                    else {
                        val contextParts = item.details.entries.joinToString(", ") { "${it.key}: ${it.value}" }
                        chatViewModel.restartChat("CONTEXT: Viewing ${item.collection} entry: ${item.title} (id=${item.id}, collection=${item.collection}) — $contextParts")
                    }
                },
                containerColor = if (buttonActive) Error else Success,
                shape = CircleShape,
                modifier = Modifier.size(56.dp)
            ) {
                Icon(
                    imageVector = if (buttonActive) Icons.Default.CallEnd else Icons.Default.Call,
                    contentDescription = if (buttonActive) stringResource(R.string.end_chat) else "Start chat",
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}
