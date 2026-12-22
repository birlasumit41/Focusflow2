package com.focusflow.studentplanner

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class TimerReceiver : BroadcastReceiver() {

    override fun onReceive(
        context: Context,
        intent: Intent
    ) {
        when (intent.action) {
            "TIMER_COMPLETE" -> {
                android.util.Log.d(
                    "FocusFlow",
                    "Timer completed!"
                )
            }

            "TIMER_PAUSE" -> {
                android.util.Log.d(
                    "FocusFlow",
                    "Timer paused!"
                )
            }

            "TIMER_RESUME" -> {
                android.util.Log.d(
                    "FocusFlow",
                    "Timer resumed!"
                )
            }

            "TIMER_RESET" -> {
                android.util.Log.d(
                    "FocusFlow",
                    "Timer reset!"
                )
            }
        }
    }
}
