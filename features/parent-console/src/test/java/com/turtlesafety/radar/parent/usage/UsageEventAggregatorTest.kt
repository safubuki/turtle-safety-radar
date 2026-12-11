package com.turtlesafety.radar.parent.usage

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageEventAggregatorTest {
    @Test
    fun `finished foreground session is counted`() {
        val result = aggregate(foreground(100), background(400))
        assertEquals(mapOf(APP to 300L), result.foregroundMillis)
        assertFalse(result.historyIncomplete)
    }

    @Test
    fun `ongoing session is counted until query end`() {
        assertEquals(mapOf(APP to 800L), aggregate(foreground(200)).foregroundMillis)
    }

    @Test
    fun `session crossing midnight is clipped to today`() {
        val result = UsageEventAggregator.aggregate(
            listOf(foreground(50), background(250)), startMillis = 100,
            endMillis = 300, supportsMultiResume = false,
        )
        assertEquals(mapOf(APP to 150L), result.foregroundMillis)
    }

    @Test
    fun `ongoing session crossing midnight starts at midnight`() {
        val result = UsageEventAggregator.aggregate(
            listOf(foreground(50)), startMillis = 100,
            endMillis = 300, supportsMultiResume = false,
        )
        assertEquals(mapOf(APP to 200L), result.foregroundMillis)
    }

    @Test
    fun `previous day finished sessions do not leak into today`() {
        val result = UsageEventAggregator.aggregate(
            listOf(foreground(10), background(80), foreground(150), background(250)),
            startMillis = 100, endMillis = 300, supportsMultiResume = false,
        )
        assertEquals(mapOf(APP to 100L), result.foregroundMillis)
    }

    @Test
    fun `screen off excludes off time even without a pause`() {
        val result = aggregate(
            foreground(100), device(200, UsageEventType.SCREEN_OFF),
            device(700, UsageEventType.SCREEN_ON), background(900),
        )
        assertEquals(mapOf(APP to 300L), result.foregroundMillis)
    }

    @Test
    fun `ongoing screen off session is not counted until now`() {
        assertEquals(
            mapOf(APP to 100L),
            aggregate(foreground(100), device(200, UsageEventType.SCREEN_OFF)).foregroundMillis,
        )
    }

    @Test
    fun `pause during screen off prevents reopening on screen on`() {
        val result = aggregate(
            foreground(100), device(200, UsageEventType.SCREEN_OFF), background(300),
            device(700, UsageEventType.SCREEN_ON),
        )
        assertEquals(mapOf(APP to 100L), result.foregroundMillis)
    }

    @Test
    fun `screen on with keyguard still shown excludes locked time`() {
        val result = aggregate(
            foreground(100), device(200, UsageEventType.SCREEN_OFF),
            device(200, UsageEventType.LOCKED), device(600, UsageEventType.SCREEN_ON),
            device(800, UsageEventType.UNLOCKED), background(900),
        )
        assertEquals(mapOf(APP to 200L), result.foregroundMillis)
    }

    @Test
    fun `duplicate foreground and background do not reset or double count`() {
        val result = aggregate(foreground(100), foreground(150), background(500), background(550))
        assertEquals(mapOf(APP to 400L), result.foregroundMillis)
        assertFalse(result.historyIncomplete)
    }

    @Test
    fun `overlapping activities in one package count the union once`() {
        val result = aggregate(
            foreground(100, activity = "First"), foreground(200, activity = "Second"),
            background(300, activity = "First"), background(500, activity = "Second"),
        )
        assertEquals(mapOf(APP to 400L), result.foregroundMillis)
    }

    @Test
    fun `late stop of previous activity does not close current activity`() {
        val result = aggregate(
            foreground(100, activity = "First"), background(200, activity = "First"),
            foreground(200, activity = "Second"),
            AppUsageEvent(250, UsageEventType.STOPPED, APP, "First"),
            background(500, activity = "Second"),
        )
        assertEquals(mapOf(APP to 400L), result.foregroundMillis)
    }

    @Test
    fun `android 8 app transition closes previous app when pause is missing`() {
        val result = aggregate(foreground(100), foreground(300, packageName = OTHER),
            background(500, packageName = OTHER))
        assertEquals(mapOf(APP to 200L, OTHER to 200L), result.foregroundMillis)
    }

    @Test
    fun `android 10 multi resume counts separate packages independently`() {
        val result = UsageEventAggregator.aggregate(
            listOf(foreground(100), foreground(300, packageName = OTHER),
                background(500, packageName = OTHER), background(700)),
            startMillis = 0, endMillis = 1_000, supportsMultiResume = true,
        )
        assertEquals(mapOf(APP to 600L, OTHER to 200L), result.foregroundMillis)
    }

    @Test
    fun `stop without pause ends the matching activity`() {
        val result = aggregate(foreground(100), AppUsageEvent(400, UsageEventType.STOPPED, APP, CLASS))
        assertEquals(mapOf(APP to 300L), result.foregroundMillis)
    }

    @Test
    fun `missing foreground does not invent duration and reports incomplete history`() {
        val result = aggregate(background(400))
        assertTrue(result.foregroundMillis.isEmpty())
        assertTrue(result.historyIncomplete)
    }

    @Test
    fun `orphan before today does not mark today incomplete`() {
        val result = UsageEventAggregator.aggregate(
            listOf(background(50), foreground(150), background(250)),
            startMillis = 100, endMillis = 300, supportsMultiResume = false,
        )
        assertEquals(mapOf(APP to 100L), result.foregroundMillis)
        assertFalse(result.historyIncomplete)
    }

    @Test
    fun `shutdown closes usage and startup does not restore it`() {
        val result = aggregate(
            foreground(100), device(200, UsageEventType.SHUTDOWN),
            device(800, UsageEventType.STARTUP), foreground(900),
        )
        assertEquals(mapOf(APP to 200L), result.foregroundMillis)
    }

    @Test
    fun `startup without shutdown discards unknown open interval`() {
        val result = aggregate(foreground(100), device(800, UsageEventType.STARTUP), foreground(900))
        assertEquals(mapOf(APP to 100L), result.foregroundMillis)
        assertTrue(result.historyIncomplete)
    }

    @Test
    fun `foreground events between shutdown and startup cannot inflate ongoing usage`() {
        val result = aggregate(
            foreground(100), device(200, UsageEventType.SHUTDOWN), foreground(300),
            device(800, UsageEventType.STARTUP),
        )
        assertEquals(mapOf(APP to 100L), result.foregroundMillis)
    }

    @Test
    fun `missing class name still allows package level closure`() {
        val result = aggregate(foreground(100), AppUsageEvent(400, UsageEventType.BACKGROUND, APP))
        assertEquals(mapOf(APP to 300L), result.foregroundMillis)
        assertFalse(result.historyIncomplete)
    }

    @Test
    fun `foreground without class name matches a later named background`() {
        val result = aggregate(AppUsageEvent(100, UsageEventType.FOREGROUND, APP), background(400))
        assertEquals(mapOf(APP to 300L), result.foregroundMillis)
        assertFalse(result.historyIncomplete)
    }

    @Test
    fun `events are sorted and future events are excluded`() {
        val result = aggregate(background(300), foreground(100), foreground(1_100))
        assertEquals(mapOf(APP to 200L), result.foregroundMillis)
    }

    @Test
    fun `zero length range creates no usage`() {
        val result = UsageEventAggregator.aggregate(
            listOf(foreground(100)), startMillis = 100, endMillis = 100,
            supportsMultiResume = false,
        )
        assertTrue(result.foregroundMillis.isEmpty())
    }

    @Test
    fun `local midnight uses device timezone`() {
        val now = Instant.parse("2026-09-30T16:20:00Z").toEpochMilli()
        val expected = Instant.parse("2026-09-30T15:00:00Z").toEpochMilli()
        assertEquals(expected, startOfLocalDay(now, ZoneId.of("Asia/Tokyo")))
    }

    @Test
    fun `local midnight respects daylight saving days rather than fixed 24 hours`() {
        val now = Instant.parse("2026-03-08T20:00:00Z").toEpochMilli()
        val expected = Instant.parse("2026-03-08T05:00:00Z").toEpochMilli()
        assertEquals(expected, startOfLocalDay(now, ZoneId.of("America/New_York")))
    }

    private fun aggregate(vararg events: AppUsageEvent) = UsageEventAggregator.aggregate(
        events.toList(), startMillis = 0, endMillis = 1_000, supportsMultiResume = false,
    )

    private fun foreground(timestamp: Long, packageName: String = APP, activity: String = CLASS) =
        AppUsageEvent(timestamp, UsageEventType.FOREGROUND, packageName, activity)

    private fun background(timestamp: Long, packageName: String = APP, activity: String = CLASS) =
        AppUsageEvent(timestamp, UsageEventType.BACKGROUND, packageName, activity)

    private fun device(timestamp: Long, type: UsageEventType) = AppUsageEvent(timestamp, type)

    private companion object {
        const val APP = "com.example.app"
        const val OTHER = "com.example.other"
        const val CLASS = "MainActivity"
    }
}
