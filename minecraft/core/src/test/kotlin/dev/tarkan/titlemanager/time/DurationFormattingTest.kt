package dev.tarkan.titlemanager.time

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DurationFormattingTest {
    @Test
    fun `clock presets show the same interval in hours or total seconds`() {
        val duration = TitleManagerDuration.seconds(5425)
        assertEquals("01:30:25", DurationFormatter.CLOCK.formatElapsed(duration))
        assertEquals("1:30:25", DurationFormatter.SHORT_CLOCK.formatElapsed(duration))
        assertEquals("5425", DurationFormatter.SECONDS.formatElapsed(duration))
    }

    @Test
    fun `patterns roll larger units into the first displayed size and preserve quoted text`() {
        val duration = TitleManagerDuration.parse("1h5m9s")
        for ((pattern, expected) in mapOf(
            "HH:mm:ss" to "01:05:09",
            "H:mm:ss" to "1:05:09",
            "mm:ss" to "65:09",
            "ss" to "3909",
            "H'h' m'm' s's'" to "1h 5m 9s",
            "'It''s 's's'" to "It's 3909s",
        )) {
            assertEquals(expected, DurationFormatter.pattern(pattern).formatElapsed(duration), pattern)
        }
        val remaining = DurationFormatter.pattern("H'h · 'm'm · 's's remaining'")
        assertEquals("1h · 30m · 25s remaining", remaining.formatElapsed(TitleManagerDuration.seconds(5425)))
    }

    @Test
    fun `invalid patterns explain which part to correct when creating a formatter`() {
        for ((pattern, hint) in mapOf("HH:mm 'left" to "quote", "ssX" to "X", "'soon'" to "unit")) {
            val error = assertFailsWith<IllegalArgumentException>(pattern) { DurationFormatter.pattern(pattern) }
            assertContains(error.message.orEmpty(), hint)
        }
    }

    @Test
    fun `rounding at the smallest requested unit carries across minutes without changing time`() {
        val duration = TitleManagerDuration.parse("1.2s")
        val seconds = DurationFormatter.SECONDS
        assertEquals("2", seconds.formatRemaining(duration))
        assertEquals("1", seconds.formatElapsed(duration))
        assertEquals("1", seconds.formatRemaining(duration, DurationFormatter.Rounding.DOWN))
        assertEquals("2", seconds.formatElapsed(duration, DurationFormatter.Rounding.UP))
        val nearMinute = TitleManagerDuration.milliseconds(59_999)
        assertEquals("00:01:00", DurationFormatter.CLOCK.formatRemaining(nearMinute))
        assertEquals("00:00:59", DurationFormatter.CLOCK.formatElapsed(nearMinute))
        assertEquals("00:01:00", DurationFormatter.CLOCK.formatRemaining(TitleManagerDuration.minutes(1)))
        assertEquals(59_999L, nearMinute.quantity)
        val minutes = DurationFormatter.pattern("H:mm")
        assertEquals("1:00", minutes.formatRemaining(TitleManagerDuration.parse("59m1s")))
        assertEquals("0:59", minutes.formatElapsed(TitleManagerDuration.parse("59m1s")))
        assertEquals("9223372036854776", seconds.formatRemaining(TitleManagerDuration.milliseconds(Long.MAX_VALUE)))
    }

    @Test
    fun `tick displays use nominal speed or raw counts without converting the underlying clock`() {
        val duration = TitleManagerDuration.parse("100t")
        assertEquals("00:00:05", DurationFormatter.CLOCK.formatRemaining(duration))
        assertEquals("100t", DurationFormatter.RAW_TICKS.formatRemaining(duration))
        assertEquals("1", DurationFormatter.SECONDS.formatRemaining(TitleManagerDuration.ticks(1)))
        assertEquals("0", DurationFormatter.SECONDS.formatElapsed(TitleManagerDuration.ticks(1)))
        assertEquals("461168601842738791", DurationFormatter.SECONDS.formatRemaining(TitleManagerDuration.ticks(Long.MAX_VALUE)))
        val error = assertFailsWith<IllegalArgumentException> {
            DurationFormatter.RAW_TICKS.formatRemaining(TitleManagerDuration.seconds(5))
        }
        assertContains(error.message.orEmpty(), "tick duration")
    }

    @Test
    fun `automatic output limits nonzero components while compact shows the full interval`() {
        val duration = TitleManagerDuration.seconds(5425)
        val automatic = DurationFormatter.automatic()
        assertEquals("1h 30m 25s", DurationFormatter.COMPACT.formatElapsed(duration))
        assertEquals("1h 30m", automatic.formatElapsed(duration))
        assertEquals("3d 2h", automatic.formatElapsed(TitleManagerDuration.parse("3d2h4s")))
        assertEquals("5m 12s", automatic.formatElapsed(TitleManagerDuration.parse("5m12s")))
        assertEquals("9s", automatic.formatElapsed(TitleManagerDuration.seconds(9)))
        assertEquals("0s", automatic.formatElapsed(TitleManagerDuration.seconds(0)))
        assertEquals("1h 9s", automatic.formatElapsed(TitleManagerDuration.parse("1h9s")))
        assertEquals("1w", DurationFormatter.automatic(1).formatElapsed(TitleManagerDuration.parse("8d")))
        assertEquals("1h 30m 25s", DurationFormatter.automatic(3).formatElapsed(duration))
        val minutes = DurationFormatter.automatic(precision = DurationFormatter.Unit.MINUTE)
        assertEquals("1h 31m", minutes.formatRemaining(duration))
        assertEquals("0m", minutes.formatElapsed(TitleManagerDuration.seconds(59)))
        assertFailsWith<IllegalArgumentException> { DurationFormatter.automatic(0) }
    }

    @Test
    fun `verbose labels use singular for one and allow per-unit overrides`() {
        val duration = TitleManagerDuration.seconds(5425)
        val verbose = DurationFormatter.VERBOSE
        assertEquals("1 hour, 30 minutes, 25 seconds", verbose.formatElapsed(duration))
        assertEquals("0 seconds", verbose.formatRemaining(TitleManagerDuration.ticks(0)))
        val names = mutableMapOf(DurationFormatter.Unit.SECOND to DurationFormatter.Label("sekund", "sekunder"))
        val custom = DurationFormatter.verbose(names)
        names.clear()
        assertEquals("1 minute, 1 sekund", custom.formatRemaining(TitleManagerDuration.seconds(61)))
        assertEquals("2 sekunder", custom.formatRemaining(TitleManagerDuration.parse("1.2s")))
        assertEquals("1 second", verbose.formatElapsed(TitleManagerDuration.seconds(1)))
    }

    @Test
    fun `millisecond precision preserves fractional seconds and nominal tick fractions`() {
        val duration = TitleManagerDuration.parse("1m0.25s")
        val milliseconds = DurationFormatter.automatic(precision = DurationFormatter.Unit.MILLISECOND)
        assertEquals("1m 250ms", milliseconds.formatElapsed(duration))
        val pattern = DurationFormatter.pattern("mm:ss.SSS")
        assertEquals("01:00.250", pattern.formatRemaining(duration))
        assertEquals("00:00.050", pattern.formatRemaining(TitleManagerDuration.ticks(1)))
        assertEquals("00:00.001", pattern.formatRemaining(TitleManagerDuration.milliseconds(1)))
        val total = DurationFormatter.pattern("S")
        assertEquals("461168601842738790350", total.formatElapsed(TitleManagerDuration.ticks(Long.MAX_VALUE)))
    }
}
