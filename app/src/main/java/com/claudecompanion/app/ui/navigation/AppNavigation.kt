package com.claudecompanion.app.ui.navigation

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.claudecompanion.app.ChatRequest
import com.claudecompanion.app.ui.screens.ChatScreen
import com.claudecompanion.app.ui.screens.HomeScreen

object Routes {
    const val HOME = "home"
    const val CHAT = "chat"
}

@Composable
fun AppNavigation(
    navController: NavHostController,
    startDestination: String = Routes.HOME,
    chatRequest: ChatRequest = ChatRequest()
) {
    val activity = LocalContext.current as? Activity

    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                onStartChat = {
                    navController.navigate(Routes.CHAT)
                }
            )
        }
        composable(Routes.CHAT) {
            ChatScreen(
                chatRequest = chatRequest,
                onEndChat = {
                    activity?.finishAffinity()
                }
            )
        }
    }
}
