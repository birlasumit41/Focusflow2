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

    @Test fun focusTimerAcceptsOneToFiveHoursOnly() {
        assertEquals(true, isValidFocusDurationMinutes(1L))
        assertEquals(true, isValidFocusDurationMinutes(25L))
        assertEquals(true, isValidFocusDurationMinutes(300L))
        assertEquals(false, isValidFocusDurationMinutes(null))
        assertEquals(false, isValidFocusDurationMinutes(0L))
        assertEquals(false, isValidFocusDurationMinutes(301L))
    }

    @Test fun breakTimerAcceptsOneToSixtyMinutesOnly() {
        assertEquals(true, isValidBreakDurationMinutes(1L))
        assertEquals(true, isValidBreakDurationMinutes(5L))
        assertEquals(true, isValidBreakDurationMinutes(60L))
        assertEquals(false, isValidBreakDurationMinutes(null))
        assertEquals(false, isValidBreakDurationMinutes(0L))
        assertEquals(false, isValidBreakDurationMinutes(61L))
    }

}
