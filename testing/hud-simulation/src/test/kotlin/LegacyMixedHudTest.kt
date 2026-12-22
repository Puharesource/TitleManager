package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.ListedPlayer
import dev.tarkan.titlemanager.hud.PlayerList
import kotlin.test.Test
import kotlin.test.assertEquals

class LegacyMixedHudTest {
    private val targets = titleTargets.filter { it.release.protocol in 335..754 }

    private fun reference(version: String): List<String> {
        val capture = if (version == "1.13.2") "1.13" else version
        return checkNotNull(javaClass.getResource("/mixed/$capture.hex")).readText().trim().lines()
    }

    @Test
    @Suppress("DEPRECATION")
    fun `R2 and R3 Spigot API conversions match CraftPlayer captures`() {
        for (version in listOf("1.16.3", "1.16.5")) {
            serverScenario(version) {
                val alice = join("Alice")
                alice.setPlayerListHeaderFooter("Hello", "")
                alice.setPlayerListHeaderFooter("", "")
                assertEquals(reference(version).takeLast(2), packets("Alice").map { it.id.toString(16) + it.payload.toHexString() })
            }
        }
    }

    @Test
    fun `the roster and player list use the target's own direct or API packets`() {
        for (target in targets) {
            scenario(target.version, roster = true) {
                val alice = join("Alice")
                api.setPlayerListHeaderAndFooter(alice, "Hello", "")
                advanceTo(3)
                val client = client("Alice").apply { playerListOpen = true }
                assertEquals(PlayerList("Hello", "", listOf(listOf(ListedPlayer("Alice", 0)))), client.playerList)
                api.clearPlayerListHeaderAndFooter(alice)
                advanceTo(5)
                val expected = reference(target.version)
                assertEquals(listOf(expected.first()) + expected.takeLast(2), packets("Alice").map { it.id.toString(16) + it.payload.toHexString() })
                assertEquals("", client("Alice").apply { playerListOpen = true }.playerList!!.header)
            }
        }
    }

    @Test
    fun `Spigot actionbar replacement matches CraftPlayer and expires after sixty client ticks`() {
        for (target in targets) {
            scenario(target.version) {
                api.sendActionbar(join("Alice"), "Hello")
                advanceTo(1)
                assertEquals(if (target.release.protocol < 735) "§fHello" else "Hello", client("Alice").actionbar)
                command("tm actionbar msg Alice &a&lGo")
                advanceTo(2)
                assertEquals(reference(target.version).slice(1..2), packets("Alice").map { it.id.toString(16).padStart(2, '0') + it.payload.toHexString() })
                assertEquals("§a§lGo", client("Alice").actionbar)
                advanceTo(62)
                assertEquals(null, client("Alice").actionbar)
            }
        }
    }

    @Test
    fun `every Spigot revision from 1_12 to 1_16 delivers the timed title through its selected adapter`() {
        val supported = releases.filter { it.protocol in 335..754 }.mapNotNull { it.revision }.toSet()
        assertEquals(supported, targets.map { it.release.revision }.toSet(), "Missing mixed HUD revisions")
        targets.forEach { runTitle(it.version, "Hello").assertHello() }
    }
}
