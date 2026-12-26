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
}
