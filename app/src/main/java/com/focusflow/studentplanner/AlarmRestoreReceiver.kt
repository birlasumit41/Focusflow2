package com.focusflow.studentplanner

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray

/**
 * Android clears AlarmManager alarms after a reboot or app replacement.
 * Restore the persisted timer and task reminders so they remain dependable.
 */
class AlarmRestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val saved = context.dataStore.data.first()
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

                fun schedule(endTime: Long, pendingIntent: PendingIntent) {
                    if (endTime <= System.currentTimeMillis()) return
                    if (Build.VERSION.SDK_INT >= 31 && !alarmManager.canScheduleExactAlarms()) {
                        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endTime, pendingIntent)
                    } else {
                        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endTime, pendingIntent)
                    }
                }

                if (saved[TIMER_RUNNING] == true) {
                    val timerEnd = saved[TIMER_END] ?: 0L
                    if (timerEnd > 0L) {
                        val timerIntent = Intent(context, TimerReceiver::class.java).apply {
                            setAction("TIMER_COMPLETE")
                        }
                        val timerPending = PendingIntent.getBroadcast(
                            context,
                            5001,
                            timerIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        schedule(timerEnd, timerPending)
                    }
                }

                val tasksJson = saved[TASKS_KEY].orEmpty()
                val tasks = JSONArray(tasksJson)
                for (index in 0 until tasks.length()) {
                    val task = tasks.optJSONObject(index) ?: continue
                    val reminderAt = task.optLong("reminderAt", 0L)
                    val taskId = task.optLong("id", 0L)
                    val isDone = task.optBoolean("done", false)
                    if (!shouldRestoreTaskReminder(isDone, reminderAt, taskId, System.currentTimeMillis())) continue

                    val reminderIntent = Intent(context, ReminderReceiver::class.java).apply {
                        putExtra("task_title", task.optString("title", "Task Reminder"))
                    }
                    val reminderPending = PendingIntent.getBroadcast(
                        context,
                        taskId.hashCode(),
                        reminderIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    schedule(reminderAt, reminderPending)
                }
            } catch (error: Exception) {
                android.util.Log.e("FocusFlowAlarmRestore", "Could not restore alarms", error)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
