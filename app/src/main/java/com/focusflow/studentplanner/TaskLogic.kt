package com.focusflow.studentplanner

/** Keeps task priority ordering consistent across screens and saved task values. */
internal fun priorityRank(priority: String): Int = when (priority.trim().lowercase(java.util.Locale.ROOT)) {
    "high" -> 0
    "medium" -> 1
    "low" -> 2
    else -> 2
}
