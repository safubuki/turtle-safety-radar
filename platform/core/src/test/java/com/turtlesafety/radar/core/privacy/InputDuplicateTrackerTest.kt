package com.turtlesafety.radar.core.privacy

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InputDuplicateTrackerTest {
    @Test
    fun `same text in another app within two seconds is evaluated independently`() {
        val tracker = InputDuplicateTracker()
        assertTrue(tracker.shouldEvaluate("app.first", "NG", 0L))
        assertFalse(tracker.shouldEvaluate("app.first", "NG", 2_000L))
        assertTrue(tracker.shouldEvaluate("app.second", "NG", 2_000L))
    }

    @Test
    fun `same input is evaluated again after suppression interval`() {
        val tracker = InputDuplicateTracker()
        assertTrue(tracker.shouldEvaluate("app", "NG", 0L))
        assertFalse(tracker.shouldEvaluate("app", "NG", 4_999L))
        assertTrue(tracker.shouldEvaluate("app", "NG", 5_000L))
    }

    @Test
    fun `short term memory is bounded and can be cleared`() {
        val tracker = InputDuplicateTracker(maxEntries = 2)
        assertTrue(tracker.shouldEvaluate("a", "one", 0L))
        assertTrue(tracker.shouldEvaluate("b", "two", 1L))
        assertTrue(tracker.shouldEvaluate("c", "three", 2L))
        assertTrue(tracker.shouldEvaluate("a", "one", 3L))
        tracker.clear()
        assertTrue(tracker.shouldEvaluate("a", "one", 4L))
    }
}
