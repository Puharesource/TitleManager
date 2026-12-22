package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertEquals

class BukkitHandoffTest {
    @Test
    fun `a stalled tick retains only active replacements and preserves other requests`() {
        scenario("1.20.4") {
            val alice = join("Alice")
            val bob = join("Bob")
            advanceTo(1)
            timing(lagMillis = 400)
            api.sendActionbar(bob, "Ready")
            repeat(4096) {
                api.setPlayerListHeaderAndFooter(alice, "Pending $it", "")
                advanceTo(1) // Workers keep running while Bukkit cannot drain handoffs.
            }
            assertEquals(2, pendingHandoffs())
            api.clearPlayerListHeaderAndFooter(alice)
            command("tm msg -fadein=0 -stay=100 -fadeout=0 Alice Quest<nl>Active")
            api.setPlayerListHeaderAndFooter(alice, "Fresh", "")
            advanceTo(2)
            assertEquals("Fresh", client("Alice").apply { playerListOpen = true }.playerList!!.header)
            assertEquals("Quest", client("Alice").title)
            assertEquals("Ready", client("Bob").actionbar)
            assertEquals(0, pendingHandoffs())
        }
    }

    @Test
    fun `a full tick defers live requests and drops superseded waiters`() {
        scenario("1.20.4") {
            capacity(130)
            val group = List(128) { join("Player$it") }
            val alice = join("Alice")
            val bob = join("Bob")
            advanceTo(1)
            val rows = List(15) { "Row $it" }
            for (player in group) api.setSidebar(player, "Stats", rows)
            advanceTo(1)
            assertEquals(2048, pendingHandoffs())
            api.sendActionbar(bob, "Ready")
            repeat(256) {
                api.setPlayerListHeaderAndFooter(alice, "Pending $it", "")
                advanceTo(1)
            }
            api.setPlayerListHeaderAndFooter(alice, "Fresh", "")
            advanceTo(1)
            assertEquals(2048, pendingHandoffs())
            advanceTo(2)
            assertEquals(15, client("Player127").sidebar!!.rows.size)
            assertEquals(null, client("Bob").actionbar)
            assertEquals(2, pendingHandoffs())
            advanceTo(3)
            assertEquals("Fresh", client("Alice").apply { playerListOpen = true }.playerList!!.header)
            assertEquals("Ready", client("Bob").actionbar)
            assertEquals(0, pendingHandoffs())
        }
    }
}
