package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.bukkit.configuration.convertWelcomeOffline
import dev.tarkan.titlemanager.hud.ActionbarPacket
import dev.tarkan.titlemanager.hud.TitlePacket
import org.junit.jupiter.api.io.TempDir
import org.mockbukkit.mockbukkit.MockBukkit
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WelcomeScenarioTest {
    @Test
    fun `split welcome delays use separate clocks while phases stay on the client`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome-title.yml").writeText("delay: 20\ntitle: Ready\nfadeIn: 4t\nstay: 3s\nfadeOut: 0t")
        folder.resolve("welcome-actionbar.yml").writeText("delay: 1s\ntitle: Hello")
        val trace = scenario("1.20.4", folder) {
            timing(tps = 10)
            join("Alice", returning = true)
            advanceTo(11)
            assertEquals("Hello", client("Alice").actionbar)
            advanceTo(19)
            assertEquals(null, client("Alice").title)
            advanceTo(21)
            assertEquals("Ready", client("Alice").title)
            assertEquals(TitlePacket.Times(4, 60, 0), decoded("Alice").filterIsInstance<TitlePacket.Times>().single())
            advanceTo(100)
        }
        // The split Title animation completes once, without resampling or sending another frame.
        assertEquals(HudWork(scheduled = 1), trace.work(22L..100, display = Display.TITLE))
    }

    @Test
    fun `reconnecting restores the visible bar and history but never starts the previous delayed part`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("boss-bars.yml").writeText("enabled: true")
        folder.resolve("welcome.yml").writeText(
            """
            selection: sequential
            variants:
              guide: {bossBar: {text: Guide, duration: 60t}, actionbar: {text: Old, delay: 4t}}
              news: {title: News, delay: 6t}
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            join("Alice")
            advanceTo(1)
            assertEquals("Guide", client("Alice").bossBars.single().text)
            disconnect("Alice")
            join("Alice")
            advanceTo(6)
            assertEquals("Guide", client("Alice").bossBars.single().text)
            assertEquals(null, client("Alice").actionbar)
            assertEquals(null, client("Alice").title)
            advanceTo(7)
            assertEquals("News", client("Alice").title)
        }
    }

    @Test
    fun `cancelled visits do no placeholder work and partial visits advance only their own player`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText(
            """
            selection: sequential
            delay: 4t
            variants:
              help: {title: Help, actionbar: {text: 'Help %{papi:hud_rank}', delay: 8t}}
              news: {title: News, actionbar: {text: 'News %{papi:hud_rank}', delay: 8t}}
            """.trimIndent(),
        )
        val names = (1..32).map { "Visitor$it" }
        val ranks = names.associateWith { "Rank$it" }
        val trace = scenario("1.20.4", folder, integrations = IntegrationResponses(ranks = ranks)) {
            capacity(names.size)
            val baseline = pendingPluginTasks()
            repeat(3) { round ->
                names.forEach { join(it, returning = true) }
                advanceTo(round + 1L)
                names.forEach { disconnect(it) }
            }
            names.forEach { join(it) }
            advanceTo(6)
            names.drop(16).forEach { changeWorld(it, "quiet") }
            advanceTo(7)
            command("tm reload")
            advanceTo(12)
            assertEquals(0, placeholderRequests)
            names.forEach { disconnect(it) }
            names.reversed().forEach { join(it) }
            advanceTo(20)
            names.forEachIndexed { index, name ->
                val expected = if (index < 16) "News" else "Help"
                assertEquals(expected, client(name).title)
                assertEquals("$expected Rank$name", client(name).actionbar)
            }
            advanceTo(520)
            assertEquals(32, placeholderRequests)
            names.forEachIndexed { index, name ->
                val sent = packets(name).zip(decoded(name)).filter { (_, part) ->
                    part is ActionbarPacket || (part is TitlePacket.Title && part.text.isNotEmpty())
                }
                val expected = if (index < 16) listOf(7L, 16L, 20L) else listOf(16L, 20L)
                assertEquals(expected, sent.map { it.first.tick }, name)
            }
            names.forEach { disconnect(it) }
            advanceTo(522)
            assertEquals(0, pendingHandoffs())
            assertEquals(baseline, pendingPluginTasks())
        }
        assertEquals(HudWork(), trace.work(0L..6, display = Display.TITLE))
        assertEquals(
            HudWork(renders = 64, conversions = 64, scheduled = 32, packets = 96, bytes = 1536),
            trace.work(16L..16, display = Display.TITLE),
        )
        assertEquals(HudWork(), trace.work(17L..520, display = Display.TITLE))
    }

    @Test
    fun `a first visit matches the independent Title capture on every supported adapter`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText(
            """
            timings: {fadeIn: 0t, stay: 70t, fadeOut: 0t}
            firstJoin:
              variants:
                hello: {title: Hello}
            """.trimIndent(),
        )
        for (target in titleTargets) {
            for (adapter in target.adapters) {
                scenario(target.version, folder, adapter = adapter) {
                    join("Alice")
                    advanceTo(1)
                }.assertHello()
            }
        }
    }

    @Test
    fun `conversion keeps disabled displays separate from first visits and exact world fallbacks`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome-title.yml").writeText(
            """
            enabled: false
            firstJoin: {title: "", subtitle: First, delayMilliseconds: 150, fadeIn: 4, stay: 60, fadeOut: 0}
            worlds:
              Arena: {title: Enter, subtitle: "", delayMilliseconds: 100}
              quiet: {enabled: false}
            """.trimIndent(),
        )
        folder.resolve("welcome-actionbar.yml").writeText(
            """
            title: Default
            delayMilliseconds: 300
            duration: 5t
            firstJoin: {enabled: false}
            worlds:
              quiet: {enabled: false}
            """.trimIndent(),
        )
        val result = convertWelcomeOffline(folder.toPath(), apply = true)
        assertEquals(0, result.exitCode, result.errors.joinToString())
        scenario("1.20.4", folder) {
            join("Alice", world = "Arena")
            join("Bob", world = "Arena", returning = true)
            join("Chris", world = "arena", returning = true)
            join("Dee", world = "quiet", returning = true)
            advanceTo(6)
            assertEquals(listOf(3L, 3L, 3L), packets("Alice").map { it.tick })
            assertEquals(TitlePacket.Times(4, 60, 0), decoded("Alice").filterIsInstance<TitlePacket.Times>().single())
            assertEquals("First", client("Alice").subtitle)
            assertEquals(listOf(2L, 2L, 2L, 6L), packets("Bob").map { it.tick })
            assertEquals("Enter", client("Bob").title)
            assertEquals("Default", client("Bob").actionbar)
            assertEquals(listOf(6L), packets("Chris").map { it.tick })
            assertEquals(emptyList(), packets("Dee"))
            advanceTo(11)
            assertEquals(null, client("Bob").actionbar)
            changeWorld("Dee", "Arena")
            advanceTo(40)
            assertEquals(listOf(13L, 13L, 13L), packets("Dee").map { it.tick })
            assertEquals("Enter", client("Dee").title)
            assertEquals(null, client("Alice").actionbar)
        }
    }

    @Test
    fun `preferences narrow a visit at selection and again when each part is due`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("boss-bars.yml").writeText("enabled: true")
        folder.resolve("welcome.yml").writeText(
            """
            worlds:
              arena:
                selection: sequential
                delay: 4t
                variants:
                  guide: {bossBar: {text: Guide}}
                  help: {title: Hello, actionbar: Ready, bossBar: {text: Help}}
                  news: {actionbar: News}
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            val alice = join("Alice").apply { isOp = true }
            val bob = join("Bob").apply { isOp = true }
            for (player in listOf(alice, bob)) {
                command("tm bossbar toggle", player)
                changeWorld(player.name, "arena")
            }
            advanceTo(2)
            command("tm toggle welcome-title", alice)
            command("tm toggle bossbar", alice)
            command("tm toggle welcome-actionbar", bob)
            advanceTo(5)
            assertEquals(null, client("Alice").title)
            assertEquals("Ready", client("Alice").actionbar)
            assertEquals(emptyList(), client("Alice").bossBars)
            assertEquals("Hello", client("Bob").title)
            assertEquals(null, client("Bob").actionbar)
            assertEquals(emptyList(), client("Bob").bossBars)
            changeWorld("Alice", "world")
            changeWorld("Alice", "arena")
            advanceTo(10)
            assertEquals("News", client("Alice").actionbar)
        }
    }

    @Test
    fun `reload before and between deliveries keeps visible lifetimes and only counts a partial visit`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("boss-bars.yml").writeText("enabled: true")
        folder.resolve("welcome.yml").writeText(
            """
            selection: sequential
            variants:
              help:
                delay: 6t
                title: Later
                actionbar: {text: Ready, delay: 2t, duration: 10t}
                bossBar: {text: Guide, delay: 2t, duration: 10t}
              news: {title: News}
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            advanceTo(2)
            join("Bob", returning = true)
            advanceTo(3)
            command("tm reload")
            advanceTo(11)
            assertEquals(emptyList(), packets("Bob"))
            assertEquals(null, client("Alice").title)
            assertEquals("Ready", client("Alice").actionbar)
            assertEquals("Guide", client("Alice").bossBars.single().text)
            advanceTo(12)
            assertEquals(null, client("Alice").actionbar)
            assertEquals(emptyList(), client("Alice").bossBars)
            for (name in listOf("Alice", "Bob")) {
                disconnect(name)
                join(name)
            }
            advanceTo(14)
            assertEquals("News", client("Alice").title)
            assertEquals("Ready", client("Bob").actionbar)
        }
    }

    @Test
    fun `a suspended Welcome Actionbar can resume only during its original visit`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText(
            """
            selection: sequential
            variants:
              help: {actionbar: {text: Ready, duration: 20t}}
              news: {title: News}
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            val guide = MockBukkit.createMockPlugin("Guide")
            val names = listOf("Alice", "Bob", "Cara")
            val holds = names.associateWith { TitleManagerServices.requireFor(guide).actionbars.suspendFor(join(it, returning = true)) }
            advanceTo(2)
            changeWorld("Alice", "away")
            holds.getValue("Alice").close()
            holds.getValue("Bob").close()
            assertEquals(null, client("Alice").actionbar)
            assertEquals("Ready", client("Bob").actionbar)
            command("tm reload")
            holds.getValue("Cara").close()
            advanceTo(4)
            assertEquals(null, client("Cara").actionbar)
            assertEquals("Ready", client("Bob").actionbar)
            for (name in names) {
                disconnect(name)
                join(name)
            }
            advanceTo(6)
            assertEquals("Ready", client("Alice").actionbar)
            assertEquals("News", client("Bob").title)
            assertEquals("Ready", client("Cara").actionbar)
        }
    }

    @Test
    fun `leaving or reloading discards a covered Welcome bar before it can count`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("boss-bars.yml").writeText(
            """
            enabled: true
            maxVisibleBars: 1
            bars:
              alert:
                type: timed
                text: Alert
                mandatory: true
                duration: 7t
                worlds:
                  away: {enabled: false}
                  silent: {enabled: false}
            """.trimIndent(),
        )
        folder.resolve("welcome.yml").writeText(
            """
            selection: sequential
            variants:
              help: {bossBar: {text: Guide, duration: 20t}}
              news: {title: News}
            worlds:
              silent: {enabled: false}
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            val names = listOf("Alice", "Bob", "Cara")
            bossBars.broadcast("alert")
            names.forEach { join(it, returning = true) }
            advanceTo(2)
            names.forEach { assertEquals("Alert", client(it).bossBars.single().text) }

            changeWorld("Alice", "away")
            assertEquals(emptyList(), client("Alice").bossBars)
            disconnect("Bob")
            join("Bob", world = "silent")
            assertEquals(emptyList(), client("Bob").bossBars)
            command("tm reload")
            advanceTo(8)
            for (name in names) {
                assertEquals(emptyList(), client(name).bossBars)
                disconnect(name)
                join(name)
            }
            advanceTo(10)
            names.forEach { assertEquals("Guide", client(it).bossBars.single().text) }
        }
    }

    @Test
    fun `returning to the original world cannot revive its delayed join greeting`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText(
            """
            selection: sequential
            delay: 5t
            variants:
              start: {title: Hello}
              next: {title: News}
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            advanceTo(1)
            changeWorld("Alice", "unconfigured")
            changeWorld("Alice", "world")
            advanceTo(6)
            assertEquals(emptyList(), packets("Alice"))
            disconnect("Alice")
            join("Alice")
            advanceTo(11)
            assertEquals("Hello", client("Alice").title)
        }
    }

    @Test
    fun `a local Boss bar label keeps the Welcome format when replacing a legacy library bar`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true\ntextFormat: legacy")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("boss-bars.yml").writeText(
            """
            enabled: true
            bars: {event: {type: timed, text: "&cContest", duration: 1m}}
            """.trimIndent(),
        )
        folder.resolve("welcome.yml").writeText(
            """
            textFormat: minimessage
            firstJoin:
              delay: 2t
              title: "<aqua>Welcome %{name}</aqua>"
              actionbar: "<green>Ready</green>"
              bossBar:
                reference: event
                text: "<yellow><font:hud:heading>Prize</font></yellow>"
                duration: 4t
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            bossBars.broadcast("event")
            join("Alice", returning = false)
            val original = client("Alice").bossBars.single()
            assertEquals("§cContest", original.text)
            advanceTo(2)
            val replacement = client("Alice").bossBars.single()
            assertEquals(original.id, replacement.id)
            assertEquals("§bWelcome Alice", client("Alice").title)
            assertEquals("§aReady", client("Alice").actionbar)
            assertEquals("§ePrize", replacement.text)
            assertEquals("hud:heading", replacement.richText?.runs()?.first()?.style?.font)
            advanceTo(6)
            assertEquals(original, client("Alice").bossBars.single())
        }
    }

    @Test
    fun `a covered named Boss bar advances history only when revealed before cancellation`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("boss-bars.yml").writeText(
            """
            enabled: true
            textFormat: legacy
            maxVisibleBars: 1
            bars:
              alert: {type: timed, text: Alert, mandatory: true, duration: 7t}
              guide: {type: timed, text: "&aGuide", duration: 4t, progress: remaining}
            """.trimIndent(),
        )
        folder.resolve("welcome.yml").writeText(
            """
            selection: sequential
            textFormat: minimessage
            variants:
              help: {bossBar: {reference: guide, delay: 1t}, title: Later, delay: 20t}
              news: {actionbar: "<green>News</green>"}
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            bossBars.broadcast("alert")
            join("Alice", returning = true)
            advanceTo(5)
            assertEquals("Alert", client("Alice").bossBars.single().text)
            disconnect("Alice")
            join("Alice")
            advanceTo(7)
            val bar = client("Alice").bossBars.single()
            assertEquals("§aGuide", bar.text)
            assertEquals(0.75f, bar.progress)
            disconnect("Alice")
            join("Alice")
            advanceTo(30)
            assertEquals("§aNews", client("Alice").actionbar)
            assertEquals(null, client("Alice").title)
            assertEquals(emptyList(), client("Alice").bossBars)
        }
    }

    @Test
    fun `a delayed Boss bar belongs to the visitor and unavailable bars leave the other parts intact`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("boss-bars.yml").writeText("enabled: true")
        folder.resolve("welcome.yml").writeText(
            """
            worlds:
              arena:
                selection: sequential
                variants:
                  intro:
                    delay: 1s
                    title: Hello
                    subtitle: One
                    actionbar: Ready
                    bossBar: {text: Quest, delay: 3t, duration: 10t}
                  other: {title: Different}
            """.trimIndent(),
        )
        for (version in listOf("1.8.8", "1.9")) {
            scenario(version, folder) {
                timing(tps = 10)
                join("Alice")
                join("Bob")
                advanceTo(5)
                changeWorld("Alice", "arena")
                advanceTo(15)
                assertEquals("Hello", client("Alice").title)
                assertEquals("One", client("Alice").subtitle)
                assertEquals("Ready", client("Alice").actionbar)
                assertEquals(emptyList(), packets("Bob"))
                if (version == "1.9") {
                    assertEquals("Quest", client("Alice").bossBars.single().text)
                    advanceTo(18)
                    assertEquals(emptyList(), client("Alice").bossBars)
                    val packets = packets("Alice").filter { it.id == 0x0c }
                    assertEquals(listOf(8L, 18L), packets.map { it.tick })
                    // Spigot 1.9 probe in REFERENCES.md, omitting only the random UUID.
                    val add = "00267b226578747261223a5b7b2274657874223a225175657374227d5d2c2274657874223a22227d3f800000060000"
                    assertEquals(listOf(add, "01"), packets.map { it.payload.toHexString().drop(32) })
                } else {
                    assertEquals(emptyList(), client("Alice").bossBars)
                    val warning = hudWarning.orEmpty()
                    assertTrue("welcome.yml" in warning && "1.9+" in warning && "Boss bar" in warning, warning)
                }
            }
        }
    }

    @Test
    fun `one visit starts the paired Title at one second and the Actionbar at five seconds`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText(
            """
            delay: 1s
            timings: {fadeIn: 0t, stay: 3500ms, fadeOut: 0t}
            title: Hello
            subtitle: One
            actionbar: {text: Ready, delay: 5s, duration: 10t}
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            advanceTo(100)
            val reference = checkNotNull(javaClass.getResource("/paper/1.20.4-api.hex")).readText()
                .lineSequence().take(4).map { it.substringAfter(' ') }.toList()
            val sent = packets("Alice")
            assertEquals(listOf(20L, 20L, 20L, 100L), sent.map { it.tick })
            assertEquals(reference, sent.map { it.id.toString(16) + it.payload.toHexString() })
            assertEquals("Ready", client("Alice").actionbar)
            advanceTo(109)
            assertEquals("Ready", client("Alice").actionbar)
            advanceTo(110)
            assertEquals(null, client("Alice").actionbar)
        }
    }

    @Test
    fun `a suspended Actionbar cannot displace an eligible Title`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText(
            """
            worlds:
              arena:
                selection: sequential
                variants:
                  hint: {actionbar: Ready}
                  info: {title: Hello}
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            join("Alice")
            TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Guide")).actionbars.suspendFor(player("Alice"))
            changeWorld("Alice", "arena")
            advanceTo(2)
            assertEquals("Hello", client("Alice").title)
            assertEquals(null, client("Alice").actionbar)
        }
    }

    @Test
    fun `the same identifiers advance independently on join and entry across storage reopen`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText(
            """
            selection: sequential
            variants:
              hello: {title: Hello}
              news: {title: News}
            worlds:
              arena:
                onJoin: {selection: sequential}
                onEnter: {selection: sequential}
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            join("Alice", returning = true, world = "arena")
            advanceTo(2)
            assertEquals("Hello", client("Alice").title)
            changeWorld("Alice", "world")
            changeWorld("Alice", "arena")
            advanceTo(4)
            assertEquals("Hello", client("Alice").title)
            disconnect("Alice")
            join("Alice")
            advanceTo(6)
            assertEquals("Hello", client("Alice").title)
            disconnect("Alice")
            command("tm reload")
            join("Alice", world = "arena")
            join("Bob", returning = true, world = "arena")
            advanceTo(8)
            assertEquals("Hello", client("Bob").title)
            assertEquals("News", client("Alice").title)
            changeWorld("Alice", "world")
            changeWorld("Alice", "arena")
            advanceTo(10)
            assertEquals("News", client("Alice").title)
        }
    }

    @Test
    fun `random and weighted pairs alternate by default and shuffle exhausts each players pool`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText(
            """
            variants:
              join: {title: Join, weight: 90}
              shop: {title: Shop, weight: 10}
            worlds:
              arena:
                selection: weighted
              lobby:
                selection: shuffle
                variants:
                  join: {title: Join}
                  shop: {title: Shop}
                  news: {title: News}
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            val names = listOf("Alice", "Bob")
            var tick = 0L
            for (world in listOf("world", "arena", "lobby")) {
                val draws = names.associateWith { mutableListOf<String>() }
                repeat(6) {
                    for (name in names) join(name, returning = true, world = world)
                    tick += 2
                    advanceTo(tick)
                    for (name in names) {
                        draws.getValue(name).add(checkNotNull(client(name).title))
                        disconnect(name)
                    }
                }
                for (titles in draws.values) {
                    val pool = if (world == "lobby") setOf("Join", "Shop", "News") else setOf("Join", "Shop")
                    titles.chunked(pool.size).forEach { assertEquals(pool, it.toSet()) }
                    titles.zipWithNext().forEach { (previous, next) -> assertTrue(previous != next) }
                }
            }
        }
    }

    @Test
    fun `disabling repeat avoidance preserves 90 to 10 weights across repeated world entries`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText(
            """
            worlds:
              arena:
                selection: weighted
                avoidRepeats: false
                variants:
                  join: {actionbar: Join, weight: 90}
                  shop: {actionbar: Shop, weight: 10}
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            val names = listOf("Alice", "Bob")
            for (name in names) join(name, returning = true)
            repeat(300) { visit ->
                for (name in names) changeWorld(name, "arena")
                advanceTo(2L * visit + 2)
                for (name in names) changeWorld(name, "world")
            }
            for (name in names) {
                val bars = decoded(name).filterIsInstance<ActionbarPacket>()
                assertEquals(300, bars.size)
                // A wide band distinguishes proportional selection from alternation or uniform draws.
                assertTrue(bars.count { it.text == "Join" } in 220..299)
            }
        }
    }

    @Test
    fun `selection excludes disabled and unavailable variants before drawing`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("boss-bars.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText(
            """
            selection: sequential
            firstJoin: {enabled: false}
            variants:
              old: {title: Old, enabled: false}
              bar: {actionbar: News}
              boss: {bossBar: {text: Offline}}
              intro: {title: Hello}
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            val alice = join("Alice", returning = false).apply { isOp = true }
            command("tm actionbar toggle welcome", alice)
            disconnect("Alice")
            repeat(2) { visit ->
                val again = join("Alice").apply { isOp = true }
                advanceTo(2L + 2 * visit)
                assertEquals("Hello", client("Alice").title)
                assertEquals(null, client("Alice").actionbar)
                if (visit == 1) command("tm title toggle", again)
                disconnect("Alice")
            }
            join("Alice")
            advanceTo(6)
            assertEquals(null, client("Alice").title)
            assertEquals(null, client("Alice").actionbar)
        }
    }

    @Test
    fun `disconnect before any packet keeps the choice but a partial delivery counts`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText(
            """
            selection: sequential
            variants:
              first: {title: Hello, actionbar: {text: Later, delay: 10t}}
              second: {actionbar: Ready}
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            disconnect("Alice")
            advanceTo(12)
            assertEquals(emptyList(), packets("Alice"))
            join("Alice")
            advanceTo(14)
            assertEquals("Hello", client("Alice").title)
            disconnect("Alice")
            advanceTo(25)
            join("Alice")
            disconnect("Alice")
            advanceTo(27)
            assertEquals(emptyList(), decoded("Alice").filterIsInstance<ActionbarPacket>())
            join("Alice")
            advanceTo(29)
            assertEquals("Ready", client("Alice").actionbar)
        }
    }

    @Test
    fun `each player resumes the next complete Welcome on reconnect`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText(
            """
            selection: sequential
            variants:
              community: {title: Join us, actionbar: Use /discord}
              shop: {title: New items, actionbar: Use /shop}
              help: {title: Questions, actionbar: Use /help}
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            advanceTo(2)
            assertEquals("Join us", client("Alice").title)
            assertEquals("Use /discord", client("Alice").actionbar)
            disconnect("Alice")
            join("Alice")
            join("Bob", returning = true)
            advanceTo(4)
            assertEquals("New items", client("Alice").title)
            assertEquals("Use /shop", client("Alice").actionbar)
            assertEquals("Join us", client("Bob").title)
            assertEquals("Use /discord", client("Bob").actionbar)
        }
    }

    @Test
    fun `bundled split files add the default Actionbar only on a Nether reconnect`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true\ntextFormat: minimessage")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        for (file in listOf("welcome-title.yml", "welcome-actionbar.yml")) {
            folder.resolve(file).writeText(checkNotNull(javaClass.getResource("/DefaultConfigs/$file")).readText())
        }
        for (converted in listOf(false, true)) {
            if (converted) {
                val report = convertWelcomeOffline(folder.toPath(), apply = true)
                assertEquals(0, report.exitCode, report.errors.joinToString())
                assertTrue(report.welcomeConversion?.applied == true)
                assertTrue(report.warnings.any { "both before and after conversion" in it && "tick 20" in it })
            }
            scenario("1.20.4", folder) {
                join("Alice", returning = true, world = "world_nether")
                join("Bob", returning = true)
                advanceTo(21)
                fun firstTitleDelay(name: String, after: Long = 0) = packets(name).zip(decoded(name)).first { (packet, part) ->
                    packet.tick > after && part is TitlePacket.Title && part.text.isNotEmpty()
                }.first.tick - after
                fun actionbarTick(name: String) = packets(name).zip(decoded(name))
                    .single { it.second is ActionbarPacket }.first.tick

                assertEquals(20L, actionbarTick("Alice"))
                assertEquals(20L, firstTitleDelay("Alice"))
                assertEquals(actionbarTick("Bob"), actionbarTick("Alice"))
                assertEquals("§cHope you enjoy your stay", client("Alice").subtitle)
                assertEquals("Welcome to My Server", client("Alice").actionbar)
                assertEquals("Welcome to My Server", client("Bob").actionbar)
                advanceTo(130)
                changeWorld("Bob", "world_nether")
                advanceTo(151)
                assertEquals(firstTitleDelay("Alice"), firstTitleDelay("Bob", 130))
                assertEquals("§cHope you enjoy your stay", client("Bob").subtitle)
                assertEquals(null, client("Bob").actionbar)
                assertEquals(1, decoded("Bob").filterIsInstance<ActionbarPacket>().size)
            }
        }
    }

    @Test
    fun `Nether reconnect and entry share the Title and override only the Actionbar`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText(
            """
            worlds:
              world_nether:
                title: The Nether
                onJoin: {actionbar: Welcome back}
                onEnter: {actionbar: Watch your step}
              arena:
                actionbar: Ready
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            join("Alice", returning = true, world = "world_nether")
            join("Bob", returning = true, world = "arena")
            advanceTo(2)
            assertEquals("The Nether", client("Alice").title)
            assertEquals("Welcome back", client("Alice").actionbar)
            assertEquals("Ready", client("Bob").actionbar)
            val reference = checkNotNull(javaClass.getResource("/paper/1.20.4-api.hex")).readText()
                .lineSequence().single { it.startsWith("2 ") }.substringAfter(' ')
            val packet = packets("Bob").single()
            assertEquals(reference, packet.id.toString(16) + packet.payload.toHexString())
            changeWorld("Bob", "world_nether")
            advanceTo(4)
            assertEquals("The Nether", client("Bob").title)
            assertEquals("Watch your step", client("Bob").actionbar)
        }
    }

    @Test
    fun `entry uses only the destination override and reload never repeats a greeting`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome-title.yml").writeText("title: Duplicate\ndelayMilliseconds: 0")
        folder.resolve("welcome-actionbar.yml").writeText("title: Duplicate\ndelayMilliseconds: 0")
        folder.resolve("welcome.yml").writeText(
            """
            title: Home
            worlds:
              world_nether:
                title: The Nether
                onJoin: {enabled: false}
                onEnter: {subtitle: Watch your step}
              lobby:
                onEnter: {enabled: false}
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            join("Bob", returning = true, world = "world_nether")
            advanceTo(2)
            assertEquals("Home", client("Alice").title)
            val beforeReload = packets("Alice").size
            repeat(2) { command("tm reload") }
            advanceTo(5)
            assertEquals("Home", client("Alice").title)
            assertEquals(beforeReload, packets("Alice").size)
            changeWorld("Alice", "lobby")
            advanceTo(8)
            changeWorld("Alice", "unconfigured")
            advanceTo(11)
            fun greetings(name: String) = decoded(name).filter {
                it is TitlePacket.Title || it is ActionbarPacket
            }
            assertEquals(emptyList(), greetings("Bob"))
            assertEquals(listOf(TitlePacket.Title("Home")), greetings("Alice"))
            changeWorld("Alice", "world_nether")
            advanceTo(14)
            assertEquals("The Nether", client("Alice").title)
            assertEquals("Watch your step", client("Alice").subtitle)
            assertEquals(listOf(TitlePacket.Title("Home"), TitlePacket.Title("The Nether")), greetings("Alice"))
        }
    }

    @Test
    fun `returning joins match the exact world while a first visit still uses the default`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText(
            """
            title: Home
            worlds:
              world_nether:
                title: The Nether
                onJoin: {subtitle: Welcome back}
              lobby:
                enabled: false
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            join("New", returning = false, world = "world_nether")
            join("Returning", returning = true, world = "world_nether")
            join("Elsewhere", returning = true, world = "world_nether_2")
            join("Silent", returning = true, world = "lobby")
            advanceTo(2)
            assertEquals("Home", client("New").title)
            assertEquals("The Nether", client("Returning").title)
            assertEquals("Welcome back", client("Returning").subtitle)
            assertEquals("Home", client("Elsewhere").title)
            assertEquals(emptyList(), packets("Silent"))
        }
    }

    @Test
    fun `a disabled first visit stays silent while returning players share an elapsed delay`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText(
            """
            title: Hello %{name}
            delay: 1s
            firstJoin: {enabled: false}
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            timing(tps = 10)
            capacity(64)
            join("New", returning = false)
            repeat(50) { join("Player$it", returning = true) }
            advanceTo(9)
            repeat(50) { assertEquals(null, client("Player$it").title) }
            advanceTo(10)
            repeat(50) { assertEquals("Hello Player$it", client("Player$it").title) }
            assertEquals(emptyList(), packets("New"))
        }
    }

    @Test
    fun `a first visit inherits the Title and phases and applies the enabled variant's overrides`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText(
            """
            title: Hello
            delay: 1s
            timings: {fadeIn: 0t, stay: 2s, fadeOut: 1s}
            firstJoin:
              timings: {fadeOut: 0ms}
              variants:
                old: {enabled: false, title: Old}
                intro:
                  weight: 10
                  delay: 3t
                  timings: {stay: 3500ms}
                  subtitle: One
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            timing(tps = 10)
            join("Alice", returning = false)
            advanceTo(2)
            assertEquals(null, client("Alice").title)
            advanceTo(3)
            assertEquals("Hello", client("Alice").title)
            assertEquals("One", client("Alice").subtitle)
            val reference = checkNotNull(javaClass.getResource("/paper/1.20.4-api.hex")).readText()
                .lineSequence().filter { it.startsWith("1 ") }.map { it.substringAfter(' ') }.toList()
            assertEquals(reference, packets("Alice").map { it.id.toString(16) + it.payload.toHexString() })
        }
    }
}
