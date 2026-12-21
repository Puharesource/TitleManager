package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.ListedPlayer
import dev.tarkan.titlemanager.hud.PlayerList
import kotlin.test.Test
import kotlin.test.assertEquals

class LegacyHudTest {
    @Test
    fun `every direct revision through 1_11 automatically delivers Hello with the matching build`() {
        val supported = releases.filter { it.protocol < 335 }.mapNotNull { it.revision }.toSet()
        val verified = titleTargets.filter { it.release.protocol < 335 }
        assertEquals(supported, verified.map { it.release.revision }.toSet(), "Missing legacy HUD revisions")
        verified.forEach { runTitle(it.version, "Hello").assertHello() }
    }

    @Test
    fun `the roster and direct text packets match independent Spigot captures`() {
        for (target in titleTargets.filter { it.release.protocol < 335 }) {
            val (chat, header, clear, add) = when (target.version) {
                "1.8", "1.8.3", "1.8.8" -> listOf(
                    "02072248656c6c6f2202",
                    "47072248656c6c6f22022222",
                    "47022222022222",
                    "38000110920508d5d83eed93d292f193afe7d705416c69636500000000",
                )

                "1.9" -> listOf(
                    "0f107b2274657874223a2248656c6c6f227d02",
                    "48107b2274657874223a2248656c6c6f227d0b7b2274657874223a22227d",
                    "480b7b2274657874223a22227d0b7b2274657874223a22227d",
                    "2d000110920508d5d83eed93d292f193afe7d705416c69636500000000",
                )

                else -> listOf(
                    "0f107b2274657874223a2248656c6c6f227d02",
                    "47107b2274657874223a2248656c6c6f227d0b7b2274657874223a22227d",
                    "470b7b2274657874223a22227d0b7b2274657874223a22227d",
                    "2d000110920508d5d83eed93d292f193afe7d705416c69636500000000",
                )
            }
            scenario(target.version, roster = true) {
                val alice = join("Alice")
                api.sendActionbar(alice, "Hello")
                advanceTo(1)
                api.setPlayerListHeaderAndFooter(alice, "Hello", "")
                advanceTo(3)
                val display = client("Alice").apply { playerListOpen = true }
                assertEquals("Hello", display.actionbar)
                assertEquals(PlayerList("Hello", "", listOf(listOf(ListedPlayer("Alice", 0)))), display.playerList)
                api.clearPlayerListHeaderAndFooter(alice)
                advanceTo(61)
                assertEquals(null, client("Alice").actionbar)
                assertEquals("", client("Alice").apply { playerListOpen = true }.playerList!!.header)
                assertEquals(listOf(add, chat, header, clear), packets("Alice").map { it.id.toString(16).padStart(2, '0') + it.payload.toHexString() })
            }
        }
    }
}
