package dev.tarkan.titlemanager.time

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class TitleManagerDurationTest {
    @Test
    fun `zero and maximum durations retain their clock and exact quantity`() {
        for (quantity in listOf(0L, Long.MAX_VALUE)) {
            val ticks = TitleManagerDuration.ticks(quantity)
            val elapsed = TitleManagerDuration.milliseconds(quantity)

            assertEquals(TitleManagerDuration.Clock.TICKS, ticks.clock)
            assertEquals(TitleManagerDuration.Clock.ELAPSED, elapsed.clock)
            assertEquals(quantity, ticks.quantity)
            assertEquals(quantity, elapsed.quantity)
            assertNotEquals(ticks, elapsed)
        }
    }

    @Test
    fun `negative durations are invalid on either clock`() {
        assertFailsWith<IllegalArgumentException> { TitleManagerDuration.ticks(-1) }
        assertFailsWith<IllegalArgumentException> { TitleManagerDuration.milliseconds(Long.MIN_VALUE) }
    }

    @Test
    fun `elapsed factories use fixed days and seven day weeks`() {
        assertEquals(TitleManagerDuration.milliseconds(1_000), TitleManagerDuration.seconds(1))
        assertEquals(TitleManagerDuration.milliseconds(60_000), TitleManagerDuration.minutes(1))
        assertEquals(TitleManagerDuration.milliseconds(3_600_000), TitleManagerDuration.hours(1))
        assertEquals(TitleManagerDuration.milliseconds(86_400_000), TitleManagerDuration.days(1))
        assertEquals(TitleManagerDuration.milliseconds(604_800_000), TitleManagerDuration.weeks(1))
    }

    @Test
    fun `elapsed factories reject overflow even when the product would wrap to zero`() {
        assertEquals(9_223_372_036_854_775_000L, TitleManagerDuration.seconds(9_223_372_036_854_775).quantity)
        assertFailsWith<IllegalArgumentException> { TitleManagerDuration.seconds(9_223_372_036_854_776) }
        assertFailsWith<IllegalArgumentException> { TitleManagerDuration.weeks(1L shl 60) }
        assertFailsWith<IllegalArgumentException> { TitleManagerDuration.days(Long.MIN_VALUE) }
    }

    @Test
    fun `addition composes durations up to the exact limit of their clock`() {
        val event = TitleManagerDuration.hours(1) + TitleManagerDuration.minutes(30)
        assertEquals(TitleManagerDuration.seconds(5_400), event)
        val maxTicks = TitleManagerDuration.ticks(Long.MAX_VALUE - 1) + TitleManagerDuration.ticks(1)
        assertEquals(TitleManagerDuration.ticks(Long.MAX_VALUE), maxTicks)
        assertFailsWith<IllegalArgumentException> { maxTicks + TitleManagerDuration.ticks(1) }
        assertFailsWith<IllegalArgumentException> { TitleManagerDuration.milliseconds(Long.MAX_VALUE) + event }
        assertFailsWith<IllegalArgumentException> { TitleManagerDuration.ticks(0) + TitleManagerDuration.seconds(0) }
    }

    @Test
    fun `subtraction preserves the clock and rejects negative or mixed results`() {
        val delay = TitleManagerDuration.ticks(20)
        assertEquals(TitleManagerDuration.ticks(0), delay - delay)
        val remainder = TitleManagerDuration.seconds(1) - TitleManagerDuration.milliseconds(1)
        assertEquals(TitleManagerDuration.milliseconds(999), remainder)
        assertFailsWith<IllegalArgumentException> { delay - TitleManagerDuration.ticks(21) }
        assertFailsWith<IllegalArgumentException> { TitleManagerDuration.seconds(1) - delay }
    }

    @Test
    fun `ordering is exact within a clock and never assumes a server speed`() {
        assertTrue(TitleManagerDuration.ticks(Long.MAX_VALUE) > TitleManagerDuration.ticks(Long.MAX_VALUE - 1))
        assertTrue(TitleManagerDuration.milliseconds(999) < TitleManagerDuration.seconds(1))
        assertEquals(0, TitleManagerDuration.minutes(1).compareTo(TitleManagerDuration.seconds(60)))

        val ticks = TitleManagerDuration.ticks(20)
        val elapsed = TitleManagerDuration.seconds(1)
        assertNotEquals(ticks, elapsed)
        assertFailsWith<IllegalArgumentException> { ticks.compareTo(elapsed) }
    }

    @Test
    fun `multiplication preserves the clock and rejects negative factors and overflow`() {
        val maximum = TitleManagerDuration.ticks(Long.MAX_VALUE)
        assertEquals(maximum, TitleManagerDuration.ticks(1) * Long.MAX_VALUE)
        assertEquals(TitleManagerDuration.ticks(0), maximum * 0)
        assertEquals(TitleManagerDuration.minutes(1), TitleManagerDuration.seconds(15) * 4)
        assertFailsWith<IllegalArgumentException> { maximum * 3 }
        assertFailsWith<IllegalArgumentException> { TitleManagerDuration.hours(1) * Long.MAX_VALUE }
        assertFailsWith<IllegalArgumentException> { TitleManagerDuration.seconds(1) * -1 }
    }

    @Test
    fun `division requires a positive divisor and an exact whole tick or millisecond result`() {
        assertEquals(TitleManagerDuration.ticks(1), TitleManagerDuration.ticks(Long.MAX_VALUE) / Long.MAX_VALUE)
        assertEquals(TitleManagerDuration.milliseconds(250), TitleManagerDuration.seconds(1) / 4)
        assertFailsWith<IllegalArgumentException> { TitleManagerDuration.ticks(3) / 2 }
        assertFailsWith<IllegalArgumentException> { TitleManagerDuration.seconds(1) / 3 }
        assertFailsWith<IllegalArgumentException> { TitleManagerDuration.ticks(0) / 0 }
        assertFailsWith<IllegalArgumentException> { TitleManagerDuration.milliseconds(2) / -1 }
    }
}
