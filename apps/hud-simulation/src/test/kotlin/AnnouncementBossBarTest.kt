package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.announcer.AnnouncerService
import dev.tarkan.titlemanager.bukkit.api.BossBarOptions
import dev.tarkan.titlemanager.hud.BossBarEffects
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.koin.core.context.GlobalContext
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class AnnouncementBossBarTest {
    private fun settings(announcements: String, bars: String = "") = mapOf(
        "advanced.yml" to "usingConfig: true",
        "welcome-title.yml" to "enabled: false",
        "welcome-actionbar.yml" to "enabled: false",
        "player-list.yml" to "enabled: false",
        "scoreboard.yml" to "enabled: false",
        "boss-bars.yml" to "enabled: true\n" + bars.trimIndent(),
        "announcer.yml" to "enabled: true\n" + announcements.trimIndent(),
    )

    @Test
    fun `manual previews keep their rich Boss bar when scheduling is disabled`() {
        for (enabled in listOf(true, false)) {
            val files = settings("", "textFormat: legacy") + (
                "announcer.yml" to """
                enabled: $enabled
                textFormat: minimessage
                messages:
                  event: {bossBar: {text: "<font:hud:heading>Prize</font>", duration: 1m}}
                """.trimIndent()
                )
            withViewerFiles(files) { folder ->
                scenario("1.20.4", folder) {
                    val alice = join("Alice", returning = true)
                    alice.isOp = true
                    command("tm ann preview event", alice)
                    advanceTo(2)
                    assertEquals("hud:heading", client("Alice").bossBars.single().richText?.runs()?.first()?.style?.font)
                }
            }
        }
    }

    @Test
    fun `a mandatory operator override hides the scheduled event and preserves plugin effects`() {
        withViewerFiles(
            settings(
                """
            schedules:
              race:
                interval: 1h
                initialDelay: 2t
                messages: [{bossBar: event}]
        """,
                """
            maxVisibleBars: 2
            bars:
              event: {type: timed, text: Race, order: 20, duration: 40t, progress: remaining, effects: {playMusic: true}}
              stop: {type: controlled, text: Stop, order: 10, mandatory: true, effects: {darkenSky: true}}
        """,
            ),
        ) { folder ->
            for (version in listOf("1.9", "1.20.4")) {
                scenario(version, folder) {
                    val alice = join("Alice", returning = true)
                    val guide = MockBukkit.createMockPlugin("Guide")
                    api.broadcastBossBar(guide, "event", BossBarOptions("Quest", fog = true))
                    advanceTo(3)
                    val initial = client("Alice").bossBars
                    assertEquals(listOf("Quest", "Race"), initial.map { it.text })
                    assertEquals(BossBarEffects(playMusic = true, fog = true), client("Alice").bossBarEffects)
                    command("tm bb bc -bar=stop")
                    advanceTo(22)
                    val stopped = client("Alice")
                    assertEquals(listOf("Quest", "Stop"), stopped.bossBars.map { it.text })
                    assertEquals(initial.first(), stopped.bossBars.first())
                    assertEquals(BossBarEffects(true, version == "1.9", true), stopped.bossBarEffects)
                    command("tm bb remove stop")
                    val resumed = client("Alice")
                    assertEquals(listOf("Quest", "Race"), resumed.bossBars.map { it.text })
                    assertEquals(0.5f, resumed.bossBars.last().progress)
                    alice.server.pluginManager.disablePlugin(guide)
                    assertEquals("Race", client("Alice").bossBars.single().text)
                    assertEquals(BossBarEffects(false, true, version == "1.9"), client("Alice").bossBarEffects)
                    advanceTo(42)
                    assertEquals(emptyList(), client("Alice").bossBars)
                    assertEquals(BossBarEffects(), client("Alice").bossBarEffects)
                }
            }
        }
    }

    @Test
    fun `a local override shares the scheduled start and deadline without changing the library`() {
        withViewerFiles(
            settings(
                """
            messages:
              reward: {title: Reward, subtitle: Tonight, actionbar: Go, bossBar: bonus}
            schedules:
              notices:
                interval: 1h
                initialDelay: 2t
                messages:
                  - reference: reward
                    bossBar: {text: Sale, color: green, style: segmented-10, progress: remaining, duration: 30s}
        """,
                """
            bars:
              bonus: {type: timed, text: Bonus, duration: 10m, color: blue, progress: elapsed}
        """,
            ),
        ) { folder ->
            scenario("1.20.4", folder) {
                join("Alice", returning = true)
                advanceTo(3)
                assertEquals("Reward", client("Alice").title)
                assertEquals("Go", client("Alice").actionbar)
                val sale = client("Alice").bossBars.single()
                assertEquals("Sale", sale.text)
                assertEquals("GREEN", sale.color)
                assertEquals("SEGMENTED_10", sale.style)
                advanceTo(302)
                join("Late", returning = true)
                assertEquals(null, client("Late").title)
                assertEquals(null, client("Late").actionbar)
                for (name in listOf("Alice", "Late")) assertEquals(0.5f, client(name).bossBars.single().progress)
                advanceTo(602)
                for (name in listOf("Alice", "Late")) assertEquals(emptyList(), client(name).bossBars)
                val original = bossBars.broadcast("bonus")
                val bonus = client("Alice").bossBars.single()
                assertEquals("Bonus", bonus.text)
                assertEquals("BLUE", bonus.color)
                assertEquals("SOLID", bonus.style)
                assertEquals(0f, bonus.progress)
                assertEquals(TitleManagerDuration.minutes(10), original.remaining)
                timing(tps = 1)
                advanceTo(1201)
                assertEquals(TitleManagerDuration.seconds(1), original.remaining)
                advanceTo(1202)
                assertEquals(emptyList(), client("Alice").bossBars)
            }
        }
    }

    @Test
    fun `a private inline bar follows an active Countdown without starting it or widening its audience`() {
        val config = settings(
            """
            messages:
              event:
                bossBar: {text: Clock, progress: {countdown: event, follow: true}}
        """,
        ) + ("countdowns.yml" to "countdowns: {event: {duration: 100t}}")
        withViewerFiles(config) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice", returning = true).apply { isOp = true }
                join("Bob", returning = true)
                command("tm ann preview event", alice)
                advanceTo(2)
                assertEquals(emptyList(), client("Alice").bossBars)
                val event = checkNotNull(countdowns.global("event"))
                event.start()
                advanceTo(50)
                command("tm ann preview event", alice)
                advanceTo(52)
                assertEquals(0.5f, client("Alice").bossBars.single().progress)
                assertEquals(emptyList(), client("Bob").bossBars)
                join("Late", returning = true)
                assertEquals(emptyList(), client("Late").bossBars)
                event.cancel()
                advanceTo(53)
                assertEquals(emptyList(), client("Alice").bossBars)
            }
        }
    }

    @Test
    fun `reload reapplies local overrides to the updated definition and restart waits for the schedule`() {
        fun config(label: String, delay: Int) = settings(
            """
            messages:
              reward: {bossBar: {reference: bonus, color: yellow}}
            schedules:
              notices:
                interval: 1h
                initialDelay: ${delay}t
                messages: [{reference: reward, bossBar: {duration: 20t}}]
        """,
            """
            bars:
              bonus:
                type: timed
                text: $label
                duration: 10m
                progress: remaining
                worlds: {arena: {enabled: false}}
        """,
        )
        withViewerFiles(config("Double", 2)) { folder ->
            scenario("1.20.4", folder) {
                join("Alice", returning = true)
                join("Bob", world = "arena", returning = true)
                advanceTo(12)
                assertEquals(emptyList(), client("Bob").bossBars)
                val before = client("Alice").bossBars.single()
                assertEquals("Double", before.text)
                reload(config("Triple", 40))
                val after = client("Alice").bossBars.single()
                assertEquals(before.id, after.id)
                assertEquals("Triple", after.text)
                assertEquals("YELLOW", after.color)
                assertEquals(0.5f, after.progress)
                advanceTo(22)
                assertEquals(emptyList(), client("Alice").bossBars)
                GlobalContext.get().get<AnnouncerService>().next("notices")
                assertEquals("Triple", client("Alice").bossBars.single().text)
            }
            scenario("1.20.4", folder) {
                join("Alice", returning = true)
                advanceTo(1)
                assertEquals(emptyList(), client("Alice").bossBars)
                advanceTo(3)
                assertEquals("Double", client("Alice").bossBars.single().text)
            }
        }
    }

    @Test
    fun `a local replacement uses the text format of its source and owns its cancellation`() {
        withViewerFiles(
            settings(
                """
            textFormat: minimessage
            schedules:
              original:
                initialDelay: 1t
                interval: 1h
                messages: [{bossBar: event}]
              temporary:
                initialDelay: 4t
                interval: 1h
                messages: [{bossBar: {reference: event, text: "<green><font:hud:heading>Hello %{name}</font></green>"}}]
        """,
                """
            textFormat: legacy
            bars: {event: {type: controlled, text: "&cWelcome"}}
        """,
            ),
        ) { folder ->
            scenario("1.20.4", folder) {
                join("Alice", returning = true)
                advanceTo(2)
                val first = client("Alice").bossBars.single()
                assertEquals("§cWelcome", first.text)
                advanceTo(5)
                val service = GlobalContext.get().get<AnnouncerService>()
                service.cancel("original")
                assertEquals(first.copy(text = "§aHello Alice"), client("Alice").bossBars.single())
                assertEquals("hud:heading", client("Alice").bossBars.single().richText?.runs()?.first()?.style?.font)
                service.cancel("temporary")
                assertEquals(emptyList(), client("Alice").bossBars)
            }
        }
    }

    @Test
    fun `a delayed static inline bar sends just native add and remove while 1_8 keeps the Title`() {
        withViewerFiles(
            settings(
                """
            schedules:
              notices:
                initialDelay: 2t
                interval: 1h
                messages:
                  - title: Quest
                    actionbar: Ready
                    bossBar: {text: Quest, delay: 4t, duration: 200t}
        """,
            ),
        ) { folder ->
            for (version in listOf("1.8.8", "1.9")) {
                scenario(version, folder) {
                    val alice = join("Alice", returning = true).apply { isOp = true }
                    advanceTo(5)
                    assertEquals("Quest", client("Alice").title)
                    assertEquals("Ready", client("Alice").actionbar)
                    assertEquals(emptyList(), client("Alice").bossBars)
                    advanceTo(6)
                    if (version == "1.8.8") {
                        assertEquals(emptyList(), client("Alice").bossBars)
                        command("tm diagnostics", alice)
                        advanceTo(8)
                        assertContains(generateSequence { alice.nextMessage() }.joinToString(), "boss-bar=unavailable")
                    } else {
                        assertEquals("Quest", client("Alice").bossBars.single().text)
                        advanceTo(206)
                        val packets = packets("Alice").filter { it.id == 0x0c }
                        assertEquals(listOf(6L, 206L), packets.map { it.tick })
                        // Independent Spigot 1.9 probe in REFERENCES.md, omitting only the random UUID.
                        val add = "00267b226578747261223a5b7b2274657874223a225175657374227d5d2c2274657874223a22227d3f800000060000"
                        assertEquals(listOf(add, "01"), packets.map { it.payload.toHexString().drop(32) })
                    }
                }
            }
        }
    }
}
