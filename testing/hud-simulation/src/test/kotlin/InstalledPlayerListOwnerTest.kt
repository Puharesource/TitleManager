package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class InstalledPlayerListOwnerTest {
    @Test
    fun `replacement and reconnect discard pending updates from the old owner`() {
        val trace = withViewerFiles(mapOf("animations/pulse.txt" to "[4]Blue\n[4]Gold\n")) { folder ->
            scenario("1.20.4", folder) {
                val quest = MockBukkit.createMockPlugin("Quest")
                val arena = MockBukkit.createMockPlugin("Arena")
                val first = TitleManagerServices.requireFor(quest).playerLists
                val second = TitleManagerServices.requireFor(arena).playerLists
                val previous = join("Alice")
                val old = first.show(previous, "Quest", "\${pulse}")
                advanceTo(1)
                val match = second.show(previous, "Arena", "\${pulse}")
                assertTrue(old.isClosed)
                old.close()
                previous.server.pluginManager.disablePlugin(quest)
                advanceTo(7)
                fun view() = client("Alice").apply { playerListOpen = true }.playerList!!
                assertEquals("Arena", view().header)
                assertEquals("Gold", view().footer)
                disconnect("Alice")
                assertTrue(match.isClosed)

                val alice = join("Alice")
                assertEquals(previous.uniqueId, alice.uniqueId)
                val lobby = second.show(alice, "Lobby", "")
                advanceTo(8)
                match.close()
                assertFailsWith<IllegalStateException> { second.show(previous, "Arena", "") }
                api.clearPlayerListHeaderAndFooter(previous)
                advanceTo(20)
                assertEquals("Lobby", view().header)
                assertEquals("", view().footer)
                alice.server.pluginManager.disablePlugin(arena)
                assertTrue(lobby.isClosed)
                assertEquals("", view().header)
                assertEquals(listOf(1L, 2L, 7L, 8L, 20L), packets("Alice").map { it.tick })
                advanceTo(200)
            }
        }
        assertEquals(HudWork(), trace.work(9L..19))
        assertEquals(HudWork(), trace.work(21L..200))
    }

    @Test
    fun `disconnect removes each pending write before Bukkit drains it`() {
        val trace = scenario("1.20.4") {
            val lists = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Quest")).playerLists
            repeat(8) { tick ->
                val player = join("Alice")
                val session = lists.show(player, "Quest", "%{name}")
                advanceTo(tick.toLong())
                assertEquals(1, pendingHandoffs())
                disconnect("Alice")
                assertTrue(session.isClosed)
                assertEquals(0, pendingHandoffs())
                advanceTo(tick + 1L)
            }
            advanceTo(100)
            assertEquals(emptyList(), packets("Alice"))
        }
        assertEquals(HudWork(), trace.work(9L..100))
    }
}
