
package com.focusflow.studentplanner

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class TimerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        android.util.Log.d(
    "FocusFlowTimer",
    "TimerReceiver triggered: ${intent.action}"
            android.util.Log.d(
    "FocusFlowTimer",
    "Background timer receiver is running"
)
)
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dataStore = context.dataStore
                val saved = dataStore.data.first()

                val remaining = saved[TIMER_REMAINING] ?: FOCUS_SECONDS
                val running = saved[TIMER_RUNNING] ?: false
                val end = saved[TIMER_END] ?: 0L
                val isBreak = saved[TIMER_BREAK] ?: false
                val sessions = saved[TIMER_SESSIONS] ?: 0
                val focus = saved[CUSTOM_FOCUS] ?: FOCUS_SECONDS
                val breakTime = saved[CUSTOM_BREAK] ?: BREAK_SECONDS

                when (intent.action) {

                    "TIMER_COMPLETE" -> {
                        if (!running || end == 0L ||
                            end > System.currentTimeMillis()) {
                            return@launch
                        }

                        val completedBreak = isBreak
                        val nextSessions =
                            if (!completedBreak) sessions + 1 else sessions

                        dataStore.edit {
                            it[TIMER_REMAINING] =
                                if (completedBreak) focus else breakTime
                            it[TIMER_RUNNING] = false
                            it[TIMER_END] = 0L
                            it[TIMER_SESSIONS] = nextSessions
                        }

                        showNotification(
                            context,
                            completedBreak
                        )
                    }

                    "START_NEXT" -> {
                        val nextIsBreak = intent.getBooleanExtra(
                            "next_is_break", false
                        )
                        val duration =
                            if (nextIsBreak) breakTime else focus
                        val newEnd = System.currentTimeMillis() +
                            duration * 1000L

                        dataStore.edit {
                            it[TIMER_BREAK] = nextIsBreak
                            it[TIMER_REMAINING] = duration
                            it[TIMER_END] = newEnd
                            it[TIMER_RUNNING] = true
                        }

                        scheduleAlarm(context, newEnd)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showNotification(
        context: Context,
        completedBreak: Boolean
    ) {
        val channelId = "focusflow_timer"
        val manager = context.getSystemService(
            Context.NOTIFICATION_SERVICE
        ) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Focus Timer",
                NotificationManager.IMPORTANCE_HIGH
            )
            manager.createNotificationChannel(channel)
        }

        val nextIsBreak = !completedBreak
        val nextName = if (nextIsBreak) "Start Break" else "Start Focus"

        val actionIntent = Intent(
            context, TimerReceiver::class.java
        ).apply {
            action = "START_NEXT"
            putExtra("next_is_break", nextIsBreak)
        }

        val actionPendingIntent = PendingIntent.getBroadcast(
            context,
            6001,
            actionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
        )

        val notification = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
        ) {
            Notification.Builder(context, channelId)
        } else {
            Notification.Builder(context)
                .setPriority(Notification.PRIORITY_HIGH)
        }
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(
                if (completedBreak) "Break Complete!" else "Focus Complete!"
            )
            .setContentText(
                if (completedBreak)
                    "Ready to focus again?"
                else
                    "Great work! Time for a break."
            )
            .addAction(
                android.R.drawable.ic_media_play,
                nextName,
                actionPendingIntent
            )
            .setAutoCancel(true)
            .build()

        manager.notify(6002, notification)
    }

    private fun scheduleAlarm(context: Context, endTime: Long) {
        val alarmManager = context.getSystemService(
            Context.ALARM_SERVICE
        ) as AlarmManager

        if (Build.VERSION.SDK_INT >= 31 &&
            !alarmManager.canScheduleExactAlarms()) {
            return
        }

        val alarmIntent = Intent(
            context, TimerReceiver::class.java
        ).apply {
            action = "TIMER_COMPLETE"
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            5001,
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
        )

        alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            endTime,
            pendingIntent
        )
    }
}
