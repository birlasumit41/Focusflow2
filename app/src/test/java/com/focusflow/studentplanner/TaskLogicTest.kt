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
    }
}
