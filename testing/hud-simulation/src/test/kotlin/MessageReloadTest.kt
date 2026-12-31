package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class MessageReloadTest {
    @Test
    fun `a rejected schema leaves the live HUD idle and a valid alias edit refreshes it`() {
        val settings = mapOf(
            "config.yml" to "schemaVersion: 1",
            "placeholders.yml" to "aliases: {brand: Old}",
            "sidebar.yml" to "enabled: false",
            "player-list.yml" to "header: '%{brand}'\nfooter: Lobby",
            "welcome.yml" to "enabled: false",
        )
        val trace = withScenarioFiles(settings) { folder ->
            scenario("1.20.4", folder) {
                join("Alice")
                advanceTo(5)
                fun header() = client("Alice").apply { playerListOpen = true }.playerList!!.header
                assertEquals("Old", header())
                val jobs = pendingPluginTasks()
                repeat(2) {
                    val error = assertFailsWith<ConfigurationException> { reload(settings + ("config.yml" to "schemaVersion: 2")) }
                    assertContains(error.message.orEmpty(), "schemaVersion")
                    assertEquals(jobs, pendingPluginTasks())
                }
                advanceTo(10)
                assertEquals("Old", header())
                reload(settings + ("placeholders.yml" to "aliases: {brand: New}"))
                advanceTo(15)
                assertEquals("New", header())
                advanceTo(30)
            }
        }
        assertEquals(HudWork(), trace.work(6L..9))
        assertEquals(HudWork(), trace.work(16L..30))
    }

    @Test
    fun `missing animations cannot replace pending visits or scheduled messages`() {
        val settings = mapOf(
            "advanced.yml" to "usingConfig: true",
            "sidebar.yml" to "enabled: false",
            "player-list.yml" to "enabled: false",
            "welcome.yml" to "title: Hello\ndelay: 4t",
            "announcements.yml" to """
                enabled: true
                messages: {shop: {actionbar: Ready}}
                schedules: {news: {interval: 1h, initialDelay: 8t, messages: [shop]}}
            """.trimIndent(),
        )
        val trace = withScenarioFiles(settings) { folder ->
            scenario("1.20.4", folder) {
                join("Alice", returning = true)
                advanceTo(1)
                val jobs = pendingPluginTasks()
                for ((name, invalid) in mapOf(
                    "welcome.yml" to "firstJoin: {variants: {tip: {title: '\${missing}'}}}",
                    "announcements.yml" to "messages: {manual: {actionbar: '\${missing}'}}",
                )) {
                    val error = assertFailsWith<ConfigurationException> { reload(settings + (name to invalid)) }
                    assertContains(error.message.orEmpty(), name)
                    assertEquals(jobs, pendingPluginTasks())
                }
                advanceTo(4)
                assertEquals("Hello", client("Alice").title)
                advanceTo(9)
                assertEquals("Ready", client("Alice").actionbar)
                advanceTo(30)
            }
        }
        assertEquals(HudWork(), trace.work(10L..30))
    }
}
