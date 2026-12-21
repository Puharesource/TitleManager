package dev.tarkan.titlemanager.examples

import dev.tarkan.titlemanager.time.TitleManagerDuration
import dev.tarkan.titlemanager.time.units.hours
import dev.tarkan.titlemanager.time.units.minutes
import dev.tarkan.titlemanager.time.units.seconds
import dev.tarkan.titlemanager.time.units.ticks
import java.util.function.Consumer
import kotlin.test.Test
import kotlin.test.assertEquals

class DurationExamplesTest {
    @Test
    fun `Java and Kotlin pass factory values, sums and parsed durations directly to one consumer`() {
        val received = mutableListOf<TitleManagerDuration>()
        val consumer = Consumer<TitleManagerDuration> { received.add(it) }
        JavaDurationExample.sendTo(consumer)

        val delay = 20.ticks
        val event = 1.hours + 30.minutes
        val halfway = event / 2
        consumer.accept(delay)
        consumer.accept(TitleManagerDuration.seconds(30))
        consumer.accept(event)
        consumer.accept(TitleManagerDuration.parse("1h30m"))
        consumer.accept(halfway)

        val values = listOf(20L.ticks, 30.seconds, 90.minutes, 90.minutes)
        assertEquals(values + values + 45.minutes, received)
    }
}
