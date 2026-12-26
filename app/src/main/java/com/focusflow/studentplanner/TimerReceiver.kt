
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
)
        android.util.Log.d(
    "FocusFlowTimer",
    "Background timer receiver is running"
)
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dataStore = context.dataStore
                val saved = dataStore.data.first()

                val focus = saved[CUSTOM_FOCUS] ?: FOCUS_SECONDS
                val breakTime = saved[CUSTOM_BREAK] ?: BREAK_SECONDS

                when (intent.action) {

                    "TIMER_COMPLETE" -> {
                        var completedBreak: Boolean? = null
                        val now = System.currentTimeMillis()

                        // The transaction guard prevents the foreground timer and alarm
                        // from counting the same focus session twice.
                        dataStore.edit { preferences ->
                            val currentEnd = preferences[TIMER_END] ?: 0L
                            if (
                                preferences[TIMER_RUNNING] == true &&
                                currentEnd > 0L &&
                                currentEnd <= now
                            ) {
                                val wasBreak = preferences[TIMER_BREAK] ?: false
                                val nextFocus = preferences[CUSTOM_FOCUS] ?: FOCUS_SECONDS
                                val nextBreak = preferences[CUSTOM_BREAK] ?: BREAK_SECONDS

                                completedBreak = wasBreak
                                if (!wasBreak) {
                                    preferences[TIMER_SESSIONS] =
                                        (preferences[TIMER_SESSIONS] ?: 0) + 1
                                }
                                preferences[TIMER_REMAINING] =
                                    if (wasBreak) nextFocus else nextBreak
                                preferences[TIMER_RUNNING] = false
                                preferences[TIMER_END] = 0L
                            }
                        }

                        completedBreak?.let { showNotification(context, it, normalizeAppLanguage(saved[APP_LANGUAGE])) }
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
            } catch (error: Exception) {
                android.util.Log.e("FocusFlowReceiver", "Background notification task failed", error)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showNotification(
        context: Context,
        completedBreak: Boolean,
        language: String
    ) {
        val hindi = language == "हिंदी"
        val channelId = "focusflow_timer"
        val manager = context.getSystemService(
            Context.NOTIFICATION_SERVICE
        ) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                if (hindi) "फोकस टाइमर" else "Focus Timer",
                NotificationManager.IMPORTANCE_HIGH
            )
            manager.createNotificationChannel(channel)
        }

        val nextIsBreak = !completedBreak
        val nextName = if (hindi) { if (nextIsBreak) "ब्रेक शुरू करें" else "फोकस शुरू करें" } else { if (nextIsBreak) "Start Break" else "Start Focus" }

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

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            context,
            6002,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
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
                if (hindi) { if (completedBreak) "ब्रेक पूरा हुआ!" else "फोकस पूरा हुआ!" } else { if (completedBreak) "Break Complete!" else "Focus Complete!" }
            )
            .setContentText(
                if (hindi) {
                    if (completedBreak) "फिर से फोकस करने के लिए तैयार?" else "बहुत अच्छा! अब थोड़ा ब्रेक लें।"
                } else {
                    if (completedBreak) "Ready to focus again?" else "Great work! Time for a break."
                }
            )
            .addAction(
                android.R.drawable.ic_media_play,
                nextName,
                actionPendingIntent
            )
            .setContentIntent(openAppPendingIntent)
            .setAutoCancel(true)
            .build()

        manager.notify(6002, notification)
    }

    private fun scheduleAlarm(context: Context, endTime: Long) {
        val alarmManager = context.getSystemService(
            Context.ALARM_SERVICE
        ) as AlarmManager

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

        if (Build.VERSION.SDK_INT >= 31 &&
            !alarmManager.canScheduleExactAlarms()) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                endTime,
                pendingIntent
            )
        } else {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                endTime,
                pendingIntent
            )
        }
    }
}
