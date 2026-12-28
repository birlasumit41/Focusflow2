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

/** Accept only supported app languages and safely fall back to English. */
internal fun normalizeAppLanguage(language: String?): String =
    if (language == "हिंदी") "हिंदी" else "English"

/** Keep the saved daily session target inside the supported 1–20 range. */
internal fun normalizeDailySessionGoal(goal: Int?): Int =
    (goal ?: 4).coerceIn(1, 20)

/** Normalize task search consistently regardless of device locale. */
internal fun normalizeTaskSearch(query: String): String =
    query.trim().replace(Regex("\\s+"), " ").lowercase(java.util.Locale.ROOT)


/** Trims task titles, collapses repeated whitespace, and enforces the UI's 80-character limit. */
internal fun normalizeTaskTitle(title: String): String =
    title.trim().replace(Regex("\\s+"), " ").take(80)

/** Treats title duplicates consistently across case and extra whitespace. */
internal fun hasDuplicateTaskTitle(
    tasks: List<FocusTask>,
    title: String,
    excludingTaskId: Long? = null
): Boolean {
    val normalized = normalizeTaskTitle(title).lowercase(java.util.Locale.ROOT)
    if (normalized.isEmpty()) return false
    return tasks.any { task ->
        task.id != excludingTaskId &&
            normalizeTaskTitle(task.title).lowercase(java.util.Locale.ROOT) == normalized
    }
}

/** Only supported priorities are retained; unexpected saved values become Medium. */
internal fun normalizeTaskPriority(priority: String?): String = when (
    priority?.trim()?.lowercase(java.util.Locale.ROOT)
) {
    "high" -> "High"
    "low" -> "Low"
    else -> "Medium"
}

/** Reminder pickers should only accept a time strictly later than the current time. */
internal fun isFutureReminder(reminderMillis: Long, nowMillis: Long): Boolean =
    reminderMillis > nowMillis

/** Selects a stable English or Hindi UI label from the saved app language. */
internal fun localizedUiText(language: String, english: String, hindi: String): String =
    if (normalizeAppLanguage(language) == "हिंदी") hindi else english

/** Shows translated priority labels without changing the stored English priority values. */
internal fun localizedPriorityLabel(priority: String, language: String): String {
    val normalized = normalizeTaskPriority(priority)
    if (normalizeAppLanguage(language) != "हिंदी") return normalized
    return when (normalized) {
        "High" -> "उच्च"
        "Low" -> "कम"
        else -> "मध्यम"
    }
}


/** Focus timer accepts 1–300 minutes (up to five hours). */
internal fun isValidFocusDurationMinutes(minutes: Long?): Boolean =
    minutes != null && minutes in 1L..300L

/** Break timer accepts 1–60 minutes. */
internal fun isValidBreakDurationMinutes(minutes: Long?): Boolean =
    minutes != null && minutes in 1L..60L
