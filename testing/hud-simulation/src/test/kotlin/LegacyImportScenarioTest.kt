package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.hud.TitlePacket
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LegacyImportScenarioTest {
    @Test
    fun `2_3_6 Welcomes count Bukkit ticks even at ten TPS`(@TempDir folder: File) {
        // Tag 2.3.6: TMEventListener.delay delegates to TaskServiceSpigot.runTaskLaterAsynchronously.
        folder.resolve("config.yml").writeText(
            """
            config-version: 7
            welcome-title:
              title: Back
              subtitle: Hello
              first-join: {title: New, subtitle: Start}
              delay: 20
              fade-in: 4
              stay: 60
              fade-out: 0
            welcome-actionbar: {title: Again, first-join: First, delay: 8}
            """.trimIndent(),
        )
        repeat(2) {
            ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, folder.toPath())
            assertTrue(folder.resolve("welcome.yml").isFile)
            val trace = scenario("1.20.4", folder) {
                timing(tps = 10)
                join("Alice")
                join("Bob", returning = true)
                advanceTo(7)
                assertEquals(null, client("Alice").actionbar)
                advanceTo(8)
                assertEquals("First", client("Alice").actionbar)
                assertEquals("Again", client("Bob").actionbar)
                advanceTo(19)
                assertEquals(null, client("Alice").title)
                advanceTo(20)
                assertEquals("New", client("Alice").title)
                assertEquals("Start", client("Alice").subtitle)
                assertEquals("Back", client("Bob").title)
                assertEquals("Hello", client("Bob").subtitle)
                assertEquals(TitlePacket.Times(4, 60, 0), decoded("Alice").filterIsInstance<TitlePacket.Times>().single())
                assertEquals(listOf(8L, 20L, 20L, 20L), packets("Alice").map { it.tick })
                advanceTo(100)
            }
            assertEquals(HudWork(), trace.work(21L..100, display = Display.TITLE))
        }
    }

    @Test
    fun `2_3_6 Announcements keep elapsed seconds and paired slots at ten TPS`(@TempDir folder: File) {
        // Tag 2.3.6: AnnouncerServiceSpigot uses scheduleRaw with TimeUnit.SECONDS in SchedulerServiceAsync.
        folder.resolve("config.yml").writeText(
            """
            config-version: 7
            announcer:
              enabled: true
              announcements:
                news:
                  interval: 1
                  timings: {fade-in: 1, stay: 40, fade-out: 3}
                  titles: ['First\nSub', '', Third]
                  actionbar: [One, Two]
            """.trimIndent(),
        )
        repeat(2) {
            ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, folder.toPath())
            scenario("1.20.4", folder) {
                timing(tps = 10)
                join("Alice", returning = true)
                advanceTo(9)
                assertTrue(packets("Alice").isEmpty())
                advanceTo(12)
                assertEquals("First", client("Alice").title)
                assertEquals("Sub", client("Alice").subtitle)
                assertEquals("One", client("Alice").actionbar)
                assertEquals(TitlePacket.Times(1, 40, 3), decoded("Alice").filterIsInstance<TitlePacket.Times>().single())
                advanceTo(22)
                assertEquals("First", client("Alice").title)
                assertEquals("Two", client("Alice").actionbar)
                advanceTo(32)
                assertEquals("Third", client("Alice").title)
                assertEquals("Two", client("Alice").actionbar)
            }
        }
    }
}
