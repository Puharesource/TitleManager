package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.Announcement
import dev.tarkan.titlemanager.bukkit.api.AnnouncementScheduleOptions
import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.selection.SelectionEntry
import dev.tarkan.titlemanager.time.units.ticks
import org.mockbukkit.mockbukkit.MockBukkit
import java.util.logging.Handler
import java.util.logging.LogRecord
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AnnouncementApiTest {
    private val files = mapOf(
        "advanced.yml" to "usingConfig: true",
        "welcome-title.yml" to "enabled: false",
        "welcome-actionbar.yml" to "enabled: false",
        "player-list.yml" to "enabled: false",
        "scoreboard.yml" to "enabled: false",
        "boss-bars.yml" to "enabled: true\nbars: {shop: {text: Sale, type: controlled}}",
        "announcer.yml" to """
            enabled: false
            messages:
              event: {chat: ['Notice for %{name}'], delay: 2t}
        """.trimIndent(),
    )

    @Test
    fun `named deliveries retain the selected audience with automatic schedules off`() {
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                val bob = join("Bob")
                val notices = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Shop")).announcements
                notices.send(alice, "event")
                val group = mutableListOf(bob, bob)
                notices.send(group, "event")
                group.add(alice)
                notices.broadcast("event")
                val late = join("Late")
                advanceTo(3)
                for (player in listOf(alice, bob)) {
                    repeat(2) { assertEquals("Notice for ${player.name}", player.nextMessage()) }
                    assertNull(player.nextMessage())
                }
                assertNull(late.nextMessage())
                assertFailsWith<IllegalArgumentException> { notices.broadcast("missing") }
            }
        }
    }

    @Test
    fun `cancelling an activation once stops its delayed parts and preserves replacements`() {
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice", returning = true)
                val notices = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Shop")).announcements
                val handle = notices.send(
                    alice,
                    Announcement(
                        title = "Sale",
                        subtitle = "Today",
                        actionbar = "Ready",
                        bossBar = "shop",
                        chat = listOf("Open", "Welcome %{name}"),
                        bossBarDelay = 4.ticks,
                    ),
                )
                advanceTo(2)
                assertEquals("Sale", client("Alice").title)
                assertEquals("Today", client("Alice").subtitle)
                assertEquals("Ready", client("Alice").actionbar)
                assertEquals("Open", alice.nextMessage())
                assertEquals("Welcome Alice", alice.nextMessage())
                notices.broadcast(Announcement(actionbar = "New"))
                assertTrue(handle.cancel())
                assertFalse(handle.cancel())
                advanceTo(6)
                assertEquals("New", client("Alice").actionbar)
                assertTrue(client("Alice").bossBars.isEmpty())
                assertEquals("", client("Alice").title)
                assertNull(alice.nextMessage())
                assertFailsWith<IllegalArgumentException> { notices.send(alice, Announcement()) }
            }
        }
    }

    @Test
    fun `two owners advance independent schedules and remove only their own pending work`() {
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                val shop = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Shop")).announcements
                val guide = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Guide")).announcements
                val options = AnnouncementScheduleOptions(
                    6.ticks,
                    listOf(
                        SelectionEntry("first", Announcement.named("event")),
                        SelectionEntry("second", Announcement(chat = listOf("Finale"))),
                    ),
                )
                val sale = shop.register("ads", options)
                advanceTo(2)
                val tip = guide.register("ads", options)
                assertEquals(4.ticks, sale.remaining)
                assertEquals(6.ticks, tip.remaining)
                assertTrue(sale.pause())
                tip.next()
                advanceTo(4)
                assertEquals("Notice for Alice", alice.nextMessage())
                sale.next()
                assertTrue(sale.isPaused)
                advanceTo(7)
                assertEquals("Notice for Alice", alice.nextMessage())
                assertEquals(6.ticks, sale.remaining)
                assertTrue(sale.resume())
                advanceTo(8)
                assertEquals("Finale", alice.nextMessage())
                assertSame(sale, shop.schedules.getValue("ads"))
                advanceTo(13)
                assertEquals("Finale", alice.nextMessage())
                sale.next()
                val replacement = shop.register("ads", options)
                assertTrue(sale.isClosed)
                sale.close()
                assertSame(replacement, shop.schedules.getValue("ads"))
                tip.close()
                assertTrue(guide.schedules.isEmpty())
                advanceTo(18)
                assertNull(alice.nextMessage())
                advanceTo(21)
                assertEquals("Notice for Alice", alice.nextMessage())
            }
        }
    }

    @Test
    fun `a Java plugin selects weighted whole messages, skipping empty intervals and preserving repeat history`() {
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val owner = MockBukkit.createMockPlugin("Shop")
                val service = TitleManagerServices.requireFor(owner)
                val warnings = mutableListOf<String>()
                owner.logger.addHandler(object : Handler() {
                    override fun publish(record: LogRecord) {
                        warnings += record.message
                    }
                    override fun flush() {}
                    override fun close() {}
                })
                JavaAnnouncementCaller.register(service)
                val alice = join("Alice")
                val bob = join("Bob")
                advanceTo(4)
                for (p in listOf(alice, bob)) assertEquals("Common", p.nextMessage())
                JavaAnnouncementCaller.invite(service, alice)
                advanceTo(6)
                assertEquals("Invite", alice.nextMessage())
                assertNull(bob.nextMessage())
                advanceTo(10)
                for (p in listOf(alice, bob)) assertEquals("Notice for ${p.name}", p.nextMessage())
                assertEquals(1, warnings.count { "offers" in it && "weights" in it })
            }
        }
    }

    @Test
    fun `owner disable retires its handles, delayed messages and displays without touching another owner`() {
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                val shop = MockBukkit.createMockPlugin("Shop")
                val first = TitleManagerServices.requireFor(shop).announcements
                val second = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Guide")).announcements
                val options = AnnouncementScheduleOptions(
                    4.ticks,
                    listOf(
                        SelectionEntry("notice", Announcement(reference = "event", bossBar = "shop", bossBarDelay = 0.ticks)),
                    ),
                    0.ticks,
                )
                val sale = first.register("ads", options)
                val tip = second.register("ads", options)
                val pending = first.send(alice, "event")
                first.broadcast(Announcement(actionbar = "Active", title = "Sale"))
                advanceTo(1)
                assertEquals(2, client("Alice").bossBars.size)
                alice.server.pluginManager.disablePlugin(shop)
                assertTrue(sale.isClosed)
                assertFalse(tip.isClosed)
                assertFalse(pending.cancel())
                assertFailsWith<IllegalStateException> { first.send(alice, "event") }
                advanceTo(7)
                assertEquals(1, client("Alice").bossBars.size)
                assertEquals("", client("Alice").title)
                assertNull(client("Alice").actionbar)
                repeat(2) { assertEquals("Notice for Alice", alice.nextMessage()) }
                assertNull(alice.nextMessage())
            }
        }
    }

    @Test
    fun `invalid replacements leave the active registration untouched`() {
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val notices = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Shop")).announcements
                val event = SelectionEntry("intro", Announcement.named("event"))
                val existing = notices.register("offers", AnnouncementScheduleOptions(4.ticks, listOf(event)))
                fun reject(id: String, interval: Long, vararg entries: SelectionEntry<Announcement>) {
                    assertFailsWith<IllegalArgumentException> {
                        notices.register(id, AnnouncementScheduleOptions(interval.ticks, entries.toList()))
                    }
                    assertSame(existing, notices.schedules.getValue("offers"))
                }
                reject("offers", 0, event)
                reject("offers", 2)
                reject("offers", 2, event, event)
                reject("offers", 2, SelectionEntry("unknown", Announcement.named("missing")))
                reject("bad name", 2, event)
            }
        }
    }

    @Test
    fun `reload preserves a plugin schedule clock and history while updating its next named choice`() {
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                val notices = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Shop")).announcements
                val handle = notices.register(
                    "offers",
                    AnnouncementScheduleOptions(
                        5.ticks,
                        listOf(
                            SelectionEntry("intro", Announcement(chat = listOf("Intro"))),
                            SelectionEntry("event", Announcement.named("event")),
                        ),
                        0.ticks,
                    ),
                )
                assertEquals("Intro", alice.nextMessage())
                notices.send(alice, "event")
                advanceTo(1)
                reload(files + ("announcer.yml" to "messages: {event: {chat: [Revised]}}"))
                assertFalse(handle.isClosed)
                assertEquals(4.ticks, handle.remaining)
                advanceTo(5)
                assertEquals("Notice for Alice", alice.nextMessage())
                assertEquals("Revised", alice.nextMessage())
                notices.send(alice, "event")
                assertEquals("Revised", alice.nextMessage())
                reload(files + ("announcer.yml" to "enabled: false"))
                assertTrue(handle.isClosed)
            }
        }
    }
}
