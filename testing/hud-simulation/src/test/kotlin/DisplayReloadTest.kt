package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DisplayReloadTest {
    @Test
    fun `missing references reject a reload without disturbing idle lists or background keepalives`() {
        val files = mapOf(
            "advanced.yml" to "usingConfig: true",
            "player-list.yml" to "header: Hi\nfooter: Lobby\nworlds: {}",
            "actionbar.yml" to "enabled: true\ntext: Ready",
            "sidebar.yml" to "enabled: false\nworlds: {}",
            "welcome-actionbar.yml" to "enabled: false",
            "welcome-title.yml" to "enabled: false",
        )
        val trace = withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                join("Alice", returning = true)
                advanceTo(5)
                for ((name, source) in listOf(
                    "player-list.yml" to "header: '\${missing}'",
                    "actionbar.yml" to "messages: {reward: {text: '\${missing}'}}",
                )) {
                    val error = assertFailsWith<ConfigurationException> { reload(files + (name to source)) }
                    assertContains(error.message.orEmpty(), name)
                    assertContains(error.message.orEmpty(), "animations/missing.txt")
                }
                val nested = assertFailsWith<ConfigurationException> {
                    reload(
                        files + mapOf(
                            "actionbar.yml" to "enabled: true\ntext: '\${offer}'",
                            "animations/offer.txt" to "[2]\${missing}",
                        ),
                    )
                }
                assertContains(nested.message.orEmpty(), "animations/offer.txt")
                assertContains(nested.message.orEmpty(), "animations/missing.txt")
                advanceTo(45)
                val alice = client("Alice").apply { playerListOpen = true }
                assertEquals("Hi", alice.playerList?.header)
                assertEquals("Ready", alice.actionbar)
            }
        }
        assertEquals(HudWork(), trace.work(6L..45, display = Display.PLAYER_LIST))
        assertEquals(2, trace.work(6L..45, display = Display.ACTIONBAR).packets)
    }
}
