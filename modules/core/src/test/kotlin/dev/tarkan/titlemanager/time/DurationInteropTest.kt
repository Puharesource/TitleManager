package dev.tarkan.titlemanager.time

import dev.tarkan.titlemanager.time.units.days
import dev.tarkan.titlemanager.time.units.hours
import dev.tarkan.titlemanager.time.units.milliseconds
import dev.tarkan.titlemanager.time.units.minutes
import dev.tarkan.titlemanager.time.units.seconds
import dev.tarkan.titlemanager.time.units.ticks
import dev.tarkan.titlemanager.time.units.weeks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.milliseconds as kotlinMilliseconds

class DurationInteropTest {
    @Test
    fun `Int and Long unit extensions preserve whole milliseconds and reject invalid quantities`() {
        val event = 1.weeks + 2.days + 3.hours + 4.minutes + 5.seconds + 6.milliseconds
        assertEquals(788_645_006L.milliseconds, event)
        assertEquals(1L.weeks + 2L.days + 3L.hours + 4L.minutes + 5L.seconds + 6L.milliseconds, event)
        assertEquals(Long.MAX_VALUE, Long.MAX_VALUE.ticks.quantity)
        assertFailsWith<IllegalArgumentException> { (-1).ticks }
        assertFailsWith<IllegalArgumentException> { Long.MAX_VALUE.weeks }
        assertFailsWith<IllegalArgumentException> { event + 1.ticks }
    }

    @Test
    fun `conversion to elapsed time requires a positive tick length and rejects overflow`() {
        assertEquals(1.seconds, 20.ticks.toElapsed(millisecondsPerTick = 50))
        assertEquals(2.seconds, 20.ticks.toElapsed(millisecondsPerTick = 100))
        assertEquals(0.milliseconds, 0.ticks.toElapsed(100))
        assertEquals(1.seconds, 1.seconds.toElapsed(100))
        assertEquals(Long.MAX_VALUE.milliseconds, Long.MAX_VALUE.ticks.toElapsed(1))
        assertFailsWith<IllegalArgumentException> { 0.ticks.toElapsed(0) }
        assertFailsWith<IllegalArgumentException> { 1.ticks.toElapsed(-1) }
        assertFailsWith<IllegalArgumentException> { Long.MAX_VALUE.ticks.toElapsed(2) }
    }

    @Test
    fun `Kotlin durations round trip from zero through the largest finite whole millisecond`() {
        for (ms in listOf(0L, 1_250L, 4_611_686_018_427_387_902L)) {
            val kotlinDuration = ms.kotlinMilliseconds
            assertEquals(ms.milliseconds, kotlinDuration.toTitleManagerDuration())
            assertEquals(kotlinDuration, ms.milliseconds.toKotlinDuration())
        }
        assertEquals(1_000.kotlinMilliseconds, 20.ticks.toElapsed(50).toKotlinDuration())
        assertFailsWith<IllegalArgumentException> { 0.ticks.toKotlinDuration() }
        assertFailsWith<IllegalArgumentException> { 4_611_686_018_427_387_903L.milliseconds.toKotlinDuration() }
        assertFailsWith<IllegalArgumentException> { Long.MAX_VALUE.milliseconds.toKotlinDuration() }
        assertFailsWith<IllegalArgumentException> { Duration.INFINITE.toTitleManagerDuration() }
        assertFailsWith<IllegalArgumentException> { (-Duration.INFINITE).toTitleManagerDuration() }
        assertFailsWith<IllegalArgumentException> { (-1).kotlinMilliseconds.toTitleManagerDuration() }
        assertFailsWith<IllegalArgumentException> { 1_000_001.nanoseconds.toTitleManagerDuration() }
    }
}
