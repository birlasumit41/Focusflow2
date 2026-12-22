
package com.focusflow.studentplanner

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.app.AlarmManager
import android.app.PendingIntent
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

class TimerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dataStore = context.dataStore
                val alarmManager = context.getSystemService(
                    Context.ALARM_SERVICE
                ) as AlarmManager

                val saved = dataStore.data.first()

                val remaining = saved[TIMER_REMAINING] ?: 1500L
                val running = saved[TIMER_RUNNING] ?: false
                val end = saved[TIMER_END] ?: 0L
                val isBreak = saved[TIMER_BREAK] ?: false
                val sessions = saved[TIMER_SESSIONS] ?: 0
                val focus = saved[CUSTOM_FOCUS] ?: FOCUS_SECONDS
                val breakTime = saved[CUSTOM_BREAK] ?: BREAK_SECONDS

                when (intent.action) {

                    "TIMER_PAUSE" -> {
                        val left = if (running && end > 0L) {
                            ((end - System.currentTimeMillis() + 999) / 1000)
                                .coerceAtLeast(0L)
                        } else remaining

                        dataStore.edit {
                            it[TIMER_REMAINING] = left
                            it[TIMER_RUNNING] = false
                            it[TIMER_END] = 0L
                        }
                    }

                    "TIMER_RESUME" -> {
                        if (!running && remaining > 0L) {
                            val newEnd = System.currentTimeMillis() +
                                remaining * 1000L

                            dataStore.edit {
                                it[TIMER_END] = newEnd
                                it[TIMER_RUNNING] = true
                            }
                        }
                    }

                    "TIMER_RESET" -> {
                        val duration = if (isBreak) breakTime else focus

                        dataStore.edit {
                            it[TIMER_REMAINING] = duration
                            it[TIMER_RUNNING] = false
                            it[TIMER_END] = 0L
                        }
                    }

                    "TIMER_COMPLETE" -> {
                        val nextSessions = if (!isBreak) sessions + 1 else sessions
                        val duration = if (isBreak) breakTime else focus

                        dataStore.edit {
                            it[TIMER_REMAINING] = duration
                            it[TIMER_RUNNING] = false
                            it[TIMER_END] = 0L
                            it[TIMER_SESSIONS] = nextSessions
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
