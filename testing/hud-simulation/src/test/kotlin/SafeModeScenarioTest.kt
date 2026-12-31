package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SafeModeScenarioTest {
    @Test
    fun `denied safe mode commands and aliases leave the HUD idle`() {
        // A regular scenario requires an active runtime adapter.
        val trace = serverScenario("1.20.4") {
            checkNotNull(TitleManagerPlugin::class.java.getResourceAsStream("/plugin.yml")).use {
                MockBukkit.loadWith(SafeModePlugin::class.java, it)
            }
            val player = join("Alice")
            val server = player.server as SimulatedServer
            assertTrue(server.dispatchCommand(server.consoleSender, "tm v"))
            assertContains(server.consoleSender.nextMessage().orEmpty(), "safe mode")

            fun denied(argument: String, permission: String) {
                assertTrue(server.dispatchCommand(player, "tm $argument"))
                assertContains(player.nextMessage().orEmpty(), permission)
                assertNull(player.nextMessage())
            }

            denied("diagnostics", "titlemanager.command.diagnostics")
            denied("DiAg", "titlemanager.command.diagnostics")
            denied("version", "titlemanager.command.version")
            denied("v", "titlemanager.command.version")
            denied("reload", "titlemanager.command.reload")
            advanceTo(100)
        }
        assertEquals(HudWork(), trace.work())
    }
}

open class SafeModePlugin : TitleManagerPlugin() {
    override fun onEnable() {
        hudObserver = (server as SimulatedServer).work
        dataFolder.resolve("advanced.yml").writeText("configVersion: []")
        super.onEnable()
    }
}
