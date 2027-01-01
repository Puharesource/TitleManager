package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.PlayerListPacket
import dev.tarkan.titlemanager.hud.TitlePacket
import dev.tarkan.titlemanager.time.Timing
import kotlin.test.Test
import kotlin.test.assertEquals

class WorkScenarioTest {
    @Test
    fun `external refresh shares rank across displays without sampling unrelated player state`() {
        val trace = benchmarkWorkloads(2).single { it.name == "placeholders" }.run { files ->
            reload(files)
            advanceTo(25)
            val initial = placeholderRequests
            advanceTo(85)
            assertEquals(6, placeholderRequests - initial)
        }
        val measured = 26L..85L
        assertEquals(HudWork(renders = 12, lookups = 66, conversions = 12, scheduled = 60, packets = 12, bytes = 900, formats = 3), trace.work(measured))
        assertEquals(0, trace.operations.count { it.tick in measured && it.kind == HudOperation.Kind.PLAYER_SNAPSHOT })
    }

    @Test
    fun `live input does not extend the pulse cycle and spinner reads the selected location`() {
        val inputs = mapOf(
            "advanced.yml" to "usingConfig: true\ntextFormat: mixed",
            "player-list.yml" to $$"header: '${counter:%{online}} ${pulse:Lobby}'\nfooter: Lobby\nupdateIntervalMilliseconds: 50",
            "actionbar.yml" to $$"enabled: true\nupdateIntervalMilliseconds: 50\ntext: '${spinner:[ticks=32]%{biome};%{coordinates};Facing %{direction};%{dimension}}'",
            "scoreboard.yml" to "enabled: false",
        )
        val trace = withScenarioFiles(inputs) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                val colors = Regex("§.")
                fun action(tick: Long): String? {
                    advanceTo(tick)
                    return client("Alice").actionbar?.replace(colors, "")
                }
                assertEquals("0, 5, 0", action(125))
                val caves = join("Bob", world = "caves").world
                caves.environment = org.bukkit.World.Environment.NETHER
                val headers = (230L..270L step 5).map {
                    advanceTo(it)
                    client("Alice").apply { playerListOpen = true }.playerList!!.header
                }
                assertEquals(setOf("2 Lobby"), headers.map { it.replace(colors, "") }.toSet())
                check(headers.distinct().size > 1) { "Pulse stopped after the first cycle" }
                alice.setLocation(org.bukkit.Location(alice.world, 234.0, 85.0, 777.0))
                assertEquals("234, 85, 777", action(510))
                check(alice.teleport(org.bukkit.Location(caves, 3.0, 70.0, 3.0)))
                assertEquals("Nether", action(830))
            }
        }
        assertEquals(0, trace.work(126L..180, "Alice", Display.ACTIONBAR).lookups)
    }

    @Test
    fun `a live counter settles on the new player count without replaying or polling`() {
        val inputs = mapOf(
            "advanced.yml" to "usingConfig: true\ntextFormat: mixed",
            "player-list.yml" to $$"header: '${counter:[ticks=1,hold=0]%{online}}'\nfooter: Lobby\nupdateIntervalMilliseconds: 50",
            "scoreboard.yml" to "enabled: false",
        )
        val trace = withScenarioFiles(inputs) { folder ->
            scenario("1.20.4", folder) {
                fun count() = client("Alice").apply { playerListOpen = true }.playerList!!.header.replace(Regex("§."), "")
                join("Alice")
                advanceTo(5)
                assertEquals("1", count())
                join("Bob")
                advanceTo(50)
                assertEquals("2", count())
                advanceTo(90)
                assertEquals("2", count())
            }
        }
        val idle = trace.work(55L..90, "Alice", Display.PLAYER_LIST)
        assertEquals(0, idle.packets)
        assertEquals(0, idle.renders)
        assertEquals(0, idle.lookups)
    }

    @Test
    fun `shipped animation work tracks actual changes`() {
        val trace = BenchmarkWorkload("shipped", 2).run { files ->
            reload(files)
            advanceTo(85)
        }
        val list = trace.work(26L..85L, display = Display.PLAYER_LIST)
        val sidebar = trace.work(26L..85L, display = Display.SIDEBAR)
        // Equal rich frames are shared across players. Only actual visual changes need packets.
        assertEquals(HudWork(renders = 4, conversions = 4, scheduled = 120, packets = 30, bytes = 14710), list)
        assertEquals(HudWork(renders = 8, conversions = 8, scheduled = 120, packets = 18, bytes = 3340), sidebar)
    }

    @Test
    fun `two viewers share equal rich animation frames and static footer conversions`() {
        val inputs = mapOf(
            "advanced.yml" to "usingConfig: true\ntextFormat: minimessage",
            "animations/step.txt" to "[2]<green>A</green>\n[2]<red>B</red>",
            "player-list.yml" to "header: '\${step}'\nfooter: Lobby\nupdateIntervalMilliseconds: 50",
            "scoreboard.yml" to "enabled: false",
        )
        val trace = withScenarioFiles(inputs) { folder ->
            scenario("1.20.4", folder) {
                join("Alice")
                join("Bob")
                advanceTo(5)
                for (name in listOf("Alice", "Bob")) {
                    assertEquals("§aA", client(name).apply { playerListOpen = true }.playerList!!.header)
                }
            }
        }
        val work = trace.work(display = Display.PLAYER_LIST)
        assertEquals(6, work.packets)
        assertEquals(3, work.renders)
        assertEquals(3, work.conversions)
    }

    @Test
    fun `fixed rich aliases deliver once then stay idle until roster changes`() {
        val inputs = mapOf(
            "advanced.yml" to "usingConfig: true\ntextFormat: minimessage",
            "placeholder.yml" to "aliases: {brand: '<green>Lobby</green>'}",
            "player-list.yml" to "header: '%{brand}'\nfooter: '%{name}'",
            "scoreboard.yml" to "title: '%{brand}'\nrows: [{text: '%{name}', value: '%{online}'}]",
        )
        val trace = withScenarioFiles(inputs) { folder ->
            scenario("1.20.4", folder) {
                join("Alice")
                advanceTo(50)
                assertEquals("§aLobby", client("Alice").sidebar!!.title)
                join("Bob")
                advanceTo(53)
                assertEquals("Bob", client("Bob").sidebar!!.rows.single().text)
                disconnect("Bob")
                advanceTo(56)
            }
        }
        for (display in listOf(Display.PLAYER_LIST, Display.SIDEBAR)) {
            val first = trace.work(0L..4, "Alice", display)
            assertEquals(if (display == Display.PLAYER_LIST) 2 else 3, first.renders)
            assertEquals(first.renders, first.conversions)
            assertEquals(HudWork(), trace.work(5L..49, "Alice", display))
        }
        assertEquals(2, trace.work(50L..56, "Alice", Display.SIDEBAR).renders)
    }

    @Test
    fun `hidden legacy scores share static fields across viewers`() {
        val files = mapOf(
            "advanced.yml" to "usingConfig: true\ntextFormat: legacy",
            "player-list.yml" to "enabled: false",
            "scoreboard.yml" to "title: Stats\nshowScores: false\nrows: [Rules, Rules]",
        )
        val trace = withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                join("Alice")
                join("Bob")
                advanceTo(21)
                assertEquals(listOf("Rules", "Rules"), client("Alice").sidebar!!.rows.map { it.text })
            }
        }
        assertEquals(2, trace.work(display = Display.SIDEBAR).renders)
        assertEquals(HudWork(), trace.work(3L..21, display = Display.SIDEBAR))
    }

    @Test
    fun `one configuration shares fixed text but applies each player's own displays`() {
        fun inputs(title: String) = mapOf(
            "advanced.yml" to "usingConfig: true\n",
            "player-list.yml" to "header: '$title'\nfooter: Lobby\nworlds:\n  island:\n    header: Island\n    footer: Lobby\n",
            "scoreboard.yml" to "title: '$title'\ncontent: Rules\n",
        )
        val trace = scenario("1.20.4") {
            val alice = join("Alice")
            join("Bob")
            advanceTo(5)
            reload(inputs("&aWelcome"))
            fun header(name: String) = client(name).apply { playerListOpen = true }.playerList!!.header
            advanceTo(8)
            for (name in listOf("Alice", "Bob")) {
                assertEquals("§aWelcome", header(name))
                assertEquals("§aWelcome", client(name).sidebar!!.title)
                assertEquals("Rules", client(name).sidebar!!.rows.single().text)
            }
            changeWorld("Alice", "island")
            advanceTo(11)
            assertEquals("Island", header("Alice"))
            assertEquals("§aWelcome", header("Bob"))
            api.playerLists.show(alice, "Island", "Lobby")
            advanceTo(14)
            assertEquals("Island", header("Alice"))
            reload(inputs("News"))
            advanceTo(17)
            assertEquals("News", header("Bob"))
            assertEquals("Island", header("Alice"))
            assertEquals("News", client("Alice").sidebar!!.title)
        }
        assertEquals(3, trace.work(5L..7).renders)
        assertEquals(1, trace.work(8L..10).renders)
        assertEquals(HudWork(), trace.work(8L..13, "Bob"))
        assertEquals(1, trace.work(11L..13, "Alice").packets)
        assertEquals(3, trace.work(14L..17).renders)
        assertEquals(HudWork(), trace.work(14L..17, "Alice", Display.PLAYER_LIST))
    }

    @Test
    fun `fixed HUD fields stay idle for fifty days and after everyone disconnects`() {
        val trace = scenario("1.20.4") {
            for (name in listOf("Alice", "Bob")) {
                val player = join(name)
                api.playerLists.show(player, "[2]&aHello", "Lobby")
                api.sidebars.show(player, "Stats", listOf("Coins", "", "Coins"))
            }
            advanceTo(2)
            // One minute per tick crosses even a UInt millisecond deadline.
            timing(tps = 1, lagMillis = 59_000)
            advanceTo(72_002)
            for (name in listOf("Alice", "Bob")) {
                val client = client(name).apply { playerListOpen = true }
                assertEquals("§aHello", client.playerList!!.header)
                assertEquals("Lobby", client.playerList!!.footer)
                assertEquals("Stats", client.sidebar!!.title)
                assertEquals(listOf("Coins", "", "Coins"), client.sidebar!!.rows.map { it.text })
                disconnect(name)
            }
            advanceTo(144_004)
        }
        assertEquals(HudWork(), trace.work(3L..72_001))
        assertEquals(HudWork(), trace.work(72_004L..144_004))
    }

    @Test
    fun `a retired opt-out cannot repeat unchanged Player list and Sidebar frames`() {
        val inputs = mapOf(
            "advanced.yml" to "usingConfig: false\npreventDuplicatePackets: false\n",
            "animations/repeat.txt" to "[0;2;0]Blue\n[0;2;0]Blue\n",
        )
        val trace = withScenarioFiles(inputs) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                val frame = $$"${repeat}"
                api.playerLists.show(alice, frame, "")
                api.sidebars.show(alice, frame, listOf(frame))
                advanceTo(12)
                val client = client("Alice").apply { playerListOpen = true }
                assertEquals("Blue", client.playerList!!.header)
                assertEquals("Blue", client.sidebar!!.title)
                assertEquals("Blue", client.sidebar!!.rows.single().text)
            }
        }
        assertEquals(
            HudWork(renders = 2, conversions = 4, scheduled = 4, packets = 8, bytes = 272, preparedFrames = 2),
            trace.work(0L..2),
        )
        assertEquals(HudWork(), trace.work(3L..12))
    }

    @Test
    fun `an idle server does no HUD work`() {
        val trace = scenario("1.20.4") { advanceTo(1200) }
        assertEquals(HudWork(), trace.work())
    }

    @Test
    fun `a static Player list has one initial delivery and no recurring work`() {
        val trace = scenario("1.20.4") {
            val alice = join("Alice")
            api.playerLists.show(alice, "Hello", "")
            advanceTo(1)
            assertEquals(listOf(PlayerListPacket.HeaderFooter("Hello", "")), decoded("Alice"))
            advanceTo(1200)
            assertEquals("Hello", client("Alice").apply { playerListOpen = true }.playerList!!.header)
        }
        assertEquals(
            HudWork(renders = 2, conversions = 2, scheduled = 2, packets = 1, bytes = 12),
            trace.work(0L..1, "Alice", Display.PLAYER_LIST),
        )
        assertEquals(HudWork(), trace.work(2L..1200))
    }

    @Test
    fun `a quiet Player list still expands placeholders before a rank change reaches the client`() {
        val guest = IntegrationResponses(ranks = mapOf("Alice" to "Guest"))
        val trace = scenario("1.20.4", integrations = guest) {
            api.playerLists.show(join("Alice"), "%hud_rank%", "%{name}")
            advanceTo(25)
            assertEquals("Guest", client("Alice").apply { playerListOpen = true }.playerList!!.header)
            integrations(IntegrationResponses(ranks = mapOf("Alice" to "Guide")))
            advanceTo(45)
            assertEquals("Guide", client("Alice").apply { playerListOpen = true }.playerList!!.header)
            assertEquals(listOf(1L, 41L), packets("Alice").map { it.tick })
        }
        assertEquals(HudWork(), trace.work(2L..19))
        assertEquals(HudWork(lookups = 1, scheduled = 1), trace.work(20L..20))
        assertEquals(HudWork(lookups = 1, scheduled = 1), trace.work(2L..25))
        assertEquals(
            HudWork(renders = 1, lookups = 1, conversions = 1, scheduled = 2, packets = 1, bytes = 17),
            trace.work(26L..45),
        )
    }

    @Test
    fun `a static Sidebar delivers its heading and row once per player`() {
        val trace = scenario("1.20.4") {
            val alice = join("Alice")
            val bob = join("Bob")
            api.sidebars.show(alice, "Stats", listOf("Coins"))
            api.playerLists.show(bob, "Hello", "")
            advanceTo(2)
            assertEquals("Stats", client("Alice").sidebar!!.title)
            assertEquals("Coins", client("Alice").sidebar!!.rows.single().text)
            advanceTo(1200)
            assertEquals("Coins", client("Alice").sidebar!!.rows.single().text)
        }
        assertEquals(
            HudWork(renders = 2, conversions = 2, scheduled = 2, packets = 7, bytes = 263),
            trace.work(0L..2, "Alice", Display.SIDEBAR),
        )
        assertEquals(HudWork(), trace.work(player = "Bob", display = Display.SIDEBAR))
        assertEquals(HudWork(), trace.work(3L..1200))
    }

    @Test
    fun `automatic and forced Replays preserve Actionbar refresh work and Title timing`() {
        // Sizes include the ID in the independent Hello captures in ActionbarDeliveryTest.
        for ((version, adapter, size) in listOf(
            Triple("1.8.8", null, 10L),
            Triple("1.20.4", null, 32L),
            Triple("1.20.4", "nms-v1_20_R3", 9L),
        )) {
            fun run() = scenario(version, adapter = adapter) {
                val alice = join("Alice")
                api.titles.show(alice, "Quest", "Active", Timing.createStatic(6000u))
                api.actionbars.send(alice, "Hello")
                advanceTo(51)
                assertEquals(0.5, client("Alice").actionbarOpacity)
                api.actionbars.send(alice, "Hello")
                advanceTo(52)
                assertEquals(1.0, client("Alice").actionbarOpacity)
                advanceTo(111)
                assertEquals("Hello", client("Alice").actionbar)
                advanceTo(112)
                assertEquals(null, client("Alice").actionbar)
                assertEquals("Quest", client("Alice").title)
                assertEquals(
                    listOf(TitlePacket.Times(0, 140, 0), TitlePacket.Title("Quest"), TitlePacket.Subtitle("Active")),
                    decoded("Alice").filterIsInstance<TitlePacket>(),
                )
                assertEquals(listOf(1L, 1L, 1L, 1L, 52L), packets("Alice").map { it.tick })
            }
            val trace = run()
            val refresh = HudWork(renders = 1, conversions = 1, scheduled = 3, packets = 1, bytes = size)
            assertEquals(refresh, trace.work(0L..50, "Alice", Display.ACTIONBAR))
            assertEquals(refresh, trace.work(51L..112, "Alice", Display.ACTIONBAR))
            assertEquals(2, trace.work(display = Display.TITLE).renders)
            val replay = run()
            replay.assertMatches(trace)
            assertEquals(trace.operations, replay.operations)
        }
    }
}
