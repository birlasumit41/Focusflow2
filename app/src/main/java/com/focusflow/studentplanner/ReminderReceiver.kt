package com.focusflow.studentplanner

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val saved = context.dataStore.data.first()
                val hindi = normalizeAppLanguage(saved[APP_LANGUAGE]) == "हिंदी"
                val channelId = "focusflow_reminders"
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    manager.createNotificationChannel(
                        NotificationChannel(
                            channelId,
                            if (hindi) "कार्य रिमाइंडर" else "Task Reminders",
                            NotificationManager.IMPORTANCE_HIGH
                        )
                    )
                }
                val taskTitle = intent.getStringExtra("task_title")
                    ?: if (hindi) "कार्य रिमाइंडर" else "Task Reminder"
                val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Notification.Builder(context, channelId)
                } else {
                    Notification.Builder(context).setPriority(Notification.PRIORITY_HIGH)
                }
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle(if (hindi) "FocusFlow रिमाइंडर" else "FocusFlow Reminder")
                    .setContentText(taskTitle)
                    .setAutoCancel(true)
                    .build()
                manager.notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notification)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
