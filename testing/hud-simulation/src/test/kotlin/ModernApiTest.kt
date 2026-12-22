package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertEquals

class ModernApiTest {
    @Test
    fun `automatic selection on both packaged Paper releases delivers the API title conversion`() {
        for (version in listOf("1.20.2", "1.20.4")) {
            val trace = runTitle(version, "Hello")
            assertEquals("bukkit-api", trace.adapter)
            trace.assertHello()
        }
    }

    @Test
    fun `Paper JSON player list and actionbar reach only their recipient`() {
        scenario("1.20.2", roster = true) {
            val alice = join("Alice")
            join("Bob")
            val before = packets("Bob")
            api.sendActionbar(alice, "Hello")
            advanceTo(1)
            api.setPlayerListHeaderAndFooter(alice, "Hello", "")
            advanceTo(2)
            assertEquals(before, packets("Bob"))
            assertEquals(
                listOf(
                    "3c3f0110920508d5d83eed93d292f193afe7d705416c696365000000010000",
                    "3c3f01faa5dca3c3d4354bae1bdde9e5a14b3b03426f62000000010000",
                    "48267b226578747261223a5b7b2274657874223a2248656c6c6f227d5d2c2274657874223a22227d",
                    "68107b2274657874223a2248656c6c6f227d0b7b2274657874223a22227d",
                ),
                packets("Alice").map { it.id.toString(16) + it.payload.toHexString() },
            )
            val client = client("Alice")
            assertEquals("Hello", client.actionbar)
            client.playerListOpen = true
            assertEquals("Hello", client.playerList!!.header)
        }
    }

    @Test
    fun `modern NBT title and roster boundaries retain the correct player`() {
        val additions = mapOf(
            "1.21.1" to "3e3f0110920508d5d83eed93d292f193afe7d705416c696365000000010000",
            "1.21.3" to "407f0110920508d5d83eed93d292f193afe7d705416c69636500000001000000",
            "1.21.4" to "40ff0110920508d5d83eed93d292f193afe7d705416c6963650000000100000001",
            "1.21.5" to "3fff0110920508d5d83eed93d292f193afe7d705416c6963650000000100000001",
            "1.21.9" to "44ff0110920508d5d83eed93d292f193afe7d705416c6963650000000100000001",
            "1.21.11" to "44ff0110920508d5d83eed93d292f193afe7d705416c6963650000000100000001",
            "26.1.2" to "46ff0110920508d5d83eed93d292f193afe7d705416c6963650000000100000001",
            "26.2" to "46ff0110920508d5d83eed93d292f193afe7d705416c6963650000000100000001",
            "26.3" to "47ff0110920508d5d83eed93d292f193afe7d705416c6963650000000100000001",
        )
        for ((version, add) in additions) {
            serverScenario(version, roster = true) {
                join("Alice")
                val packet = packets("Alice").single()
                assertEquals(add, packet.id.toString(16) + packet.payload.toHexString())
                join("Bob")
                updatePlayer("Alice", ping = 325)
                disconnect("Bob")
                val player = client("Alice").apply { playerListOpen = true }.playerList!!.columns.single().single()
                assertEquals("Alice", player.name)
                assertEquals(325, player.ping)
            }
        }
    }

    @Test
    @Suppress("DEPRECATION")
    fun `API packets match independent writers through the roster and team layout changes`() {
        val json = listOf("1.18.2", "1.19", "1.19.2", "1.19.3", "1.20.1")
        for (version in json + listOf("1.21.1", "1.21.3", "1.21.4", "1.21.5", "1.21.9", "1.21.11", "26.1.2", "26.2", "26.3")) {
            val fixture = if (version == "1.21.9") "1.21.11" else version
            val expected = checkNotNull(javaClass.getResource("/modern/$fixture.hex")).readText().trim().lines()
            serverScenario(version, roster = version in json) {
                val player = join("Alice")
                if (version in json) player.sendTitle("Hello", "", 0, 70, 0)
                player.sendActionBar("Hello")
                player.setPlayerListHeaderFooter("Hello", "")
                val board = player.server.scoreboardManager.newScoreboard
                player.scoreboard = board
                val objective = board.registerNewObjective("obj", "dummy")
                objective.displayName = "Hello"
                objective.displaySlot = org.bukkit.scoreboard.DisplaySlot.SIDEBAR
                val team = board.registerNewTeam("team")
                team.addEntry("row")
                team.prefix = "pre"
                objective.getScore("row").score = 42
                val client = client("Alice")
                assertEquals("Hello", client.actionbar)
                client.playerListOpen = true
                assertEquals("Hello", client.playerList!!.header)
                assertEquals("prerow", client.sidebar!!.rows.single().text)
                assertEquals(42, client.sidebar!!.rows.single().score)
                if (version in json) assertEquals("Hello", client.title)
                board.resetScores("row")
                assertEquals(emptyList(), client("Alice").sidebar!!.rows)
                team.unregister()
                objective.unregister()
                assertEquals(null, client("Alice").sidebar)
                val packets = packets("Alice")
                assertEquals(expected.size, packets.size)
                expected.forEachIndexed { index, hex ->
                    val packet = packets[index]
                    assertEquals(hex, packet.id.toString(16) + packet.payload.toHexString(), "packet #${index + 1}")
                }
                if (version in json) {
                    join("Bob")
                    updatePlayer("Alice", ping = 325)
                    disconnect("Bob")
                    val roster = client("Alice").apply { playerListOpen = true }.playerList!!
                    assertEquals(325, roster.columns.single().single().ping)
                }
            }
        }
    }
}
