package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class CommandDiscoveryTest {
    @Test
    fun `grouped help, parameter completion and denied shortcuts do no HUD work`() {
        val trace = withScenarioFiles(mapOf("config.yml" to "schemaVersion: 1\nmode: api-only")) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                join("Steve")
                val root = checkNotNull(alice.server.getPluginCommand("titlemanager"))
                val permission = "titlemanager.command.title.message"
                val grant = alice.addAttachment(root.plugin, permission, true)
                fun complete(vararg args: String) = root.tabComplete(alice, "tm", args)
                assertContains(commandWithFeedback("tm title", "Alice").message.orEmpty(), "/tm title send Steve Hello")
                assertEquals(listOf("-fadein", "-fadeout"), complete("title", "send", "-f"))
                assertEquals(listOf("Steve"), complete("title", "send", "-stay=60", "S"))
                grant.setPermission(permission, false)
                repeat(5) {
                    assertEquals(emptyList(), complete("title", "send", "-f"))
                    for (path in listOf("title send", "title message", "msg")) {
                        assertContains(commandWithFeedback("tm $path Steve Hello", "Alice").message.orEmpty(), permission)
                    }
                }
                advanceTo(20)
            }
        }
        assertEquals(HudWork(), trace.work())
    }
}
