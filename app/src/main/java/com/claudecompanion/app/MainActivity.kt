package com.claudecompanion.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import com.claudecompanion.app.ui.navigation.AppNavigation
import com.claudecompanion.app.ui.navigation.Routes
import com.claudecompanion.app.ui.theme.ClaudeCompanionTheme

data class ChatRequest(
    val instructions: String? = null,
    val id: Long = System.currentTimeMillis()
)

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_NAVIGATE_TO_CHAT = "navigate_to_chat"
        const val EXTRA_INSTRUCTIONS = "instructions"
    }

    private var chatRequest by mutableStateOf(ChatRequest())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        chatRequest = ChatRequest(instructions = resolveInstructions(intent))

        setContent {
            ClaudeCompanionTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()

                    AppNavigation(
                        navController = navController,
                        startDestination = Routes.CHAT,
                        chatRequest = chatRequest
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        chatRequest = ChatRequest(
            instructions = resolveInstructions(intent)
        )
    }

    private fun resolveInstructions(intent: Intent?): String? {
        val explicit = intent?.getStringExtra(EXTRA_INSTRUCTIONS)
        if (!explicit.isNullOrEmpty()) return explicit

        val prefs = getSharedPreferences("fcm_prefs", MODE_PRIVATE)
        val pending = prefs.getString("pending_instructions", null)
        if (!pending.isNullOrEmpty()) {
            prefs.edit().remove("pending_instructions").apply()
            return pending
        }
        return null
    }
}
