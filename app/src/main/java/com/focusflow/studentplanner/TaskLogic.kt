package com.focusflow.studentplanner

/** Keeps task priority ordering consistent across screens. */
internal fun priorityRank(priority: String): Int = when (priority) {
    "High" -> 0
    "Medium" -> 1
    else -> 2
}
