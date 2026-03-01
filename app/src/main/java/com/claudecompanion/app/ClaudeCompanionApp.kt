package com.claudecompanion.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.util.Log
import com.google.firebase.messaging.FirebaseMessaging

class ClaudeCompanionApp : Application() {

    companion object {
        const val MESSAGE_CHANNEL_ID = "message_channel"
        const val ACTIVE_CHAT_CHANNEL_ID = "active_chat_channel"

        // Legacy channel IDs to clean up (immutable settings baked into device)
        private val LEGACY_CHANNEL_IDS = listOf("incoming_chat_channel")
    }

    override fun onCreate() {
        super.onCreate()
        cleanupLegacyChannels()
        createNotificationChannels()
        logFcmToken()
    }

    private fun logFcmToken() {
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (task.isSuccessful) {
                Log.d("FCM_TOKEN", "FCM Token: ${task.result}")
            } else {
                Log.e("FCM_TOKEN", "Failed to get FCM token", task.exception)
            }
        }
    }

    /**
     * Delete old notification channels whose settings (vibration, sound) are
     * baked into the device and can't be changed programmatically.
     */
    private fun cleanupLegacyChannels() {
        val notificationManager = getSystemService(NotificationManager::class.java)
        for (channelId in LEGACY_CHANNEL_IDS) {
            notificationManager.deleteNotificationChannel(channelId)
        }
    }

    private fun createNotificationChannels() {
        val notificationManager = getSystemService(NotificationManager::class.java)

        val messageChannel = NotificationChannel(
            MESSAGE_CHANNEL_ID,
            getString(R.string.message_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifications for incoming messages from Claude"
        }

        val activeChannel = NotificationChannel(
            ACTIVE_CHAT_CHANNEL_ID,
            getString(R.string.active_chat_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Notification shown during active audio chat"
        }

        notificationManager.createNotificationChannel(messageChannel)
        notificationManager.createNotificationChannel(activeChannel)
    }
}
