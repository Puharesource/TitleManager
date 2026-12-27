package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.Packet
import dev.tarkan.titlemanager.hud.PlayerList
import dev.tarkan.titlemanager.hud.Sidebar
import dev.tarkan.titlemanager.hud.SidebarRow
import dev.tarkan.titlemanager.time.Timing
import kotlin.test.Test
import kotlin.test.assertEquals

class PaperHudTest {
    @Test
    fun `automatic and forced Paper streams reproduce their own references and the same visible HUD`() {
        for ((version, direct) in mapOf("1.20.2" to "nms-v1_20_R2", "1.20.4" to "nms-v1_20_R3")) {
            for (route in listOf(null, direct)) {
                val trace = scenario(version, adapter = route) {
                    val alice = join("Alice")
                    join("Bob")
                    api.showTitle(alice, "Hello", "One", Timing.createStatic(2500u))
                    advanceTo(1)
                    api.sendActionbar(alice, "Ready")
                    advanceTo(2)
                    api.setPlayerListHeaderAndFooter(alice, "North", "South")
                    advanceTo(3)
                    api.setSidebar(alice, "Stats", listOf("End"))
                    advanceTo(4)
                    assertDisplay("Hello", "One", "Ready", "North", "South")

                    api.showTitle(alice, "Next", "Two", Timing.createStatic(2500u))
                    advanceTo(5)
                    api.sendActionbar(alice, "Go")
                    advanceTo(6)
                    api.setPlayerListHeaderAndFooter(alice, "East", "West")
                    advanceTo(8)
                    assertDisplay("Next", "Two", "Go", "East", "West")

                    api.clearTitle(alice)
                    api.clearTitle(alice) // Closing the same title twice emits no further packets.
                    api.clearActionbar(alice)
                    api.clearPlayerListHeaderAndFooter(alice)
                    api.clearSidebar(alice)
                    val cleared = client("Alice").apply { playerListOpen = true }
                    assertEquals("", cleared.title)
                    assertEquals("", cleared.subtitle)
                    assertEquals(null, cleared.actionbar)
                    assertEquals(PlayerList("", "", emptyList()), cleared.playerList)
                    assertEquals(null, cleared.sidebar)
                    advanceTo(108)
                    assertEquals(null, client("Alice").title)
                    assertEquals(emptyList(), packets("Bob"))
                }
                val path = if (route == null) "api" else "direct"
                val capture = checkNotNull(javaClass.getResource("/paper/$version-$path.hex")).readText().trim().lines()
                // Omit only the two pre-replacement clears. Their bytes must match
                // the explicit clears at tick 8, which remain in the comparison.
                val titleClear = if (route == null) 13..15 else 11..12
                val listClear = if (route == null) 20 else 17
                val finalClears = capture.filter { it.startsWith("8 ") }
                for ((offset, line) in titleClear.withIndex()) {
                    assertEquals(finalClears[offset].replaceFirst("8 ", "4 "), capture[line - 1])
                }
                assertEquals(finalClears[titleClear.count() + 1].replaceFirst("8 ", "6 "), capture[listClear - 1])
                val packets = capture.filterIndexed { index, _ ->
                    index + 1 !in titleClear && index + 1 != listClear
                }.map {
                    val (tick, hex) = it.split(' ')
                    Packet(tick.toLong(), "Alice", hex.take(2).toInt(16), hex.drop(2).hexToByteArray())
                }
                trace.assertMatches(Trace(version, route ?: "bukkit-api", packets, 108))
            }
        }
    }

    private fun Scenario.assertDisplay(title: String, subtitle: String, bar: String, header: String, footer: String) {
        val display = client("Alice").apply { playerListOpen = true }
        assertEquals(title, display.title)
        assertEquals(subtitle, display.subtitle)
        assertEquals(1.0, display.opacity)
        assertEquals(bar, display.actionbar)
        assertEquals(1.0, display.actionbarOpacity)
        assertEquals(PlayerList(header, footer, emptyList()), display.playerList)
        assertEquals(Sidebar("Stats", listOf(SidebarRow("End", 0))), display.sidebar)
    }
}
