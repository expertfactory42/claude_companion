package com.claudecompanion.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.claudecompanion.app.ChatRequest
import com.claudecompanion.app.R
import com.claudecompanion.app.realtime.ConnectionState
import com.claudecompanion.app.ui.components.AudioWaveformIndicator
import com.claudecompanion.app.ui.components.ConnectionStatusBar
import com.claudecompanion.app.ui.theme.Error
import com.claudecompanion.app.ui.theme.Primary
import com.claudecompanion.app.ui.theme.Secondary
import com.claudecompanion.app.viewmodel.ChatViewModel
import com.claudecompanion.app.viewmodel.Speaker
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun ChatScreen(
    onEndChat: () -> Unit,
    chatRequest: ChatRequest = ChatRequest(),
    viewModel: ChatViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val micPermission = rememberPermissionState(android.Manifest.permission.RECORD_AUDIO)
    val listState = rememberLazyListState()

    // Request mic permission and start chat; restart on new chatRequest
    LaunchedEffect(micPermission.status.isGranted) {
        if (!micPermission.status.isGranted) {
            micPermission.launchPermissionRequest()
        }
    }

    LaunchedEffect(chatRequest.id) {
        if (micPermission.status.isGranted) {
            viewModel.restartChat(chatRequest.instructions)
        }
    }

    // End chat when AI calls end_chat function
    LaunchedEffect(Unit) {
        viewModel.endChatEvent.collect {
            onEndChat()
        }
    }

    // Auto-scroll to bottom on new transcript entries
    LaunchedEffect(uiState.transcript.size) {
        if (uiState.transcript.isNotEmpty()) {
            listState.animateScrollToItem(uiState.transcript.size - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Connection status bar
        ConnectionStatusBar(connectionState = uiState.connectionState)

        // Transcript area
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(uiState.transcript) { entry ->
                TranscriptBubble(entry.speaker, entry.text)
            }

            // Show streaming assistant text
            if (uiState.currentAssistantText.isNotEmpty()) {
                item {
                    TranscriptBubble(Speaker.ASSISTANT, uiState.currentAssistantText)
                }
            }
        }

        // Waveform and status area
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when {
                uiState.isProcessingFunctionCall -> {
                    Text(
                        text = "Saving data…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Secondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AudioWaveformIndicator(
                        isActive = true,
                        audioLevel = 0.3f,
                        color = Secondary
                    )
                }
                uiState.isAiSpeaking -> {
                    Text(
                        text = "AI is speaking…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Secondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AudioWaveformIndicator(
                        isActive = true,
                        audioLevel = 0.5f,
                        color = Secondary
                    )
                }
                uiState.isUserSpeaking -> {
                    Text(
                        text = "Listening…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Primary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AudioWaveformIndicator(
                        isActive = true,
                        audioLevel = uiState.audioLevel,
                        color = Primary
                    )
                }
                uiState.connectionState == ConnectionState.CONNECTED -> {
                    Text(
                        text = "Speak to start…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AudioWaveformIndicator(
                        isActive = false,
                        audioLevel = 0f,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }

        // Control buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 32.dp, start = 16.dp, end = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Mute button
            IconButton(
                onClick = { viewModel.toggleMute() },
                modifier = Modifier
                    .size(56.dp)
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

            // Speaker toggle button
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = { viewModel.toggleSpeaker() },
                    modifier = Modifier
                        .size(56.dp)
                        .background(
                            color = if (uiState.isSpeakerOn) Primary.copy(alpha = 0.3f)
                            else MaterialTheme.colorScheme.surfaceVariant,
                            shape = CircleShape
                        )
                ) {
                    Icon(
                        imageVector = if (uiState.isSpeakerOn) Icons.Default.VolumeUp
                        else Icons.Default.VolumeOff,
                        contentDescription = if (uiState.isSpeakerOn) "Switch to earpiece"
                        else "Switch to speaker",
                        tint = if (uiState.isSpeakerOn) Primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = if (uiState.isSpeakerOn) "Speaker" else "Earpiece",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                )
            }

            // End chat button
            FloatingActionButton(
                onClick = {
                    viewModel.endChat()
                    onEndChat()
                },
                containerColor = Error,
                shape = CircleShape,
                modifier = Modifier.size(64.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CallEnd,
                    contentDescription = stringResource(R.string.end_chat),
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}

@Composable
private fun TranscriptBubble(speaker: Speaker, text: String) {
    val isUser = speaker == Speaker.USER

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .background(
                    color = if (isUser) Primary.copy(alpha = 0.2f)
                    else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isUser) 16.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 16.dp
                    )
                )
                .padding(12.dp)
        ) {
            Text(
                text = if (isUser) "You" else "AI",
                style = MaterialTheme.typography.labelLarge,
                color = if (isUser) Primary else Secondary
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
