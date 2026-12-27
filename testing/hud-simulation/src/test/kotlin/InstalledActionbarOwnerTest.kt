package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class InstalledActionbarOwnerTest {
    @Test
    fun `old connections cannot silence replace or clear a combat warning`() {
        val trace = scenario("1.20.4") {
            val quest = MockBukkit.createMockPlugin("Quest")
            val guide = TitleManagerServices.requireFor(quest).actionbars
            val combat = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Combat")).actionbars
            val previous = join("Alice")
            val old = guide.suspendFor(previous)
            val notice = guide.showPersistent(previous, "Quest")
            advanceTo(1)
            command("tm reload")
            disconnect("Alice")
            assertTrue(notice.isClosed)

            val alice = join("Alice")
            assertEquals(previous.uniqueId, alice.uniqueId)
            val silence = combat.suspendFor(alice)
            combat.showPersistent(alice, "Combat")
            advanceTo(2)
            old.close()
            notice.close()
            assertFailsWith<IllegalStateException> { guide.suspendFor(previous) }
            assertFailsWith<IllegalStateException> { guide.send(previous, "Quest") }
            api.clearActionbar(previous)
            alice.server.pluginManager.disablePlugin(quest)
            assertEquals(emptyList(), packets("Alice"))
            silence.close()
            advanceTo(22)
            assertEquals("Combat", client("Alice").actionbar)
            assertEquals(listOf(2L, 22L), packets("Alice").map { it.tick })
            disconnect("Alice")
            repeat(8) { visit ->
                val returning = join("Alice")
                val pause = combat.suspendFor(returning)
                val session = combat.showPersistent(returning, "Combat")
                advanceTo(23L + visit)
                disconnect("Alice")
                assertTrue(session.isClosed)
                pause.close()
            }
            advanceTo(230)
        }
        assertEquals(HudWork(), trace.work(31L..230))
    }
}
