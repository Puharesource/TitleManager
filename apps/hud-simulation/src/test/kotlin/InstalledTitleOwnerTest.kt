package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.engine.text.richText
import dev.tarkan.titlemanager.minecraft.hud.title.Title
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InstalledTitleOwnerTest {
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
