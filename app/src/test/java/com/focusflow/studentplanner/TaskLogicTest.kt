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

}
