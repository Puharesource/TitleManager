package dev.tarkan.titlemanager.simulation

import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class DurationScenarioTest {
    @Test
    fun `legacy animation frames still hold for nominal milliseconds at ten TPS`(@TempDir folder: File) {
        folder.resolve("animations").mkdir()
        folder.resolve("animations/greeting.txt").writeText("[0;20;0]First\n[0;20;0]Next")
        scenario("1.20.4", folder) {
            timing(tps = 10)
            join("Alice")
            command("tm amsg Alice \${greeting}")
            advanceTo(10)
            assertEquals("First", client("Alice").actionbar)
            advanceTo(11)
            assertEquals("Next", client("Alice").actionbar)
            assertEquals(listOf(1L, 11L), packets("Alice").map { it.tick })
        }
    }

    @Test
    fun `an imported 2_3_6 Announcer keeps elapsed intervals before and after reload`(@TempDir root: File) {
        for (split in listOf(false, true)) {
            val folder = root.resolve(if (split) "split" else "modern").apply { mkdir() }
            if (split) folder.resolve("advanced.yml").writeText("usingConfig: true")

            folder.resolve("config.yml").writeText(
                """
                config-version: 7
                announcer:
                  enabled: true
                  announcements:
                    legacy:
                      interval: 1
                      actionbar: ["Legacy"]
                """.trimIndent(),
            )
            scenario("1.20.4", folder) {
                timing(tps = 10)
                join("Alice", returning = true)
                advanceTo(10)
                assertEquals(1_000L, environment().serverTime)
                assertEquals(emptyList(), packets("Alice"))
                advanceTo(11) // Bukkit handoff after the scheduled announcement
                assertEquals("Legacy", client("Alice").actionbar)
                assertEquals(listOf(11L), packets("Alice").map { it.tick })
                // An unchanged named schedule keeps its original timeline across reload.
                command("tm reload")
                advanceTo(20)
                assertEquals(2_000L, environment().serverTime)
                assertEquals(listOf(11L), packets("Alice").map { it.tick })
                advanceTo(21)
                assertEquals("Legacy", client("Alice").actionbar)
                assertEquals(listOf(11L, 21L), packets("Alice").map { it.tick })
            }
        }
    }

    @Test
    fun `a pre-release Announcer second schedules twenty ticks on every reload`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        for (feature in listOf("player-list", "scoreboard", "welcome-title", "welcome-actionbar")) {
            folder.resolve("$feature.yml").writeText("enabled: false")
        }
        folder.resolve("announcer.yml").writeText("enabled: true\nannouncements: {legacy: {interval: 1, actionbar: [Legacy]}}")
        scenario("1.20.4", folder) {
            timing(tps = 10)
            join("Alice", returning = true)
            for (start in listOf(0L, 21L)) {
                if (start > 0) command("tm reload")
                val before = packets("Alice").size
                advanceTo(start + 20)
                assertEquals((start + 20) * 100, environment().serverTime)
                assertEquals(before, packets("Alice").size)
                advanceTo(start + 21)
                assertEquals("Legacy", client("Alice").actionbar)
                assertEquals(before + 1, packets("Alice").size)
            }
        }
    }

    @Test
    fun `a stalled update clears elapsed time immediately and refreshes the surviving tick message`() {
        fun replay() = scenario("1.8.8") {
            join("Alice")
            join("Bob")
            timing(tps = 10)
            command("tm actionbar bc -duration=20t Ticks")
            command("tm amsg -duration=1s Bob Elapsed")
            advanceTo(5)
            assertEquals("Elapsed", client("Bob").actionbar)
            timing(lagMillis = 1200)
            advanceTo(6)
            assertEquals(null, client("Bob").actionbar)
            assertEquals("Ticks", client("Alice").actionbar)
            timing(lagMillis = 0)
            advanceTo(13)
            assertEquals(1.0, client("Alice").actionbarOpacity)
            assertEquals(listOf(1L, 6L), packets("Alice").map { it.tick })
            advanceTo(21)
            assertEquals(null, client("Alice").actionbar)
            assertEquals(listOf(1L, 6L), packets("Bob").map { it.tick })
        }
        replay().assertMatches(replay())
    }

    @Test
    fun `twenty server ticks and one elapsed second expire together only at normal speed`() {
        for (tps in listOf(20, 10)) {
            fun replay() = scenario("1.20.4") {
                timing(tps = tps)
                join("Alice")
                join("Bob")
                command("tm actionbar msg -duration=20 Alice Ticks")
                command("tm amsg -duration=1s Bob Elapsed")
                advanceTo(1)
                val start = environment().serverTime
                advanceTo(tps.toLong())
                assertEquals("Ticks", client("Alice").actionbar)
                assertEquals("Elapsed", client("Bob").actionbar)
                advanceTo(tps + 1L)
                assertEquals(1000L, environment().serverTime - start)
                assertEquals(null, client("Bob").actionbar)
                if (tps == 10) {
                    advanceTo(20)
                    assertEquals("Ticks", client("Alice").actionbar)
                }
                advanceTo(21)
                assertEquals(if (tps == 10) 2000L else 1000L, environment().serverTime - start)
                assertEquals(null, client("Alice").actionbar)
            }
            replay().assertMatches(replay())
        }
    }
}
