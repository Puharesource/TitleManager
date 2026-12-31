package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.engine.text.richText
import dev.tarkan.titlemanager.minecraft.hud.title.Title
import dev.tarkan.titlemanager.time.Timing
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import dev.tarkan.titlemanager.text.richText as literal

class InstalledTitleOwnerTest {
    @Test
    fun `a literal Title replaces both formatted lines and keeps placeholder syntax intact`() {
        val trace = scenario("1.20.4") {
            val alice = join("Alice")
            val guide = MockBukkit.createMockPlugin("Guide")
            val first = TitleManagerServices.requireFor(guide).titles
            val second = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Quest")).titles
            val old = first.show(alice, "Hello %{name}", "Guide", Timing.createStatic(2500u))
            advanceTo(2)
            assertEquals("Hello Alice", client("Alice").title)
            assertEquals("Guide", client("Alice").subtitle)
            val current = second.show(alice, literal("%{name}"), Timing(50u, 500u, 50u))
            assertTrue(old.isClosed)
            old.close()
            alice.server.pluginManager.disablePlugin(guide)
            advanceTo(5)
            assertEquals("%{name}", client("Alice").title)
            assertTrue(client("Alice").subtitle.isNullOrEmpty())
            advanceTo(20)
            assertEquals(null, client("Alice").title)
            advanceTo(1200)
            assertEquals(6, packets("Alice").size)
            disconnect("Alice")
            assertTrue(current.isClosed)
        }
        assertEquals(HudWork(), trace.work(21L..1199))
    }

    @Test
    fun `retiring a former owner and expiring on the client cause no server work`() {
        val trace = scenario("1.20.4") {
            val alice = join("Alice")
            val quest = MockBukkit.createMockPlugin("Quest")
            val combat = MockBukkit.createMockPlugin("Combat")
            val first = TitleManagerServices.requireFor(quest)
            val second = TitleManagerServices.requireFor(combat)
            advanceTo(1)
            first.titles.show(alice, Title(richText("Quest")))
            advanceTo(2)
            assertEquals("Quest", client("Alice").title)
            second.titles.show(alice, Title(richText("Combat"), null, 0, 5, 0))
            alice.server.pluginManager.disablePlugin(quest)
            advanceTo(6)
            assertEquals("Combat", client("Alice").title)
            advanceTo(7)
            assertEquals(null, client("Alice").title)
            advanceTo(1200)
            assertEquals(6, packets("Alice").size)
            repeat(16) {
                val player = join("Bob")
                val session = second.titles.show(player, Title(richText("Now")))
                disconnect("Bob")
                assertTrue(session.isClosed)
            }
        }
        assertEquals(HudWork(), trace.work(201L..1199))
    }
}
