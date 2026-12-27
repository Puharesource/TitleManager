package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.Client
import dev.tarkan.titlemanager.hud.Packet
import dev.tarkan.titlemanager.hud.Sidebar
import dev.tarkan.titlemanager.hud.SidebarRow
import io.papermc.paper.scoreboard.numbers.NumberFormat
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.Style
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.scoreboard.DisplaySlot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

@Suppress("DEPRECATION")
class SidebarReferenceTest {
    @Test
    fun `Paper per-score updates match the independent build 499 formats`() {
        val trace = serverScenario("1.20.4") {
            val alice = join("Alice")
            val board = alice.server.scoreboardManager.newScoreboard
            alice.scoreboard = board
            val objective = board.registerNewObjective("obj", "dummy")
            objective.displaySlot = DisplaySlot.SIDEBAR
            val score = objective.getScore("row")
            score.score = 42
            score.numberFormat(NumberFormat.fixed(Component.text("24ms", NamedTextColor.GREEN)))
            assertEquals(SidebarRow("row", 42, "§a24ms"), client("Alice").sidebar!!.rows.single())
            score.numberFormat(NumberFormat.styled(Style.style(NamedTextColor.GOLD, TextDecoration.BOLD)))
            assertEquals(SidebarRow("row", 42, "§6§l42"), client("Alice").sidebar!!.rows.single())
            score.numberFormat(NumberFormat.blank())
            assertEquals(SidebarRow("row", null), client("Alice").sidebar!!.rows.single())
            score.numberFormat(null)
            assertEquals(SidebarRow("row", 42), client("Alice").sidebar!!.rows.single())
        }
        // Same owner, objective, score and absent display. Formats from SidebarValueTest.
        assertEquals(
            listOf(
                "03726f77036f626a2a0000",
                "03726f77036f626a2a0001020a080005636f6c6f720005677265656e08000474657874000432346d7300",
                "03726f77036f626a2a0001010a010004626f6c6401080005636f6c6f720004676f6c6400",
                "03726f77036f626a2a000100",
                "03726f77036f626a2a0000",
            ),
            trace.packets.filter { it.id == 0x5f }.map { it.payload.toHexString() },
        )
    }

    @Test
    fun `a scoreboard can reuse team and objective names after unregister`() {
        for (version in listOf("1.8.8", "1.12.2", "1.17.1", "1.20.4")) {
            serverScenario(version) {
                val alice = join("Alice")
                val board = alice.server.scoreboardManager.newScoreboard
                alice.scoreboard = board
                for (text in listOf("First", "Second")) {
                    val team = board.registerNewTeam("team")
                    val objective = board.registerNewObjective("obj", "dummy")
                    objective.displayName = text
                    objective.displaySlot = DisplaySlot.SIDEBAR
                    team.addEntry("row")
                    team.prefix = text
                    objective.getScore("row").score = 42
                    assertEquals(Sidebar(text, listOf(SidebarRow(text + "row", 42))), client("Alice").sidebar)
                    board.resetScores("row")
                    team.unregister()
                    objective.unregister()
                    assertNull(client("Alice").sidebar)
                }
            }
        }
    }

    private val builds = mapOf(
        "1.8" to "git-Spigot-c3c767f-33d5de3",
        "1.8.3" to "git-Spigot-870264a-0a645a2",
        "1.8.8" to "git-Spigot-e4d4710-e1ebe52",
        "1.9" to "git-Spigot-d20369f-7fc5cd8",
        "1.9.4" to "git-Spigot-798f32d-0cd0397",
        "1.10.2" to "git-Spigot-850da7e-b5fb9a1",
        "1.11.2" to "git-Spigot-3fb9445-fbb47e8",
        "1.12.2" to "git-Spigot-642f6d2-6103339",
        "1.13" to "git-Spigot-2b0e71c-4a24108",
        "1.13.2" to "git-Spigot-f09662d-51d62de",
        "1.14.4" to "git-Spigot-56f8471-6567017",
        "1.15.2" to "git-Spigot-a99063f-ffc2b25",
        "1.16.1" to "git-Spigot-9639cf7-8fb6585",
        "1.16.3" to "git-Spigot-57bbdd8-b8dd5ec",
        "1.16.5" to "git-Spigot-9fb885e-296df56",
        "1.17.1" to "3171-Spigot-610a8c0-fb556bf",
        "1.20.2" to "git-Paper-318",
        "1.20.4" to "git-Paper-499",
    )

    private fun reference(version: String): List<String> {
        val capture = when (version) {
            "1.8", "1.8.3" -> "1.8.8"
            "1.9.4", "1.10.2", "1.11.2" -> "1.9"
            "1.13.2" -> "1.13"
            "1.16.3", "1.16.5" -> "1.16.1"
            else -> version
        }
        return checkNotNull(javaClass.getResource("/sidebar/$capture.hex")).readText().trim().lines()
    }

    @Test
    fun `independent scoreboard sequences update and then remove the displayed row and objective`() {
        for (version in builds.keys) {
            val client = Client(version)
            val sequence = reference(version)
            fun receive(hex: String) = client.receive(Packet(0, "Alice", hex.take(2).toInt(16), hex.drop(2).hexToByteArray()))
            sequence.dropLast(5).forEach(::receive)
            assertEquals(Sidebar("Hello", listOf(SidebarRow("prerowpost", 42))), client.sidebar, version)
            val changes = sequence.takeLast(5)
            changes.take(2).forEach(::receive)
            assertEquals(Sidebar("World", listOf(SidebarRow("§aNewrowpost", 42))), client.sidebar, version)
            receive(changes[2])
            assertEquals(emptyList(), client.sidebar!!.rows)
            changes.takeLast(2).forEach(::receive)
            assertNull(client.sidebar)
        }
    }

    @Test
    fun `Bukkit sidebar operations reproduce each independent server sequence byte for byte`() {
        for ((version, build) in builds) {
            assertEquals(build, System.getProperty("hud.build.$version"), version)
            val trace = serverScenario(version) {
                val player = join("Alice")
                assertNull(player.server.pluginManager.getPlugin("TitleManager"))
                val board = player.server.scoreboardManager.newScoreboard
                player.scoreboard = board
                val objective = board.registerNewObjective("obj", "dummy")
                objective.displayName = "Hello"
                objective.displaySlot = DisplaySlot.SIDEBAR
                val team = board.registerNewTeam("team")
                team.addEntry("row")
                team.prefix = "pre"
                team.suffix = "post"
                objective.getScore("row").score = 42
                objective.getScore("row").score = 42
                team.prefix = "§aNew"
                objective.displayName = "World"
                board.resetScores("row")
                team.unregister()
                objective.unregister()
            }
            trace.assertMatches(
                Trace(
                    version,
                    trace.adapter,
                    reference(version).map { hex ->
                        Packet(0, "Alice", hex.take(2).toInt(16), hex.drop(2).hexToByteArray())
                    },
                ),
            )
        }
    }

    @Test
    fun `the CraftBukkit limit probes accept the boundary and reject one more character`() {
        for ((version, limit) in mapOf("1.12.2" to 16, "1.13" to 64)) {
            serverScenario(version) {
                val player = join("Alice")
                assertNull(player.server.pluginManager.getPlugin("TitleManager"))
                val board = player.server.scoreboardManager.newScoreboard
                player.scoreboard = board
                val objective = board.registerNewObjective("obj", "dummy")
                val team = board.registerNewTeam("team")
                objective.displayName = "A".repeat(2 * limit)
                team.prefix = "A".repeat(limit)
                team.suffix = "A".repeat(limit)
                assertFailsWith<IllegalArgumentException> { objective.displayName = "A".repeat(2 * limit + 1) }
                assertFailsWith<IllegalArgumentException> { team.prefix = "A".repeat(limit + 1) }
                assertFailsWith<IllegalArgumentException> { team.suffix = "A".repeat(limit + 1) }
            }
        }
    }

    @Test
    fun `changing only a superseded color preserves the converted team fields`() {
        for (version in listOf("1.13", "1.16.1", "1.17.1", "1.20.2", "1.20.4")) {
            val trace = serverScenario(version) {
                val player = join("Alice")
                val board = player.server.scoreboardManager.newScoreboard
                player.scoreboard = board
                val team = board.registerNewTeam("team")
                team.addEntry("row")
                team.suffix = "post"
                team.prefix = "§aNew"
                team.prefix = "§b§aNew"
                team.prefix = "§c§aNew"
            }
            val (green, blueGreen, redGreen) = trace.packets.takeLast(3).map { it.id.toString(16) + it.payload.toHexString() }
            assertEquals(reference(version).takeLast(5).first(), green, version)
            assertEquals(blueGreen, redGreen, version)
            // Paper changes the explicit style resets when a second color is supplied.
            assertEquals(version.startsWith("1.20."), green != blueGreen, version)
        }
    }
}
