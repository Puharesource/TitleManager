package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class MetricsScenarioTest {
    @Test
    fun `disabled metrics stay off through reload without waking a static HUD`() {
        val files = mapOf(
            "config.yml" to "schemaVersion: 1",
            "welcome.yml" to "enabled: false",
            "player-list.yml" to "header: Ready\nfooter: Lobby",
            "sidebar.yml" to "enabled: false",
        )
        val trace = withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                join("Alice")
                advanceTo(5)
                repeat(3) {
                    val sender = simulation.executeConsole("titlemanager", "diagnostics").sender
                    assertContains(generateSequence { sender.nextMessage() }.joinToString(), "Metrics=disabled (bStats)")
                    reload(files)
                }
                advanceTo(105)
                assertEquals("Ready", client("Alice").apply { playerListOpen = true }.playerList?.header)
                assertEquals(0, placeholderRequests)
                assertEquals(0, balanceRequests)
            }
        }
        assertEquals(HudWork(), trace.work(6L..105))
    }
}
