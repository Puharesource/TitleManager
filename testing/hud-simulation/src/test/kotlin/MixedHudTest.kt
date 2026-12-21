package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.PlayerList
import dev.tarkan.titlemanager.hud.Sidebar
import dev.tarkan.titlemanager.hud.SidebarRow
import dev.tarkan.titlemanager.time.Timing
import kotlin.test.Test
import kotlin.test.assertEquals

class MixedHudTest {
    @Test
    fun `direct and API HUD messages update independently in a single session`() {
        for (target in titleTargets) {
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
                assertEquals(
                    Sidebar(
                        "Stats",
                        listOf(
                            SidebarRow("End", 2),
                            SidebarRow("", 1),
                            SidebarRow("End", 0),
                        ),
                    ),
                    display.sidebar,
                )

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
            for (alternative in target.adapters - target.automatic) {
                val forced = replay(alternative)
                replay(alternative).assertMatches(forced)
            }
        }
    }
}
