package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.bukkit.api.announcement
import dev.tarkan.titlemanager.bukkit.api.announcementSchedule
import dev.tarkan.titlemanager.selection.SelectionEntry
import dev.tarkan.titlemanager.selection.SelectionStrategy
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class InstalledAnnouncementTest {
    @Test
    fun `each owner starts independent histories from the same immutable choices`() {
        scenario("1.20.4") {
            val alice = join("Alice")
            val guide = MockBukkit.createMockPlugin("Guide")
            val first = TitleManagerServices.requireFor(guide).announcements
            val second = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Arena")).announcements
            for (strategy in SelectionStrategy.entries) {
                val choices = listOf("Gate", "Lobby").mapTo(mutableListOf()) {
                    SelectionEntry(it, announcement(chat = listOf(it)), 1.0)
                }
                val options = announcementSchedule(
                    TitleManagerDuration.seconds(60),
                    choices,
                    selection = strategy,
                    avoidRepeats = true,
                    seed = 7L,
                )
                choices.clear()
                val a = first.register("tips", options)
                val b = second.register("tips", options)
                a.next()
                val initial = alice.nextMessage()
                assertTrue(initial == "Gate" || initial == "Lobby")
                a.next()
                assertEquals(if (initial == "Gate") "Lobby" else "Gate", alice.nextMessage())
                a.next()
                assertEquals(initial, alice.nextMessage())
                b.next()
                assertEquals(initial, alice.nextMessage())
            }
            val other = second.schedules.getValue("tips")
            alice.server.pluginManager.disablePlugin(guide)
            assertFailsWith<IllegalStateException> { first.broadcast(announcement(title = "Sale")) }
            assertEquals(other, second.schedules["tips"])
        }
    }

    @Test
    fun `queued foregrounds cannot overwrite another connection's session after a reconnect`() {
        val trace = scenario("1.20.4") {
            val alice = join("Alice")
            val bob = join("Bob")
            val owner = MockBukkit.createMockPlugin("Shop")
            val notices = TitleManagerServices.requireFor(owner).announcements
            notices.send(
                listOf(alice, bob, bob),
                announcement(actionbar = "Offer", chat = listOf("Shop"), delay = TitleManagerDuration.ticks(4)),
            )
            advanceTo(1)
            disconnect("Alice")
            val current = join("Alice")
            val combat = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Combat"))
            combat.actionbars.showPersistent(current, "Combat")
            advanceTo(6)
            assertEquals("Combat", client("Alice").actionbar)
            assertEquals(null, current.nextMessage())
            assertEquals("Offer", client("Bob").actionbar)
            assertEquals("Shop", bob.nextMessage())
            assertEquals(null, bob.nextMessage())
            assertFailsWith<IllegalArgumentException> { notices.send(alice, announcement(actionbar = "Old")) }
            assertFailsWith<IllegalArgumentException> { notices.send(listOf(current, alice), announcement(actionbar = "Old")) }
            owner.server.pluginManager.disablePlugin(owner)
            advanceTo(7)
            assertEquals("Combat", client("Alice").actionbar)
            assertEquals(null, client("Bob").actionbar)
            disconnect("Alice")
            disconnect("Bob")
            advanceTo(100)
        }
        assertEquals(HudWork(), trace.work(8L..100))
    }

    @Test
    fun `a pending send after reload still competes for the same foreground`() {
        scenario("1.20.4") {
            val alice = join("Alice")
            val guide = MockBukkit.createMockPlugin("Guide")
            val notices = TitleManagerServices.requireFor(guide).announcements
            val pending = notices.send(alice, announcement(actionbar = "Offer", delay = TitleManagerDuration.ticks(4)))
            advanceTo(1)
            command("tm reload")
            advanceTo(6)
            assertEquals("Offer", client("Alice").actionbar)
            val combat = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Combat"))
            combat.actionbars.showPersistent(alice, "Combat")
            advanceTo(8)
            pending.close()
            guide.server.pluginManager.disablePlugin(guide)
            advanceTo(10)
            assertEquals("Combat", client("Alice").actionbar)
        }
    }

    @Test
    fun `a stall skips obsolete frames while command and installed deliveries keep their activation clocks`() {
        val files = mapOf(
            "advanced.yml" to "usingConfig: true",
            "welcome-title.yml" to "enabled: false",
            "welcome-actionbar.yml" to "enabled: false",
            "player-list.yml" to "enabled: false",
            "sidebar.yml" to "enabled: false",
            "boss-bars.yml" to "enabled: true",
            "announcements.yml" to """
                enabled: false
                messages:
                  notice: {delay: 1s, chat: [Command]}
                  race:
                    title: Hello
                    subtitle: One
                    timings: {fadeIn: 0t, stay: 70t, fadeOut: 0t}
                    delay: 1s
                    chat: [Ready]
                    actionbar: {text: '${'$'}{signal}', delay: 1t, duration: 5t, animationMode: hold}
                    bossBar: {text: Gate, delay: 4t, duration: 4t}
            """.trimIndent(),
        )
        withScenarioFiles(files) { folder ->
            folder.resolve("animations").mkdirs()
            folder.resolve("animations/signal.txt").writeText("[0;20;0]Ready\n[0;20;0]Skip\n[0;20;0]Last")
            for (adapter in listOf(null, "nms-v1_20_R3")) {
                val trace = scenario("1.20.4", folder, adapter = adapter) {
                    val alice = join("Alice", returning = true)
                    val owner = MockBukkit.createMockPlugin("Arena")
                    val notices = TitleManagerServices.requireFor(owner).announcements
                    command("tm ann broadcast -silent notice")
                    notices.send(listOf(alice), "race")
                    val late = join("Late", returning = true)
                    advanceTo(2)
                    assertEquals("Ready", client("Alice").actionbar)
                    assertEquals(null, alice.nextMessage())
                    timing(lagMillis = 2200)
                    advanceTo(3)
                    timing(lagMillis = 0)
                    assertEquals("Last", client("Alice").actionbar)
                    assertTrue(client("Alice").bossBars.isEmpty())
                    assertEquals("Command", alice.nextMessage())
                    assertEquals("Ready", alice.nextMessage())
                    advanceTo(4)
                    assertEquals("Gate", client("Alice").bossBars.single().text)
                    assertEquals("Hello", client("Alice").title)
                    advanceTo(10)
                    assertTrue(client("Alice").bossBars.isEmpty())
                    assertEquals(null, client("Alice").actionbar)
                    assertEquals(null, alice.nextMessage())
                    assertEquals(null, late.nextMessage())
                    assertEquals(emptyList(), packets("Late"))
                    advanceTo(100)
                }
                assertEquals(listOf(2L, 3L, 4L, 4L, 4L, 4L, 7L, 8L), trace.packets.map { it.tick })
                val route = if (adapter == null) "api" else "direct"
                val reference = checkNotNull(javaClass.getResource("/paper/1.20.4-$route.hex")).readText()
                    .lineSequence().take(4).map { it.substringAfter(' ') }.toList()
                val output = trace.packets.map { it.id.toString(16) + it.payload.toHexString() }
                assertEquals(reference.last(), output.first())
                assertEquals(reference.take(3), output.filter { it.take(2) in listOf("64", "63", "61") })
                val bytes = if (adapter == null) 309L else 123L
                assertEquals(HudWork(renders = 5, conversions = 5, scheduled = 11, packets = 8, bytes = bytes), trace.work())
                // The Title job wakes once at the end of its 70-tick stay.
                assertEquals(HudWork(), trace.work(9L..72))
                assertEquals(HudWork(scheduled = 1), trace.work(73L..73))
                assertEquals(HudWork(), trace.work(74L..100))
            }
        }
    }

    @Test
    fun `optional network counts personalize a local group without expanding the audience`() {
        val files = mapOf("advanced.yml" to "usingConfig: false\nusingBungeeCord: true")
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder, integrations = IntegrationResponses(lobbyCount = 37)) {
                val alice = join("Alice")
                val bob = join("Bob")
                val eve = join("Eve")
                val notices = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Lobby")).announcements
                notices.send(
                    listOf(alice, bob),
                    announcement(chat = listOf("%{name}: %{online:lobby}"), delay = TitleManagerDuration.ticks(2)),
                )
                advanceTo(2)
                assertEquals("Alice: 37", alice.nextMessage())
                assertEquals("Bob: 37", bob.nextMessage())
                assertEquals(null, eve.nextMessage())
            }
        }
    }
}
