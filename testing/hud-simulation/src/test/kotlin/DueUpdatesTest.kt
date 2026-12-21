package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertEquals

class DueUpdatesTest {
    @Test
    fun `one queued Bukkit callback delivers all ready rows and player lists`() {
        val trace = scenario("1.20.4") {
            val players = listOf(join("Alice"), join("Bob"))
            advanceTo(3)
            val baseline = pendingPluginTasks()
            for (player in players) {
                api.setSidebar(player, "Stats", listOf("News", "Rules"))
                api.setPlayerListHeaderAndFooter(player, "Welcome", "Lobby")
            }
            advanceTo(3) // Let workers post all ready updates before the next Bukkit turn.
            assertEquals(1, pendingPluginTasks() - baseline)
            assertEquals(8, pendingHandoffs())
            advanceTo(4)
            assertEquals(baseline, pendingPluginTasks())
            assertEquals(0, pendingHandoffs())
            for (player in players) {
                val view = client(player.name).apply { playerListOpen = true }
                assertEquals("Welcome", view.playerList!!.header)
                assertEquals("Stats", view.sidebar!!.title)
                assertEquals(listOf("Rules", "News"), view.sidebar!!.rows.map { it.text })
            }
            advanceTo(100)
        }
        assertEquals(HudWork(), trace.work(5L..100))
    }

    @Test
    fun `same deadline updates survive cancellation of a peer and stay quiet between frames`() {
        val trace = withViewerFiles(mapOf("animations/pulse.txt" to "[4]Blue\n[4]Gold\n")) { folder ->
            scenario("1.20.4", folder) {
                val text = "\${pulse}"
                for (name in listOf("Alice", "Bob", "Carol")) {
                    val player = join(name)
                    api.setPlayerListHeaderAndFooter(player, text, text)
                    api.setSidebar(player, text, listOf(text, text))
                }
                advanceTo(3)
                disconnect("Bob")
                advanceTo(5)
                for (name in listOf("Alice", "Carol")) {
                    assertEquals("Blue", client(name).sidebar!!.title)
                }
                advanceTo(6)
                for (name in listOf("Alice", "Carol")) {
                    val view = client(name).apply { playerListOpen = true }
                    assertEquals("Gold", view.playerList!!.header)
                    assertEquals("Gold", view.playerList!!.footer)
                    assertEquals("Gold", view.sidebar!!.title)
                    assertEquals(listOf("Gold", "Gold"), view.sidebar!!.rows.map { it.text })
                }
            }
        }
        assertEquals(HudWork(), trace.work(5L..6, "Bob"))
        assertEquals(List(8) { 6L }, trace.packets.filter { it.tick > 4 }.map { it.tick })
        // A settled frame, debounce and Bukkit delivery for both displays.
        assertEquals(6, trace.work(2L..6, "Alice").scheduled)
    }
}
