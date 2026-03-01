package com.claudecompanion.app.fcm

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.claudecompanion.app.ClaudeCompanionApp
import com.claudecompanion.app.MainActivity
import com.claudecompanion.app.R

object NotificationHelper {

    private const val MESSAGE_NOTIFICATION_ID = 2001

    fun buildMessageNotification(
        context: Context,
        title: String = "Claude Companion",
        body: String = "You have a new message"
    ): Pair<Int, Notification> {
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_NAVIGATE_TO_CHAT, true)
        }

        val tapPendingIntent = PendingIntent.getActivity(
            context,
            MESSAGE_NOTIFICATION_ID,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, ClaudeCompanionApp.MESSAGE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(tapPendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        return MESSAGE_NOTIFICATION_ID to notification
    }

    fun cancelMessageNotification(context: Context) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                as android.app.NotificationManager
        notificationManager.cancel(MESSAGE_NOTIFICATION_ID)
    }
}
