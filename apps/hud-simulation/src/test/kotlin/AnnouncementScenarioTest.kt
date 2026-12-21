package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.announcer.AnnouncerService
import dev.tarkan.titlemanager.bukkit.configuration.convertAnnouncementsOffline
import dev.tarkan.titlemanager.hud.ActionbarPacket
import org.junit.jupiter.api.io.TempDir
import org.koin.core.context.GlobalContext
import org.mockbukkit.mockbukkit.MockBukkit
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.measureTime

class AnnouncementScenarioTest {
    @Test
    fun `Quest replay keeps a personal Milestone when the global run is cancelled, then repeats after reload`(@TempDir folder: File) {
        File(System.getProperty("hudExamples"), "announcements").copyRecursively(folder)
        val paper = checkNotNull(javaClass.getResource("/paper/1.20.4-api.hex")).readText()
            .lineSequence().take(4).map { it.substringAfter(' ') }.toList()
        for (version in listOf("1.8.8", "1.20.4")) {
            scenario(version, folder) {
                val alice = join("Alice", returning = true)
                val bob = join("Bob", returning = true)
                advanceTo(10)
                assertEquals("Lobby", client("Alice").actionbar)
                assertEquals(null, client("Bob").title)
                val late = join("Late", returning = true)
                advanceTo(11)
                for (player in listOf(alice, bob)) {
                    assertEquals("Quest", client(player.name).title)
                    assertEquals("Chapter One", client(player.name).subtitle)
                    assertEquals("Ready, ${player.name}?", player.nextMessage())
                    assertEquals("Meet at spawn", player.nextMessage())
                    assertEquals(null, player.nextMessage())
                }
                advanceTo(15)
                assertEquals("Lobby", client("Alice").actionbar)
                advanceTo(16)
                assertEquals("Ready", client("Alice").actionbar)
                assertEquals(null, client("Late").title)
                assertEquals("Lobby", client("Late").actionbar)
                assertEquals(null, late.nextMessage())
                val expectedBars = if (version == "1.8.8") emptyList() else listOf("Quest")
                for (name in listOf("Alice", "Bob", "Late")) assertEquals(expectedBars, client(name).bossBars.map { it.text })
                if (version == "1.20.4") {
                    val sent = packets("Alice").filter { it.tick in 10L..16L }
                    assertEquals(listOf(10L, 11L, 11L, 11L, 16L), sent.map { it.tick })
                    // Paper 1.20.4 probe in REFERENCES.md, excluding the random Boss bar UUID.
                    assertEquals(0x0a, sent.first().id)
                    assertEquals(
                        "000a0900056578747261080000000100055175657374080004746578740000003f800000060000",
                        sent.first().payload.toHexString().drop(32),
                    )
                    assertEquals(
                        listOf(paper.first(), paper.last()),
                        listOf(sent[1], sent.last()).map {
                            it.id.toString(16) + it.payload.toHexString()
                        },
                    )
                }
                command("tm cd start -player=Alice challenge")
                advanceTo(23)
                assertEquals("Your turn", client("Alice").subtitle)
                assertEquals("Chapter One", client("Bob").subtitle)
                assertEquals("Ready, Alice?", alice.nextMessage())
                assertEquals("Meet at spawn", alice.nextMessage())
                assertEquals(null, bob.nextMessage())
                command("tm ann cancel quests")
                advanceTo(25)
                assertEquals("Your turn", client("Alice").subtitle)
                assertEquals("Go Alice", client("Alice").actionbar)
                assertEquals(expectedBars.map { "Challenge" }, client("Alice").bossBars.map { it.text })
                for (name in listOf("Bob", "Late")) {
                    assertEquals("Lobby", client(name).actionbar)
                    assertEquals(emptyList(), client(name).bossBars)
                }
                advanceTo(35)
                assertEquals(emptyList(), client("Alice").bossBars)
                assertEquals("Lobby", client("Alice").actionbar)
                reload(ViewerFiles(folder).read())
                advanceTo(109)
                assertEquals(null, late.nextMessage())
                advanceTo(116)
                assertEquals("Ready, Late?", late.nextMessage())
                assertEquals("Meet at spawn", late.nextMessage())
                assertEquals("Chapter One", client("Alice").subtitle)
                assertEquals("Ready", client("Alice").actionbar)
                advanceTo(137)
                assertEquals("Lobby", client("Alice").actionbar)
                assertEquals("Quest", client("Alice").title)
                assertEquals(expectedBars, client("Alice").bossBars.map { it.text })
                advanceTo(151)
                assertEquals(emptyList(), client("Alice").bossBars)
                advanceTo(190)
                assertEquals(null, client("Alice").title)
            }
        }
    }

    @Test
    fun `only next advances a paused tour through previews, sends, a personal Countdown and reload`(@TempDir folder: File) {
        File(System.getProperty("hudExamples"), "announcements").copyRecursively(folder)
        scenario("1.20.4", folder) {
            val alice = join("Alice", returning = true).apply { isOp = true }
            join("Bob", returning = true)
            val guides = api.announcements(MockBukkit.createMockPlugin("Guides"))
            fun bars(tick: Long, first: String, second: String) {
                advanceTo(tick)
                assertEquals("$first for Alice", client("Alice").actionbar, "tick $tick")
                assertEquals("$second for Bob", client("Bob").actionbar, "tick $tick")
            }
            advanceTo(2)
            command("tm ann pause quests")
            command("tm ann pause tours")
            command("tm ann preview -schedule=tours exit", alice)
            advanceTo(4)
            assertEquals("Trail for Alice", client("Alice").actionbar)
            assertEquals("Lobby", client("Bob").actionbar)
            command("tm ann next tours")
            bars(6, "Gate", "Gate")
            command("tm ann send Bob guide")
            bars(8, "Gate", "Guide")
            command("tm ann next tours")
            bars(10, "Map", "Map")
            guides.send(alice, "guide")
            bars(12, "Guide", "Map")
            command("tm ann next tours")
            bars(14, "Trail", "Trail")
            command("tm ann broadcast guide")
            bars(16, "Guide", "Guide")
            command("tm ann next tours")
            bars(18, "Gate", "Gate")
            command("tm cd start -player=Bob orientation")
            bars(24, "Gate", "Guide")
            reload(ViewerFiles(folder).read())
            advanceTo(70)
            assertEquals("Lobby", client("Bob").actionbar)
            command("tm ann resume tours")
            advanceTo(109)
            assertEquals("Lobby", client("Bob").actionbar)
            bars(111, "Map", "Map")
            command("tm ann cancel tours")
            advanceTo(113)
            assertEquals("Lobby", client("Bob").actionbar)
            command("tm ann next tours")
            bars(115, "Trail", "Trail")
            command("tm ann next tours")
            bars(117, "Gate", "Gate")
            advanceTo(131)
            assertEquals("Lobby", client("Bob").actionbar)
            command("tm ann reset tours")
            command("tm ann next tours")
            bars(133, "Gate", "Gate")
        }
    }

    @Test
    fun `a second schedule and a hundred personalized Actionbars keep the same weighted draws`(@TempDir folder: File) {
        val example = File(System.getProperty("hudExamples"), "announcements")
        fun replay(size: Int, tours: Boolean): Map<String, List<String>> {
            val files = folder.resolve("players-$size")
            example.copyRecursively(files)
            val deliveries = mutableMapOf<String, List<String>>()
            scenario("1.20.4", files) {
                capacity(size)
                command("tm ann pause quests")
                if (tours) command("tm ann next news") // Nobody online yet.
                val players = (1..size).map { join("Player$it", returning = true) }
                advanceTo(2)
                val elapsed = measureTime {
                    command("tm ann next news")
                    advanceTo(22)
                    if (tours) command("tm ann next tours")
                    advanceTo(464)
                }
                println("Audience of $size, 12 weighted activations, tours=$tours: $elapsed")
                for (player in players) {
                    deliveries[player.name] = decoded(player.name).filterIsInstance<ActionbarPacket>()
                        .map { it.text }.filter { " for " in it }
                }
            }
            return deliveries
        }
        val news = replay(1, false).getValue("Player1").map { it.removeSuffix(" for Player1") }
        assertEquals(12, news.size)
        assertEquals(listOf("Map", "Lobby guide", "Lobby guide"), news.take(3))
        val stops = listOf("Gate", "Map", "Trail")
        val interleaved = news.flatMapIndexed { index, choice -> listOf(choice, stops[index % stops.size]) }
        for ((name, messages) in replay(100, true)) {
            assertEquals(interleaved.map { "$it for $name" }, messages)
        }
    }

    @Test
    fun `concurrent schedules only look up ranks for delivered chat, with no backlog after cancellation and removal`(@TempDir folder: File) {
        fun schedules(count: Int) = "schedules:\n" + (1..count).joinToString("\n") { id ->
            "  event$id: {initialDelay: 5t, interval: 10t, messages: [{delay: 4t, chat: ['Event $id %{papi:hud_rank}']}]}"
        }
        folder.schedule(schedules(12))
        val names = (1..100).map { "Player$it" }
        val responses = IntegrationResponses(ranks = names.associateWith { "Guide" })
        scenario("1.20.4", folder, integrations = responses) {
            val empty = measureTime { advanceTo(500) }
            assertEquals(0, placeholderRequests)
            capacity(100)
            val players = names.map { join(it, returning = true) }
            advanceTo(508)
            assertEquals(0, placeholderRequests)
            val busy = measureTime { advanceTo(509) }
            assertEquals(100, placeholderRequests)
            for (player in players) {
                for (id in 1..12) assertEquals("Event $id Guide", player.nextMessage())
            }
            advanceTo(515)
            for (id in 1..6) {
                command("tm ann pause event$id")
                command("tm ann cancel event$id")
            }
            folder.schedule(schedules(6))
            reload(ViewerFiles(folder).read())
            val idle = measureTime { advanceTo(615) }
            assertEquals(100, placeholderRequests)
            for (player in players) assertEquals(null, player.nextMessage())
            println("12 schedules, 500 empty ticks $empty, 1,200 chat deliveries $busy, 100 ticks after cleanup $idle")
        }
    }

    private fun File.schedule(yaml: String) {
        resolve("advanced.yml").writeText("usingConfig: true")
        for (feature in listOf("player-list", "scoreboard", "welcome-title", "welcome-actionbar")) {
            resolve("$feature.yml").writeText("enabled: false")
        }
        resolve("announcer.yml").writeText("enabled: true\n" + yaml.trimIndent())
    }

    private fun File.inputs() = listFiles()!!.filter { it.extension == "yml" }.associate { it.name to it.readText() }

    @Test
    fun `a large edited shuffle visits new IDs once and switching strategy retains repeat avoidance`(@TempDir folder: File) {
        fun configure(strategy: String, ids: List<String>) = folder.schedule(
            """
            schedules:
              news:
                interval: 1t
                selection: $strategy
                avoidRepeats: true
                messages: [${ids.joinToString { "{id: $it, chat: [$it]}" }}]
        """,
        )
        configure("shuffle", listOf("seen"))
        scenario("1.20.4", folder) {
            val alice = join("Alice", returning = true)
            advanceTo(1)
            assertEquals("seen", alice.nextMessage())
            val additions = (1..256).map { "tip-$it" }
            configure("shuffle", additions + "seen")
            reload(folder.inputs())
            val cycle = additions.indices.map { index ->
                advanceTo(2L + index)
                checkNotNull(alice.nextMessage())
            }
            assertEquals(additions.toSet(), cycle.toSet())
            configure("sequential", listOf(cycle.last(), "second", "third"))
            reload(folder.inputs())
            advanceTo(258)
            assertEquals("second", alice.nextMessage())
        }
    }

    @Test
    fun `reload follows surviving IDs through edits and keeps duplicate content distinct`(@TempDir folder: File) {
        fun configure(messages: String) = folder.schedule(
            """
            messages:
              shop: {chat: [Shop]}
              tip: {chat: [Tip]}
            schedules:
              news: {interval: 10t, messages: [$messages]}
        """,
        )
        configure("tip, {reference: shop, id: morning}, {reference: shop, id: evening}")
        scenario("1.20.4", folder) {
            val alice = join("Alice", returning = true)
            advanceTo(10)
            assertEquals("Tip", alice.nextMessage())
            configure("{reference: shop, id: evening}, tip, {reference: shop, id: morning}")
            reload(folder.inputs())
            advanceTo(20)
            assertEquals("Shop", alice.nextMessage())
            configure("{reference: shop, id: morning}, {id: extra, chat: [New]}, {reference: shop, id: evening}")
            reload(folder.inputs())
            advanceTo(30)
            assertEquals("New", alice.nextMessage())
            configure("{chat: [One]}, {chat: [Two]}, {chat: [Three]}")
            reload(folder.inputs())
            advanceTo(40)
            assertEquals("One", alice.nextMessage())
            configure("{chat: [Three]}, {chat: [Two]}, {chat: [One]}")
            reload(folder.inputs())
            advanceTo(50)
            assertEquals("Two", alice.nextMessage())
        }
    }

    @Test
    fun `disconnect during a delay commits the choice and optional displays still respect preferences`(@TempDir folder: File) {
        folder.resolve("boss-bars.yml").writeText("enabled: true")
        folder.schedule(
            """
            schedules:
              news:
                interval: 10t
                selection: weighted
                avoidRepeats: true
                defaults: {delay: 4t}
                messages:
                  - {chat: [Shop], weight: 90}
                  - {chat: [Tip], bossBar: {text: "Tip for %{name}", duration: 5t}, weight: 10}
        """,
        )
        scenario("1.20.4", folder) {
            val alice = join("Alice", returning = true)
            advanceTo(11)
            disconnect("Alice")
            advanceTo(22)
            assertEquals(null, alice.nextMessage())
            val bob = join("Bob", returning = true)
            val eve = join("Eve", returning = true)
            bossBars.setOptionalVisible(bob, false)
            advanceTo(35)
            assertEquals("Tip", bob.nextMessage())
            assertEquals("Tip", eve.nextMessage())
            assertEquals(emptyList(), client("Bob").bossBars)
            assertEquals("Tip for Eve", client("Eve").bossBars.single().text)
            advanceTo(45)
            assertEquals("Shop", bob.nextMessage())
            assertEquals("Shop", eve.nextMessage())
        }
    }

    @Test
    fun `shuffle visits duplicate positions and random draws independently from the same definitions`(@TempDir folder: File) {
        folder.schedule(
            """
            messages:
              shop: {chat: [Shop]}
              tip: {chat: [Tip]}
            schedules:
              events:
                interval: 6t
                selection: shuffle
                avoidRepeats: true
                messages: [shop, shop, tip]
              news:
                interval: 12t
                selection: random
                messages: [shop, tip]
        """,
        )
        scenario("1.20.4", folder) {
            val alice = join("Alice", returning = true)
            val shuffled = listOf("Shop", "Tip", "Shop", "Tip", "Shop", "Shop")
            val random = listOf("Tip", "Tip", "Shop")
            for (turn in 1..6) {
                advanceTo(6L * turn)
                assertEquals(shuffled[turn - 1], alice.nextMessage())
                if (turn % 2 == 0) assertEquals(random[turn / 2 - 1], alice.nextMessage())
                assertEquals(null, alice.nextMessage())
            }
        }
    }

    @Test
    fun `one weighted choice serves both players and an empty interval skips a draw`(@TempDir folder: File) {
        folder.schedule(
            """
            messages:
              event: {title: Event, subtitle: Tonight, actionbar: Join, chat: ["Join %{name}"]}
              news:
                title: Hello
                subtitle: One
                timings: {fadeIn: 0t, stay: 70t, fadeOut: 0t}
                actionbar: {text: Ready, delay: 1t}
                chat: ["Ready %{name}"]
            schedules:
              news:
                interval: 10t
                selection: weighted
                messages: [{reference: event, weight: 5}, {reference: news, weight: 2}]
        """,
        )
        fun replay() = scenario("1.20.4", folder) {
            advanceTo(11)
            val players = listOf(join("Alice", returning = true), join("Bob", returning = true))
            advanceTo(22)
            val reference = checkNotNull(javaClass.getResource("/paper/1.20.4-api.hex")).readText()
                .lineSequence().take(4).map { it.substringAfter(' ') }.toList()
            for (player in players) {
                val name = player.name
                assertEquals("Hello", client(name).title)
                assertEquals("One", client(name).subtitle)
                assertEquals("Ready", client(name).actionbar)
                assertEquals("Ready $name", player.nextMessage())
                val sent = packets(name).filter { it.tick >= 21L }
                assertEquals(reference, sent.map { it.id.toString(16) + it.payload.toHexString() })
            }
            for (tick in listOf(31L, 41L)) {
                advanceTo(tick)
                for (player in players) {
                    assertEquals("Event", client(player.name).title)
                    assertEquals("Join", client(player.name).actionbar)
                    assertEquals("Join ${player.name}", player.nextMessage())
                }
            }
        }
        replay().assertMatches(replay())
    }

    @Test
    fun `legacy rotation advances on an empty server and reload waits a full interval before restarting`(@TempDir folder: File) {
        folder.schedule("announcements: {news: {interval: 1, actionbar: [First, Second]}}")
        scenario("1.20.4", folder) {
            advanceTo(25)
            join("Alice", returning = true)
            advanceTo(45)
            assertEquals("Second", client("Alice").actionbar)
            reload(folder.listFiles()!!.filter { it.extension == "yml" }.associate { it.name to it.readText() })
            advanceTo(65)
            assertEquals("Second", client("Alice").actionbar)
            advanceTo(66)
            assertEquals("First", client("Alice").actionbar)
        }
    }

    @Test
    fun `a legacy minute takes 120 seconds at 10 TPS while a converted minute still takes 60 seconds`(@TempDir folder: File) {
        folder.schedule("announcements: {news: {interval: 60, actionbar: [Ready]}}")
        fun expectFirstActivation(tps: Int, tick: Long) = scenario("1.20.4", folder) {
            timing(tps = tps)
            join("Alice", returning = true)
            advanceTo(tick)
            assertEquals(null, client("Alice").actionbar)
            advanceTo(tick + 1)
            assertEquals("Ready", client("Alice").actionbar)
            val reference = checkNotNull(javaClass.getResource("/paper/1.20.4-api.hex")).readText()
                .lineSequence().first { it.startsWith("2 ") }.substringAfter(' ')
            val packet = packets("Alice").last()
            assertEquals(reference, packet.id.toString(16) + packet.payload.toHexString())
        }
        expectFirstActivation(20, 1200)
        expectFirstActivation(10, 1200)
        folder.resolve("announcer.yml").toPath().let { java.nio.file.Files.move(it, it.resolveSibling("announcements.yml")) }
        expectFirstActivation(10, 1200)
        val report = convertAnnouncementsOffline(folder.toPath(), apply = true)
        assertEquals(0, report.exitCode, report.errors.joinToString())
        expectFirstActivation(20, 1200)
        expectFirstActivation(10, 600)
    }

    @Test
    fun `reload keeps the next activation and pending parts, applies edits and restarts changed intervals`(@TempDir folder: File) {
        folder.schedule(
            """
            schedules:
              steady: {interval: 10t, messages: [{chat: [First]}, {chat: [Second]}]}
              edited: {interval: 10t, initialDelay: 2t, messages: [{chat: [Old], delay: 6t}, {chat: [Original]}]}
              changed: {interval: 10t, initialDelay: 1t, messages: [{chat: [Early]}]}
              removed:
                interval: 10t
                initialDelay: 2t
                messages: [{actionbar: {text: Bonus, duration: 12t, delay: 0t}, chat: [Gone], delay: 5t}]
        """,
        )
        scenario("1.20.4", folder) {
            val alice = join("Alice", returning = true)
            advanceTo(5)
            assertEquals("Early", alice.nextMessage())
            assertEquals("Bonus", client("Alice").actionbar)
            folder.schedule(
                """
                schedules:
                  steady: {interval: 10t, messages: [{chat: [First]}, {chat: [Second]}]}
                  edited: {interval: 10t, initialDelay: 2t, messages: [{chat: [Old], delay: 6t}, {chat: [Revised]}]}
                  changed: {interval: 8t, initialDelay: 1t, messages: [{chat: [Changed]}]}
                  added: {interval: 10t, initialDelay: 4t, messages: [{chat: [New]}]}
            """,
            )
            reload(folder.listFiles()!!.filter { it.extension == "yml" }.associate { it.name to it.readText() })
            val expected = mapOf(8 to "Old", 9 to "New", 10 to "First", 12 to "Revised", 13 to "Changed")
            for (tick in 6..16) {
                advanceTo(tick.toLong())
                assertEquals(expected[tick], alice.nextMessage(), "tick $tick")
                if (tick < 14) assertEquals("Bonus", client("Alice").actionbar)
            }
            assertEquals(null, client("Alice").actionbar)
        }
    }

    @Test
    fun `a delayed named Actionbar keeps its own format and tick lifetime with the background off`(@TempDir folder: File) {
        folder.resolve("actionbar.yml").writeText(
            """
            enabled: false
            textFormat: minimessage
            messages:
              reward: {text: "<green>Thanks %{name}</green>", duration: 10t}
            """.trimIndent(),
        )
        folder.schedule(
            """
            textFormat: legacy
            messages:
              prize: {title: Winner, subtitle: Tonight, actionbar: {reference: reward, delay: 3t}}
            schedules:
              prizes: {initialDelay: 2t, interval: 1m, messages: [prize]}
        """,
        )
        for (version in listOf("1.8.8", "1.20.4")) {
            scenario(version, folder) {
                timing(tps = 10)
                join("Alice", returning = true)
                advanceTo(5)
                assertEquals("Winner", client("Alice").title)
                assertEquals(null, client("Alice").actionbar)
                advanceTo(6)
                assertEquals("§aThanks Alice", client("Alice").actionbar)
                advanceTo(15)
                assertEquals("§aThanks Alice", client("Alice").actionbar)
                advanceTo(16)
                assertEquals(null, client("Alice").actionbar)
                assertEquals("Winner", client("Alice").title)
            }
        }
    }

    @Test
    fun `a named persistent animation holds its last frame until replaced or cancelled`(@TempDir folder: File) {
        folder.resolve("animations").mkdir()
        folder.resolve("animations/notice.txt").writeText("[0;20;0]Ready\n[0;20;0]Go")
        folder.resolve("actionbar.yml").writeText(
            """
            enabled: true
            text: Lobby
            messages:
              event: {text: '${'$'}{notice}', persistent: true, animationMode: hold}
            """.trimIndent(),
        )
        folder.schedule(
            """
            schedules:
              notices:
                initialDelay: 2t
                interval: 1m
                messages: [{actionbar: {reference: event}}]
        """,
        )
        scenario("1.20.4", folder) {
            val alice = join("Alice", returning = true)
            join("Bob", returning = true)
            advanceTo(3)
            assertEquals("Ready", client("Alice").actionbar)
            val ready = checkNotNull(javaClass.getResource("/paper/1.20.4-api.hex")).readText()
                .lineSequence().first { it.startsWith("2 ") }.substringAfter(' ')
            val packet = packets("Alice").last()
            assertEquals(ready, packet.id.toString(16) + packet.payload.toHexString())
            advanceTo(90)
            assertEquals("Go", client("Alice").actionbar)
            assertEquals(listOf(1L, 3L, 23L, 43L, 63L, 83L), packets("Alice").map { it.tick })
            api.showPersistentActionbar(alice, "Maintenance")
            advanceTo(91)
            GlobalContext.get().get<AnnouncerService>().cancel("notices")
            advanceTo(92)
            assertEquals("Maintenance", client("Alice").actionbar)
            assertEquals("Lobby", client("Bob").actionbar)
        }
    }

    @Test
    fun `a local duration keeps named fade and a later send survives the restoration deadline`(@TempDir folder: File) {
        folder.resolve("actionbar.yml").writeText(
            """
            enabled: true
            text: Lobby
            messages:
              reward: {text: Bonus, duration: 10s, expiration: fade}
            """.trimIndent(),
        )
        folder.schedule(
            """
            messages:
              prize: {title: Winner, subtitle: Tonight, actionbar: {reference: reward}}
            schedules:
              prizes:
                initialDelay: 2t
                interval: 1m
                messages: [{reference: prize, actionbar: {duration: 1s}}]
        """,
        )
        scenario("1.20.4", folder) {
            timing(tps = 10)
            val alice = join("Alice", returning = true)
            join("Bob", returning = true)
            advanceTo(28)
            assertEquals("Bonus", client("Alice").actionbar)
            assertEquals(0.5, client("Alice").actionbarOpacity)
            api.showPersistentActionbar(alice, "Maintenance")
            advanceTo(33)
            assertEquals("Maintenance", client("Alice").actionbar)
            assertEquals("Winner", client("Alice").title)
            assertEquals("Lobby", client("Bob").actionbar)
        }
    }

    @Test
    fun `inline lifetime options override named settings for only that entry`(@TempDir folder: File) {
        folder.resolve("actionbar.yml").writeText(
            """
            messages:
              reward: {text: Bonus, duration: 5t, expiration: fade}
            """.trimIndent(),
        )
        folder.schedule(
            """
            schedules:
              prizes:
                initialDelay: 2t
                interval: 100t
                messages:
                  - actionbar: {reference: reward, persistent: true, animationMode: hold}
                  - actionbar: {reference: reward, expiration: clear}
                  - actionbar: {reference: reward}
                  - actionbar: reward
        """,
        )
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            advanceTo(100)
            assertEquals("Bonus", client("Alice").actionbar)
            advanceTo(108)
            assertEquals(null, client("Alice").actionbar)
            advanceTo(253)
            assertEquals(0.5, client("Alice").actionbarOpacity)
            advanceTo(303)
            assertEquals("reward", client("Alice").actionbar)
        }
    }

    @Test
    fun `elapsed interval starts with one interval and repeats while the Title is visible`(@TempDir folder: File) {
        folder.schedule(
            """
            schedules:
              notices:
                interval: 1s
                messages: [{title: First}, {title: Second}]
        """,
        )
        scenario("1.20.4", folder) {
            timing(tps = 10)
            join("Alice", returning = true)
            advanceTo(10)
            assertEquals(null, client("Alice").title)
            // The Bukkit adapter hands off the timings and Title on successive ticks.
            advanceTo(12)
            assertEquals("First", client("Alice").title)
            advanceTo(19)
            assertEquals("First", client("Alice").title)
            advanceTo(22)
            assertEquals("Second", client("Alice").title)
        }
    }

    @Test
    fun `each delay starts at activation and the Actionbar lasts ten seconds after delivery`(@TempDir folder: File) {
        folder.schedule(
            """
            messages:
              event:
                title: Hello
                subtitle: One
                timings: {fadeIn: 0t, stay: 70t, fadeOut: 0t}
                delay: 1s
                actionbar: {text: Ready, delay: 5s, duration: 10s}
            schedules:
              events:
                initialDelay: 2t
                interval: 5m
                messages: [event]
        """,
        )
        scenario("1.20.4", folder) {
            timing(tps = 10)
            join("Alice", returning = true)
            advanceTo(12)
            assertEquals(null, client("Alice").title)
            advanceTo(13)
            assertEquals("Hello", client("Alice").title)
            assertEquals("One", client("Alice").subtitle)
            advanceTo(52)
            assertEquals(null, client("Alice").actionbar)
            advanceTo(53)
            assertEquals("Ready", client("Alice").actionbar)
            val reference = checkNotNull(javaClass.getResource("/paper/1.20.4-api.hex")).readText()
                .lineSequence().take(4).map { it.substringAfter(' ') }.toList()
            assertEquals(reference, packets("Alice").map { it.id.toString(16) + it.payload.toHexString() })
            advanceTo(152)
            assertEquals("Ready", client("Alice").actionbar)
            advanceTo(153)
            assertEquals(null, client("Alice").actionbar)
        }
    }

    @Test
    fun `immediate startup advances an empty schedule without choosing and tick repeats follow server ticks`(@TempDir folder: File) {
        folder.schedule(
            """
            schedules:
              notices:
                interval: 20t
                initialDelay: 0s
                messages: [{title: First, subtitle: "%{name}"}, {title: Second}]
        """,
        )
        scenario("1.20.4", folder) {
            timing(tps = 10)
            advanceTo(12)
            join("Alice", returning = true)
            join("Bob", returning = true)
            advanceTo(20)
            assertEquals(null, client("Alice").title)
            advanceTo(21)
            for (name in listOf("Alice", "Bob")) {
                assertEquals("First", client(name).title)
                assertEquals(name, client(name).subtitle)
            }
        }
    }

    @Test
    fun `pause preserves the remaining interval while active parts finish`(@TempDir folder: File) {
        folder.schedule(
            """
            schedules:
              notices:
                initialDelay: 2t
                interval: 10t
                messages:
                  - {title: First, subtitle: Notice, delay: 4t}
                  - {title: Second, subtitle: Notice}
        """,
        )
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            val schedules = GlobalContext.get().get<AnnouncerService>()
            advanceTo(3)
            schedules.pause("notices")
            advanceTo(7)
            assertEquals("First", client("Alice").title)
            advanceTo(20)
            assertEquals("First", client("Alice").title)
            schedules.resume("notices")
            advanceTo(28)
            assertEquals("First", client("Alice").title)
            advanceTo(30)
            assertEquals("Second", client("Alice").title)
        }
    }

    @Test
    fun `next starts now and restarts the full interval without unpausing`(@TempDir folder: File) {
        folder.schedule(
            """
            schedules:
              notices:
                initialDelay: 200ms
                interval: 1s
                messages: [{title: First, subtitle: Notice}, {title: Second, subtitle: Notice}]
        """,
        )
        scenario("1.20.4", folder) {
            timing(tps = 10)
            join("Alice", returning = true)
            val schedules = GlobalContext.get().get<AnnouncerService>()
            advanceTo(1)
            schedules.pause("notices")
            schedules.next("notices")
            advanceTo(2)
            assertEquals("First", client("Alice").title)
            advanceTo(15)
            assertEquals("First", client("Alice").title)
            schedules.resume("notices")
            advanceTo(24)
            assertEquals("First", client("Alice").title)
            advanceTo(26)
            assertEquals("Second", client("Alice").title)
        }
    }

    @Test
    fun `reset restores the initial delay and first selection`(@TempDir folder: File) {
        folder.schedule(
            """
            schedules:
              notices:
                initialDelay: 3t
                interval: 1m
                messages: [{title: First, subtitle: Notice}, {title: Second, subtitle: Notice}]
        """,
        )
        scenario("1.20.4", folder) {
            val alice = join("Alice", returning = true)
            advanceTo(4)
            assertEquals("First", client("Alice").title)
            api.clearTitle(alice)
            GlobalContext.get().get<AnnouncerService>().reset("notices")
            advanceTo(7)
            assertEquals("", client("Alice").title)
            advanceTo(8)
            assertEquals("First", client("Alice").title)
        }
    }

    @Test
    fun `simultaneous schedules replace displays in configuration order after a stalled update`(@TempDir folder: File) {
        folder.schedule(
            """
            schedules:
              zulu:
                interval: 1s
                messages: [{title: Earlier, subtitle: First, actionbar: Elapsed}]
              alpha:
                interval: 4t
                messages: [{title: Later, subtitle: Second}]
              ignored:
                enabled: false
                interval: 4t
                messages: [{title: Disabled, subtitle: Third}]
        """,
        )
        fun replay() = scenario("1.20.4", folder) {
            join("Alice", returning = true)
            advanceTo(3)
            timing(lagMillis = 1300)
            advanceTo(4)
            timing(lagMillis = 0)
            advanceTo(5)
            assertEquals("Elapsed", client("Alice").actionbar)
            assertEquals("Later", client("Alice").title)
            assertEquals("Second", client("Alice").subtitle)
        }
        replay().assertMatches(replay())
    }

    @Test
    fun `a hundred busy schedules leave no backlog on an empty server`(@TempDir folder: File) {
        val entries = (1..100).joinToString("\n") { name ->
            "  event$name: {interval: 1t, messages: [event, other]}"
        }
        folder.schedule("messages: {event: {title: First, subtitle: Ready}, other: {title: Other}}\nschedules:\n$entries")
        scenario("1.20.4", folder) {
            advanceTo(1001)
            join("Alice", returning = true)
            advanceTo(1002)
            val schedules = GlobalContext.get().get<AnnouncerService>()
            for (id in 1..100) schedules.pause("event$id")
            advanceTo(1010)
            assertEquals("First", client("Alice").title)
            assertEquals("Ready", client("Alice").subtitle)
        }
    }

    @Test
    fun `cancel drops the last activation's pending deliveries without stopping the schedule`(@TempDir folder: File) {
        folder.schedule(
            """
            schedules:
              notices:
                interval: 5t
                messages:
                  - {title: First, subtitle: Notice, delay: 8t}
                  - {title: Second, subtitle: Notice, actionbar: Second, delay: 4t}
                  - {title: Third, subtitle: Notice, delay: 2t}
        """,
        )
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            val schedules = GlobalContext.get().get<AnnouncerService>()
            advanceTo(11)
            assertEquals(true, schedules.cancel("notices"))
            assertEquals(false, schedules.cancel("notices"))
            advanceTo(15)
            assertEquals("First", client("Alice").title)
            assertEquals(null, client("Alice").actionbar)
            advanceTo(18)
            assertEquals("Third", client("Alice").title)
        }
    }

    @Test
    fun `cancel clears only owned sessions with each recipient keeping their own replacement`(@TempDir folder: File) {
        folder.schedule(
            """
            messages:
              event: {title: Event, subtitle: Tonight, actionbar: "%{name}"}
            schedules:
              notices:
                initialDelay: 2t
                interval: 1m
                messages: [{reference: event, subtitle: Now, delay: 2t}]
        """,
        )
        scenario("1.20.4", folder) {
            val alice = join("Alice", returning = true)
            val bob = join("Bob", returning = true)
            advanceTo(3)
            join("Late", returning = true)
            advanceTo(5)
            assertEquals("Now", client("Alice").subtitle)
            assertEquals("Alice", client("Alice").actionbar)
            assertEquals("Bob", client("Bob").actionbar)
            assertEquals(null, client("Late").title)
            assertEquals(null, client("Late").actionbar)
            api.showTitle(alice, "New", "Title")
            api.sendActionbar(bob, "Replacement")
            advanceTo(6)
            GlobalContext.get().get<AnnouncerService>().cancel("notices")
            advanceTo(7)
            assertEquals("New", client("Alice").title)
            assertEquals("Title", client("Alice").subtitle)
            assertEquals(null, client("Alice").actionbar)
            assertEquals("Replacement", client("Bob").actionbar)
            assertEquals("", client("Bob").title)
            assertEquals("", client("Bob").subtitle)
        }
    }

    @Test
    fun `cancelling a subtitle leaves a newer pair in place`(@TempDir folder: File) {
        folder.schedule(
            """
            schedules:
              detail:
                interval: 1m
                initialDelay: 2t
                messages: [{subtitle: Detail}]
        """,
        )
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            val bob = join("Bob", returning = true)
            advanceTo(4)
            assertEquals("Detail", client("Alice").subtitle)
            api.showTitle(bob, "New", "Pair")
            advanceTo(5)
            GlobalContext.get().get<AnnouncerService>().cancel("detail")
            advanceTo(6)
            assertEquals("", client("Alice").subtitle)
            assertEquals("Pair", client("Bob").subtitle)
        }
    }

    @Test
    fun `on Bukkit a replacement subtitle owns the combined Title display`(@TempDir folder: File) {
        folder.schedule(
            """
            schedules:
              heading:
                interval: 1m
                initialDelay: 1t
                messages: [{title: Heading, subtitle: First}]
              detail:
                interval: 1m
                initialDelay: 4t
                messages: [{subtitle: New}]
        """,
        )
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            advanceTo(6)
            assertEquals("New", client("Alice").subtitle)
            GlobalContext.get().get<AnnouncerService>().cancel("heading")
            advanceTo(7)
            assertEquals("New", client("Alice").subtitle)
        }
    }

    @Test
    fun `a private preview on 1_8 still delivers supported elements when Boss bars are unavailable`(@TempDir folder: File) {
        folder.schedule(
            """
            messages:
              news:
                title: News
                subtitle: "%{name}"
                actionbar: {text: Bonus, delay: 4t}
                bossBar: {text: Sale, duration: 10t}
        """,
        )
        scenario("1.8.8", folder) {
            val alice = join("Alice", returning = true).apply { isOp = true }
            join("Bob", returning = true)
            command("tm ann preview news", alice)
            advanceTo(3)
            assertEquals("News", client("Alice").title)
            assertEquals("Alice", client("Alice").subtitle)
            assertEquals(null, client("Alice").actionbar)
            advanceTo(6)
            assertEquals("Bonus", client("Alice").actionbar)
            assertEquals(null, client("Bob").title)
            assertEquals(null, client("Bob").actionbar)
            command("tm diagnostics", alice)
            advanceTo(8)
            kotlin.test.assertContains(generateSequence { alice.nextMessage() }.joinToString(), "boss-bar=unavailable")
        }
    }
}
