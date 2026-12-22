package dev.tarkan.titlemanager.time

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DurationParsingTest {
    @Test
    fun `whole numbers and explicit tick counts use the server clock even at zero`() {
        for (input in listOf("20", "20t", "20T")) {
            assertEquals(TitleManagerDuration.ticks(20), TitleManagerDuration.parse(input), input)
        }
        assertEquals(TitleManagerDuration.ticks(0), TitleManagerDuration.parse("0"))
    }

    @Test
    fun `elapsed durations accept compact or spaced components from weeks to milliseconds`() {
        for (input in listOf("1h30m", "1H30M", "1h 30m", " 1h\t30M ")) {
            assertEquals(TitleManagerDuration.minutes(90), TitleManagerDuration.parse(input), input)
        }
        assertEquals(TitleManagerDuration.milliseconds(788_645_006), TitleManagerDuration.parse("1w2D3h4m5s6MS"))
        assertEquals(TitleManagerDuration.seconds(1), TitleManagerDuration.parse("1000ms"))
        assertEquals(TitleManagerDuration.milliseconds(0), TitleManagerDuration.parse("0s"))
    }

    @Test
    fun `invalid components explain how to choose one clock and order the units`() {
        for ((input, correction) in mapOf(
            "1s10t" to "ticks or elapsed",
            "1t10s" to "ticks or elapsed",
            "1t2t" to "single",
            "1h30" to "each component",
            "1 30m" to "each component",
            "1s2m" to "descending",
            "1h2h" to "once",
            "1ms1M" to "descending",
            "2mon" to "w, d, h, m, s or ms",
            "-1" to "nonnegative",
            "1h-1m" to "nonnegative",
            "1m!" to "20t",
            "" to "20t",
        )) {
            val error = assertFailsWith<IllegalArgumentException>(input) { TitleManagerDuration.parse(input) }
            assertContains(error.message.orEmpty(), correction, message = input)
        }
    }

    @Test
    fun `only the final elapsed component may have a fraction yielding whole milliseconds`() {
        for ((input, milliseconds) in mapOf(
            "1.5s" to 1_500L,
            "2.5m" to 150_000L,
            "1m0.25s" to 60_250L,
            "0.0000003125d" to 27L,
            "1.000ms" to 1L,
        )) {
            assertEquals(TitleManagerDuration.milliseconds(milliseconds), TitleManagerDuration.parse(input), input)
        }
        for ((input, correction) in mapOf(
            "0.1ms" to "whole milliseconds",
            "1.000000000000000000001s" to "whole milliseconds",
            "1.5h30m" to "final",
            "1.5t" to "whole ticks",
            "1.5" to "whole ticks",
            "1.s" to "20t",
        )) {
            val error = assertFailsWith<IllegalArgumentException>(input) { TitleManagerDuration.parse(input) }
            assertContains(error.message.orEmpty(), correction, message = input)
        }
    }

    @Test
    fun `the largest exact quantities parse without rounding and overflow has a range diagnostic`() {
        assertEquals(TitleManagerDuration.ticks(Long.MAX_VALUE), TitleManagerDuration.parse("9223372036854775807t"))
        for (input in listOf("9223372036854775807ms", "9223372036854775.807s", "9223372036854775s807ms")) {
            assertEquals(TitleManagerDuration.milliseconds(Long.MAX_VALUE), TitleManagerDuration.parse(input), input)
        }
        for (input in listOf(
            "9223372036854775808",
            "9223372036854775808t",
            "9223372036854775808ms",
            "9223372036854776s",
            "9223372036854775s808ms",
            "9223372036854775.808s",
        )) {
            val error = assertFailsWith<IllegalArgumentException>(input) { TitleManagerDuration.parse(input) }
            assertContains(error.message.orEmpty(), "64-bit", message = input)
        }
    }
}
