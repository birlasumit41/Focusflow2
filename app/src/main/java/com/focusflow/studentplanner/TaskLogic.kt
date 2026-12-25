package com.focusflow.studentplanner

/** Keeps task priority ordering consistent across screens and saved task values. */
internal fun priorityRank(priority: String): Int = when (priority.trim().lowercase(java.util.Locale.ROOT)) {
    "high" -> 0
    "medium" -> 1
    "low" -> 2
    else -> 2
}

/** Sorts by priority while preserving the original order of tasks with equal priority. */
internal fun sortTasksByPriority(tasks: List<FocusTask>): List<FocusTask> =
    tasks.withIndex()
        .sortedWith(
            compareBy<IndexedValue<FocusTask>> { priorityRank(it.value.priority) }
                .thenBy { it.index }
        )
        .map { it.value }

/** Returns true only for an unfinished task whose reminder time has passed. */
internal fun isTaskOverdue(task: FocusTask, nowMillis: Long): Boolean =
    !task.done && task.reminderAt?.let { it < nowMillis } == true
