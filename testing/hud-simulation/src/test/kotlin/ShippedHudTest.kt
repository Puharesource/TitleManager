package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ShippedHudTest {
    private fun String.plain() = replace(Regex("§."), "").trim()

    @Test
    fun `generated Welcome keeps its own formatting when the server uses legacy text`(@TempDir folder: File) {
        folder.resolve("config.yml").writeText("schemaVersion: 1\nformatting: {textFormat: legacy}")
        scenario("1.20.4", folder) {
            for ((index, name) in listOf("Alice", "Bob").withIndex()) {
                if (index > 0) command("tm reload")
                join(name)
                advanceTo(34L * (index + 1))
                assertEquals("Skyhaven", client(name).title?.plain())
                assertEquals("Welcome, $name!", client(name).subtitle?.plain())
            }
        }
    }

    @Test
    fun `first start delivers the animated design with one visible count per viewer`(@TempDir folder: File) {
        ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, folder.toPath())
        val trace = scenario("1.20.4", folder) {
            serverTime(Instant.parse("2026-03-01T12:34:00Z"))
            join("Alice")
            join("Bob", returning = true)
            visibility("Alice", "Bob", false)
            advanceTo(24)
            fun state(name: String) = client(name).apply { playerListOpen = true }
            val first = state("Alice")
            advanceTo(34)
            for ((name, count) in mapOf("Alice" to "1", "Bob" to "2")) {
                val view = state(name)
                assertEquals("Skyhaven", view.title?.plain())
                assertEquals("Welcome, $name!", view.subtitle?.plain())
                assertEquals("Skyhaven", view.playerList!!.header.plain())
                assertEquals("Online  $count   •   Time  12:34", view.playerList!!.footer.plain())
                assertEquals("Status", view.sidebar!!.title.plain())
                assertEquals(listOf("Player", "Online", "Time"), view.sidebar!!.rows.map { it.text.plain() })
                assertEquals(listOf(name, count, "12:34"), view.sidebar!!.rows.map { it.value.plain() })
            }
            val second = state("Alice")
            assertNotEquals(first.title, second.title)
            assertNotEquals(first.playerList!!.header, second.playerList!!.header)
            assertNotEquals(first.sidebar!!.title, second.sidebar!!.title)
            advanceTo(69)
            assertEquals(null, state("Alice").actionbar)
            advanceTo(72)
            assertEquals(null, state("Alice").title)
            assertEquals("Press Tab for the player list", state("Alice").actionbar?.plain())
            advanceTo(120)
            visibility("Alice", "Bob", true)
            advanceTo(124)
            assertEquals("2", state("Alice").sidebar!!.rows[1].value.plain())
            assertEquals("Online  2   •   Time  12:34", state("Alice").playerList!!.footer.plain())
        }
        assertEquals(HudWork(lookups = 40, scheduled = 240, packets = 34, bytes = 12462), trace.work(80L..119))
        assertEquals(
            HudWork(renders = 2, conversions = 2, scheduled = 16, packets = 4, bytes = 852, formats = 1),
            trace.work(120L..124, "Alice"),
        )
        assertEquals(HudWork(scheduled = 15, packets = 3, bytes = 800), trace.work(120L..124, "Bob"))
    }

    @Test
    fun `legacy clients read inline values and modern Paper receives aligned fields`(@TempDir folder: File) {
        for (version in listOf("1.8.8", "1.20.2", "1.21.11")) {
            val root = folder.resolve(version)
            ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, root.toPath())
            scenario(version, root) {
                join("Alice")
                advanceTo(34)
                val view = client("Alice").apply { playerListOpen = true }
                assertEquals("Skyhaven", view.title?.plain())
                assertEquals("Welcome, Alice!", view.subtitle?.plain())
                assertEquals("Skyhaven", view.playerList!!.header.plain())
                val rows = view.sidebar!!.rows
                if (version == "1.21.11") {
                    assertEquals(listOf("Alice", "1", "00:00"), rows.map { it.value.plain() })
                } else {
                    assertEquals(listOf("Player Alice", "Online 1", "Time 00:00"), rows.map { it.text.plain() })
                }
            }
        }
    }

    @Test
    fun `a stalled first visit skips obsolete gradient and shine frames`(@TempDir folder: File) {
        ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, folder.toPath())
        fun frames(paused: Boolean) = scenario("1.20.4", folder, pauseWorkersDuringLag = paused) {
            join("Alice")
            advanceTo(25)
            if (paused) {
                timing(lagMillis = 500)
                advanceTo(26)
                timing(lagMillis = 0)
            }
            advanceTo(if (paused) 30 else 40)
        }
        val continuous = frames(false).client("Alice").apply { playerListOpen = true }
        val resumed = frames(true)
        val current = resumed.client("Alice").apply { playerListOpen = true }
        assertEquals(continuous.title, current.title)
        assertEquals(continuous.playerList?.header, current.playerList?.header)
        assertEquals(continuous.sidebar?.title, current.sidebar?.title)
        assertEquals(1, resumed.work(26L..26, display = Display.PLAYER_LIST).packets)
    }

    @Test
    fun `a generated Player list works beside a custom palette without replacing it`(@TempDir folder: File) {
        folder.resolve("config.yml").writeText("schemaVersion: 1")
        val palette = "gradients: {ember: {colorSpace: HSL, precision: 4, colors: ['#ffcc00', '#ffaa77']}}"
        folder.resolve("gradients.yml").writeText(palette)
        scenario("1.20.4", folder) {
            join("Alice")
            advanceTo(5)
            val view = client("Alice").apply { playerListOpen = true }
            assertEquals("Skyhaven", view.playerList!!.header.plain())
        }
        assertEquals(palette, folder.resolve("gradients.yml").readText())
    }
}
