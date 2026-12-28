# FocusFlow2 Gemini Code Review Bundle

Source snapshot fetched from birlasumit41/Focusflow2, branch main.
Review the supplied source only. Do not assume unprovided files or claim tests were run.

## app/src/main/java/com/focusflow/studentplanner/TaskLogic.kt

```kotlin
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

```

## app/src/test/java/com/focusflow/studentplanner/TaskLogicTest.kt

```kotlin
package com.focusflow.studentplanner

import org.junit.Assert.assertEquals
import org.junit.Test

class TaskLogicTest {
    @Test fun priorityOrderIsHighThenMediumThenLow() {
        assertEquals(0, priorityRank("High"))
        assertEquals(1, priorityRank("Medium"))
        assertEquals(2, priorityRank("Low"))
    }

    @Test fun priorityValuesAreCaseInsensitive() {
        assertEquals(0, priorityRank("HIGH"))
        assertEquals(1, priorityRank("medium"))
        assertEquals(2, priorityRank("low"))
    }

    @Test fun priorityValuesIgnoreSurroundingWhitespace() {
        assertEquals(0, priorityRank(" High "))
        assertEquals(1, priorityRank(" Medium"))
        assertEquals(2, priorityRank("Low "))
    }

    @Test fun unknownPriorityFallsBackToLowestRank() {
        assertEquals(2, priorityRank("Other"))
        assertEquals(2, priorityRank(""))
        assertEquals(2, priorityRank("   "))
    }

    @Test fun sortingUsesPriorityAndPreservesOrderWithinSamePriority() {
        val tasks = listOf(
            FocusTask(1L, "First medium", "Medium", false),
            FocusTask(2L, "Low task", "Low", false),
            FocusTask(3L, "First high", "High", false),
            FocusTask(4L, "Second medium", "Medium", false),
            FocusTask(5L, "Second high", "High", false)
        )

        assertEquals(
            listOf(3L, 5L, 1L, 4L, 2L),
            sortTasksByPriority(tasks).map { it.id }
        )
    }
    @Test fun overdueRequiresAnUnfinishedTaskAndPastReminder() {
        val now = 1_000_000L
        assertEquals(true, isTaskOverdue(FocusTask(1L, "Past", "High", false, now - 1L), now))
        assertEquals(false, isTaskOverdue(FocusTask(2L, "Due now", "High", false, now), now))
        assertEquals(false, isTaskOverdue(FocusTask(3L, "Future", "High", false, now + 1L), now))
        assertEquals(false, isTaskOverdue(FocusTask(4L, "Completed", "High", true, now - 1L), now))
        assertEquals(false, isTaskOverdue(FocusTask(5L, "No reminder", "High", false, null), now))
    }


    @Test fun emptyTaskListRemainsEmptyAfterSorting() {
        assertEquals(emptyList<FocusTask>(), sortTasksByPriority(emptyList()))
    }

    @Test fun singleTaskRemainsUnchangedAfterSorting() {
        val task = FocusTask(10L, "Only task", "Medium", false)
        assertEquals(listOf(task), sortTasksByPriority(listOf(task)))
    }

    @Test fun equalPriorityTasksKeepTheirOriginalOrder() {
        val tasks = listOf(
            FocusTask(1L, "First", "High", false),
            FocusTask(2L, "Second", " high ", false),
            FocusTask(3L, "Third", "HIGH", false)
        )
        assertEquals(listOf(1L, 2L, 3L), sortTasksByPriority(tasks).map { it.id })
    }

    @Test fun unknownPriorityIsSortedAfterKnownPriorities() {
        val tasks = listOf(
            FocusTask(1L, "Unknown", "Urgent", false),
            FocusTask(2L, "Low", "Low", false),
            FocusTask(3L, "High", "High", false)
        )
        assertEquals(listOf(3L, 1L, 2L), sortTasksByPriority(tasks).map { it.id })
    }

    @Test fun taskIsNotOverdueAtTheExactReminderTime() {
        val now = 5_000L
        assertEquals(false, isTaskOverdue(FocusTask(1L, "Due now", "Medium", false, now), now))
    }

    @Test fun taskWithoutReminderIsNeverOverdueEvenWhenTimeIsPositive() {
        assertEquals(false, isTaskOverdue(FocusTask(1L, "No reminder", "Low", false, null), 99_999L))
    }

    @Test fun unsupportedLanguageFallsBackToEnglish() {
        assertEquals("English", normalizeAppLanguage(null))
        assertEquals("English", normalizeAppLanguage("French"))
        assertEquals("English", normalizeAppLanguage(""))
    }

    @Test fun supportedHindiLanguageIsPreserved() {
        assertEquals("हिंदी", normalizeAppLanguage("हिंदी"))
    }

    @Test fun dailySessionGoalDefaultsAndClampsToSupportedRange() {
        assertEquals(4, normalizeDailySessionGoal(null))
        assertEquals(1, normalizeDailySessionGoal(0))
        assertEquals(1, normalizeDailySessionGoal(-10))
        assertEquals(20, normalizeDailySessionGoal(25))
        assertEquals(8, normalizeDailySessionGoal(8))
    }

    @Test fun taskSearchTrimsWhitespaceAndIgnoresCase() {
        assertEquals("focus flow", normalizeTaskSearch("  FOCUS   FLOW  "))
        assertEquals("", normalizeTaskSearch("   "))
    }

    @Test fun taskTitleNormalizationTrimsCollapsesWhitespaceAndLimitsLength() {
        assertEquals("Plan weekly review", normalizeTaskTitle("  Plan   weekly  review  "))
        assertEquals(80, normalizeTaskTitle("x".repeat(100)).length)
        assertEquals("", normalizeTaskTitle("   "))
    }

    @Test fun duplicateTaskDetectionIgnoresCaseAndExtraWhitespace() {
        val tasks = listOf(FocusTask(1L, "Plan weekly review", "High", false))
        assertEquals(true, hasDuplicateTaskTitle(tasks, "  PLAN   WEEKLY REVIEW "))
        assertEquals(false, hasDuplicateTaskTitle(tasks, "Plan next week"))
        assertEquals(false, hasDuplicateTaskTitle(tasks, "plan weekly review", excludingTaskId = 1L))
    }

    @Test fun savedTaskPriorityFallsBackToMediumForUnsupportedValues() {
        assertEquals("High", normalizeTaskPriority(" high "))
        assertEquals("Low", normalizeTaskPriority("LOW"))
        assertEquals("Medium", normalizeTaskPriority("urgent"))
        assertEquals("Medium", normalizeTaskPriority(null))
    }

    @Test fun reminderMustBeStrictlyInTheFuture() {
        assertEquals(true, isFutureReminder(1_001L, 1_000L))
        assertEquals(false, isFutureReminder(1_000L, 1_000L))
        assertEquals(false, isFutureReminder(999L, 1_000L))
    }


    @Test fun localizedUiTextUsesHindiOnlyWhenHindiIsSelected() {
        assertEquals("सेटिंग्स", localizedUiText("हिंदी", "Settings", "सेटिंग्स"))
        assertEquals("Settings", localizedUiText("English", "Settings", "सेटिंग्स"))
        assertEquals("Settings", localizedUiText("French", "Settings", "सेटिंग्स"))
    }
    @Test fun priorityLabelsTranslateWithoutChangingStoredValues() {
        assertEquals("उच्च", localizedPriorityLabel("High", "हिंदी"))
        assertEquals("मध्यम", localizedPriorityLabel("Medium", "हिंदी"))
        assertEquals("कम", localizedPriorityLabel("Low", "हिंदी"))
        assertEquals("High", localizedPriorityLabel("High", "English"))
        assertEquals("मध्यम", localizedPriorityLabel("urgent", "हिंदी"))
    }
}

```

## app/src/main/AndroidManifest.xml

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
    <uses-permission android:name="android.permission.VIBRATE" />
    <uses-permission android:name="android.permission.SCHEDULE_EXACT_ALARM" />
    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
    <application
        android:icon="@mipmap/ic_launcher"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:allowBackup="true"
        android:label="FocusFlow"
        android:supportsRtl="true"
        android:theme="@android:style/Theme.Material.Light.NoActionBar">

        <activity
            android:name=".MainActivity"
            android:exported="true">

            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>

        </activity>
        <receiver
            android:name=".ReminderReceiver"
            android:enabled="true"
            android:exported="false" />
        <receiver
            android:name=".TimerReceiver"
            android:enabled="true"
            android:exported="false" />
        <receiver
            android:name=".AlarmRestoreReceiver"
            android:enabled="true"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.BOOT_COMPLETED" />
                <action android:name="android.intent.action.MY_PACKAGE_REPLACED" />
            </intent-filter>
        </receiver>

    </application>
</manifest>

```

## app/build.gradle.kts

```kotlin

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}


android {
    namespace = "com.focusflow.studentplanner"
    compileSdk = 35
    
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
    

    defaultConfig {
        applicationId = "com.focusflow.studentplanner"
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildFeatures {
        compose = true
    }

}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}

```

## Review request

Review for correctness, edge cases, Android 15 / target SDK 35 compatibility, notification and exact-alarm permission risks, manifest security, Gradle dependency/build configuration, and test coverage. Distinguish confirmed bugs from possible risks. Give severity, file/line, reasoning, and a minimal suggested fix. Do not modify files. If additional context is required (for example FocusTask model, receiver implementations, or root Gradle/version catalog), list the exact paths needed.