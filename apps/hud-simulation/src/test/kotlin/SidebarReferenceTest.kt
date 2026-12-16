package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.Client
import dev.tarkan.titlemanager.hud.Packet
import dev.tarkan.titlemanager.hud.Sidebar
import dev.tarkan.titlemanager.hud.SidebarRow
import org.bukkit.scoreboard.DisplaySlot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

@Suppress("DEPRECATION")
class SidebarReferenceTest {
    private val builds = mapOf(
        "1.8.8" to "git-Spigot-e4d4710-e1ebe52",
        "1.12.2" to "git-Spigot-642f6d2-6103339",
        "1.13" to "git-Spigot-2b0e71c-4a24108",
        "1.17.1" to "3171-Spigot-610a8c0-fb556bf",
        "1.20.2" to "git-Paper-318",
        "1.20.4" to "git-Paper-499"
    )

    private fun reference(version: String) =
        checkNotNull(javaClass.getResource("/sidebar/$version.hex")).readText().trim().lines()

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
            val trace = scenario(version) {
                val player = join("Alice")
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
            trace.assertMatches(Trace(version, trace.adapter, reference(version).map { hex ->
                Packet(0, "Alice", hex.take(2).toInt(16), hex.drop(2).hexToByteArray())
            }))
        }
    }

    @Test
    fun `the CraftBukkit limit probes accept the boundary and reject one more character`() {
        for ((version, limit) in mapOf("1.12.2" to 16, "1.13" to 64)) {
            scenario(version) {
                val player = join("Alice")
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
}
