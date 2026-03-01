package com.claudecompanion.app.fcm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.PowerManager
import android.util.Log
import com.claudecompanion.app.ClaudeCompanionApp
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class ChatFCMService : FirebaseMessagingService() {

    companion object {
        private const val TAG = "ChatFCMService"
        private const val ACTION_INCOMING_CHAT = "incoming_chat"
        private const val WAKE_LOCK_TAG = "ClaudeCompanion:FCMWakeLock"
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "New FCM token: $token")
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        Log.d(TAG, "FCM message received: ${message.data}")

        val action = message.data["action"]
        if (action == ACTION_INCOMING_CHAT) {
            val instructions = message.data["instructions"] ?: ""
            handleIncomingChat(instructions)
        }
    }

    private fun handleIncomingChat(instructions: String) {
        // Acquire a partial wake lock to keep CPU alive while we process
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            WAKE_LOCK_TAG
        )
        wakeLock.acquire(10_000L)

        try {
            // Save instructions synchronously (commit, not apply) to prevent data loss
            if (instructions.isNotEmpty()) {
                val saved = getSharedPreferences("fcm_prefs", Context.MODE_PRIVATE)
                    .edit()
                    .putString("pending_instructions", instructions)
                    .commit()
                Log.d(TAG, "Instructions saved to prefs: $saved")
            }

            // Ensure notification channel exists (in case app data was cleared)
            ensureNotificationChannel()

            // Post a simple message notification that opens MainActivity on tap
            val (notificationId, notification) = NotificationHelper.buildMessageNotification(this)
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager
            notificationManager.notify(notificationId, notification)
            Log.d(TAG, "Message notification posted")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to handle incoming chat", e)
        } finally {
            if (wakeLock.isHeld) {
                wakeLock.release()
            }
        }
    }

    /**
     * Defensive: ensure the message channel exists even if it wasn't created
     * by ClaudeCompanionApp.onCreate (e.g., after data clear or direct boot).
     */
    private fun ensureNotificationChannel() {
        val notificationManager = getSystemService(NotificationManager::class.java)
        if (notificationManager.getNotificationChannel(ClaudeCompanionApp.MESSAGE_CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                ClaudeCompanionApp.MESSAGE_CHANNEL_ID,
                "Messages",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications for incoming messages from Claude"
            }
            notificationManager.createNotificationChannel(channel)
            Log.d(TAG, "Created message notification channel from service")
        }
    }
}
