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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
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
import com.claudecompanion.app.ChatRequest
import com.claudecompanion.app.R
import com.claudecompanion.app.realtime.ConnectionState
import com.claudecompanion.app.ui.components.VoiceOrb
import com.claudecompanion.app.ui.theme.Error
import com.claudecompanion.app.ui.theme.Primary
import com.claudecompanion.app.ui.theme.Success
import com.claudecompanion.app.viewmodel.ChatViewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun OrbChatScreen(
    chatRequest: ChatRequest,
    viewModel: ChatViewModel
) {
    val uiState by viewModel.uiState.collectAsState()
    val micPermission = rememberPermissionState(android.Manifest.permission.RECORD_AUDIO)

    LaunchedEffect(micPermission.status.isGranted) {
        if (!micPermission.status.isGranted) {
            micPermission.launchPermissionRequest()
        }
    }

    LaunchedEffect(chatRequest.id) {
        if (micPermission.status.isGranted) {
            if (viewModel.isConnected) {
                chatRequest.instructions?.let { viewModel.injectContext(it) }
            } else {
                viewModel.startChat(chatRequest.instructions)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    VoiceOrb(
                        isUserSpeaking = uiState.isUserSpeaking,
                        isAiSpeaking = uiState.isAiSpeaking,
                        isConnected = uiState.connectionState == ConnectionState.CONNECTED
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    val statusText = when {
                        uiState.filingStatus != null -> uiState.filingStatus!!
                        uiState.isUserSpeaking -> "Listening..."
                        uiState.isAiSpeaking -> "Speaking..."
                        uiState.connectionState == ConnectionState.CONNECTING -> "Connecting..."
                        uiState.connectionState == ConnectionState.CONNECTED -> "Connected"
                        uiState.connectionState == ConnectionState.ERROR -> "Connection error"
                        else -> ""
                    }

                    if (statusText.isNotEmpty()) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = when {
                                uiState.filingStatus != null -> Primary
                                uiState.isUserSpeaking -> Primary
                                uiState.isAiSpeaking -> MaterialTheme.colorScheme.secondary
                                else -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                            }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 32.dp, start = 32.dp, end = 32.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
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

                val stateActive = uiState.connectionState == ConnectionState.CONNECTED ||
                    uiState.connectionState == ConnectionState.CONNECTING
                var buttonActive by remember { mutableStateOf(stateActive) }
                // Sync local override back when ViewModel state catches up
                LaunchedEffect(stateActive) { buttonActive = stateActive }

                FloatingActionButton(
                    onClick = {
                        buttonActive = !buttonActive
                        if (stateActive) viewModel.disconnect()
                        else viewModel.restartChat()
                    },
                    containerColor = if (buttonActive) Error else Success,
                    shape = CircleShape,
                    modifier = Modifier.size(64.dp)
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
}
