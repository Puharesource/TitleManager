package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.time.DurationFormatter
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlin.test.Test
import kotlin.test.assertEquals

class DurationDisplayTest {
    @Test
    fun `a five second nominal display still counts one hundred server ticks under lag`() {
        for ((tps, elapsed) in listOf(20 to 5000L, 10 to 10000L)) {
            scenario("1.20.4") {
                timing(tps = tps)
                val player = join("Alice")
                val start = environment()
                val duration = TitleManagerDuration.ticks(100)
                api.actionbars.send(player, DurationFormatter.CLOCK.formatRemaining(duration))
                advanceTo(1)
                assertEquals("00:00:05", client("Alice").actionbar)

                fun remaining() = duration - TitleManagerDuration.ticks(environment().tick - start.tick)
                advanceTo(99)
                assertEquals("1t", DurationFormatter.RAW_TICKS.formatRemaining(remaining()))
                advanceTo(100)
                assertEquals("0t", DurationFormatter.RAW_TICKS.formatRemaining(remaining()))
                assertEquals(elapsed, environment().serverTime - start.serverTime)
            }
        }
    }
}
