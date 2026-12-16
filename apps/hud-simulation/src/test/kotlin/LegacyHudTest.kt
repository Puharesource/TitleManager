package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.ListedPlayer
import dev.tarkan.titlemanager.hud.PlayerList
import dev.tarkan.titlemanager.hud.Sidebar
import dev.tarkan.titlemanager.hud.SidebarRow
import dev.tarkan.titlemanager.time.Timing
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
                    "02072248656c6c6f2202", "47072248656c6c6f22022222", "47022222022222",
                    "38000110920508d5d83eed93d292f193afe7d705416c69636500000000"
                )
                "1.9" -> listOf(
                    "0f107b2274657874223a2248656c6c6f227d02",
                    "48107b2274657874223a2248656c6c6f227d0b7b2274657874223a22227d",
                    "480b7b2274657874223a22227d0b7b2274657874223a22227d",
                    "2d000110920508d5d83eed93d292f193afe7d705416c69636500000000"
                )
                else -> listOf(
                    "0f107b2274657874223a2248656c6c6f227d02",
                    "47107b2274657874223a2248656c6c6f227d0b7b2274657874223a22227d",
                    "470b7b2274657874223a22227d0b7b2274657874223a22227d",
                    "2d000110920508d5d83eed93d292f193afe7d705416c69636500000000"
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

    @Test
    fun `all four HUD surfaces update independently in a single session through Spigot 1_16`() {
        for (target in titleTargets.filter { it.release.protocol < 755 }) {
            fun replay(adapter: String?) = scenario(target.version, adapter = adapter) {
                val alice = join("Alice")
                join("Bob")
                api.showTitle(alice, "First", "One", Timing.createStatic(2500u))
                api.sendActionbar(alice, "Ready")
                api.setPlayerListHeaderAndFooter(alice, "North", "South")
                api.setSidebar(alice, "Stats", listOf("End", "", "End"))
                advanceTo(2)
                val display = client("Alice").apply { playerListOpen = true }
                assertEquals("First", display.title)
                assertEquals("One", display.subtitle)
                assertEquals(if (target.release.protocol in 335..734) "§fReady" else "Ready", display.actionbar)
                assertEquals(PlayerList("North", "South", emptyList()), display.playerList)
                assertEquals(Sidebar("Stats", listOf(
                    SidebarRow("End", 2), SidebarRow("", 1), SidebarRow("End", 0)
                )), display.sidebar)

                command("tm title msg Alice Next<nl>Two")
                command("tm actionbar msg Alice &a&lGo")
                api.setPlayerListHeaderAndFooter(alice, "East", "West")
                api.setSidebar(alice, "Next", listOf("Start"))
                advanceTo(4)
                val next = client("Alice")
                assertEquals("Next", next.title)
                assertEquals("Two", next.subtitle)
                assertEquals("§a§lGo", next.actionbar)
                assertEquals(Sidebar("Next", listOf(SidebarRow("Start", 0))), next.sidebar)
                next.playerListOpen = true
                assertEquals(PlayerList("East", "West", emptyList()), next.playerList)
                next.playerListOpen = false
                next.playerListOpen = true
                assertEquals("West", next.playerList!!.footer)

                api.clearTitle(alice)
                api.clearSidebar(alice)
                api.clearPlayerListHeaderAndFooter(alice)
                advanceTo(6)
                val cleared = client("Alice").apply { playerListOpen = true }
                assertEquals("", cleared.title)
                assertEquals("", cleared.subtitle)
                assertEquals(PlayerList("", "", emptyList()), cleared.playerList)
                assertEquals(null, cleared.sidebar)
                assertEquals("§a§lGo", cleared.actionbar)
                advanceTo(63)
                assertEquals(null, client("Alice").actionbar)
                assertEquals(emptyList(), packets("Bob"))
            }
            val automatic = replay(null)
            replay(target.automatic).assertMatches(automatic)
        }
    }
}
