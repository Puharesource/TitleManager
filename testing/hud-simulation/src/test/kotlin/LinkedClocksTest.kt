package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private val examples = File(System.getProperty("hudExamples"), "linked-clocks")
internal val linkedClocks = mapOf(
    "advanced.yml" to "usingConfig: true",
    "welcome-title.yml" to "enabled: false",
    "welcome-actionbar.yml" to "enabled: false",
    "player-list.yml" to "enabled: false",
    "sidebar.yml" to "enabled: false",
    "countdowns.yml" to examples.resolve("countdowns.yml").readText(),
    "boss-bars.yml" to examples.resolve("boss-bars.yml").readText(),
)

class LinkedClocksTest {
    @Test
    fun `reloads preserve both clocks and leave a single delivery per change`() {
        val trace = withScenarioFiles(linkedClocks) { folder ->
            scenario("1.20.4", folder) {
                join("Alice", returning = true)
                timing(tps = 10)
                advanceTo(5)
                val jobs = pendingPluginTasks()
                repeat(3) { reload(linkedClocks) }
                val broken = "countdowns: {game: {duration: 80, onComplete: {title: '\${missing}' }}, real: {duration: 4s}}"
                assertFailsWith<ConfigurationException> { reload(linkedClocks + ("countdowns.yml" to broken)) }
                advanceTo(20)
                assertEquals(jobs, pendingPluginTasks())
                assertEquals(listOf("Real 2s", "Game 3s"), client("Alice").bossBars.map { it.text })
                assertEquals(listOf(0.5f, 0.75f), client("Alice").bossBars.map { it.progress })
                advanceTo(40)
                assertEquals("Game 2s", client("Alice").bossBars.single().text)
                advanceTo(80)
                assertEquals(emptyList(), client("Alice").bossBars)
                advanceTo(100)
            }
        }
        assertEquals(2, trace.work(21L..21).packets)
        assertEquals(HudWork(), trace.work(81L..100, display = Display.BOSS_BAR))
    }
}
