package com.focusflow.studentplanner

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val channelId = "focusflow_reminders"
        val manager = context.getSystemService(
            Context.NOTIFICATION_SERVICE
        ) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Task Reminders",
                NotificationManager.IMPORTANCE_HIGH
            )
            manager.createNotificationChannel(channel)
        }

        val title = intent.getStringExtra("task_title") ?: "Task Reminder"
        
        android.util.Log.d("FocusFlow", "ReminderReceiver triggered!")
android.widget.Toast.makeText(
    context,
    "Reminder Receiver Triggered!",
    android.widget.Toast.LENGTH_LONG
).show()

        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, channelId)
        } else {
            Notification.Builder(context)
                .setPriority(Notification.PRIORITY_HIGH)
        }
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("FocusFlow Reminder")
            .setContentText(title)
            .setAutoCancel(true)
            .build()
            
            android.util.Log.d("FocusFlow", "Notification sent to manager")

        manager.notify(
            (System.currentTimeMillis() % Int.MAX_VALUE).toInt(),
            notification
        )
    }
}
