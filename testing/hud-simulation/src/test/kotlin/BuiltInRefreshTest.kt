package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.engine.animation.AnimationFrame
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.engine.placeholder.Request
import dev.tarkan.titlemanager.engine.placeholder.placeholder
import dev.tarkan.titlemanager.engine.playback.Content
import dev.tarkan.titlemanager.engine.playback.Playback
import kotlin.test.Test
import kotlin.test.assertEquals

class BuiltInRefreshTest {
    @Test
    fun `a portable balance notification updates one Player list and releases work on disconnect`() {
        val balances = mutableMapOf("Alice" to 15, "Bob" to 7)
        val reads = mutableListOf<String>()
        val inputs = Placeholders<String>().provider("coins") { name, _ ->
            reads.add(name)
            balances[name]
        }
        val live = Playback(inputs)
        val balance = placeholder("coins")
        val field = Content { _, values -> AnimationFrame(values.display(balance)!!, null) }
        val trace = scenario("1.20.4") {
            fun start(name: String) {
                val player = join(name)
                live.watch(name, field) { api.playerLists.show(player, it.plainText(), "") }
            }
            fun header(name: String) = client(name).apply { playerListOpen = true }.playerList!!.header
            start("Alice")
            start("Bob")
            advanceTo(4)
            assertEquals("15", header("Alice"))
            balances["Alice"] = 25
            live.changed("Alice", Request("coins"))
            advanceTo(8)
            assertEquals("25", header("Alice"))
            assertEquals("7", header("Bob"))
            repeat(3) { round ->
                live.disconnect("Alice")
                disconnect("Alice")
                live.changed("Alice", Request("coins"))
                advanceTo(11L + round * 6)
                balances["Alice"] = 30 + round
                start("Alice")
                advanceTo(14L + round * 6)
                assertEquals((30 + round).toString(), header("Alice"))
            }
            advanceTo(200)
        }
        assertEquals(listOf("Alice", "Bob", "Alice", "Alice", "Alice", "Alice"), reads)
        assertEquals(HudWork(), trace.work(5L..200, "Bob"))
        assertEquals(HudWork(scheduled = 1, packets = 1, bytes = 9), trace.work(5L..8, "Alice"))
        assertEquals(HudWork(), trace.work(27L..200))
    }

    @Test
    fun `a join burst refreshes roster displays once even with a long display interval`() {
        val files = mapOf(
            "player-list.yml" to "updateIntervalMilliseconds: 3000",
            "scoreboard.yml" to "updateIntervalMilliseconds: 3000",
        )
        val trace = withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                api.playerLists.show(alice, "Welcome", "%{online} online")
                api.sidebars.show(alice, "Players", listOf("%{online} online"))
                advanceTo(3)
                join("Bob")
                join("Cal")
                advanceTo(5)
                val view = client("Alice").apply { playerListOpen = true }
                assertEquals("3 online", view.playerList!!.footer)
                assertEquals("3 online", view.sidebar!!.rows.single().text)
                advanceTo(70)
            }
        }
        assertEquals(1, trace.work(4L..5).formats)
        assertEquals(2, trace.work(4L..5).renders)
        assertEquals(1, trace.work(4L..5, display = Display.PLAYER_LIST).packets)
        assertEquals(HudWork(), trace.work(6L..70))
    }

    @Test
    fun `colors gradients and literal aliases stay idle while expanded tokens refresh`() {
        val files = mapOf("placeholder.yml" to "aliases: {label: Welcome, rank: '%hud_rank%'}")
        val initial = IntegrationResponses(ranks = mapOf("Bob" to "Guest"))
        val trace = withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder, integrations = initial) {
                val alice = join("Alice")
                api.playerLists.show(alice, "%{color:#fe5555}%{label}", "%{gradient:[#fe5555,#ffaa00,bold]Go}")
                api.sidebars.show(alice, "%{label}", emptyList())
                api.sidebars.show(join("Bob"), "%{rank}", emptyList())
                advanceTo(3)
                val list = client("Alice").apply { playerListOpen = true }.playerList!!
                assertEquals("§x§f§e§5§5§5§5Welcome", list.header)
                assertEquals("§x§f§e§5§5§5§5§lG§x§f§e§7§f§2§a§lo", list.footer)
                assertEquals("Welcome", client("Alice").sidebar!!.title)
                assertEquals("Guest", client("Bob").sidebar!!.title)
                integrations(IntegrationResponses(ranks = mapOf("Bob" to "Guide")))
                advanceTo(23)
                assertEquals("Guide", client("Bob").sidebar!!.title)
                advanceTo(200)
            }
        }
        assertEquals(HudWork(), trace.work(4L..200, "Alice"))
        // One initial sample, then exactly one lookup per elapsed second from that first sample.
        assertEquals((1L..200L step 20).toList(), (1L..200).filter { trace.work(it..it, "Bob").lookups > 0 })
        assertEquals(10, trace.work(1L..200, "Bob").lookups)
    }

    @Test
    fun `only the changed display name refreshes and account names stay idle`() {
        val trace = scenario("1.20.4") {
            for (name in listOf("Alice", "Bob")) {
                api.sidebars.show(join(name), "%{username}", listOf("%{nick}", "%{player}", "%{display-name}"))
            }
            advanceTo(41)
            updatePlayer("Alice", displayName = "Ace")
            advanceTo(63)
            assertEquals("Alice", client("Alice").sidebar!!.title)
            assertEquals(listOf("Ace", "Alice", "Ace"), client("Alice").sidebar!!.rows.map { it.text })
            assertEquals(listOf("Bob", "Bob", "Bob"), client("Bob").sidebar!!.rows.map { it.text })
        }
        // Both display names are read at ticks 20 and 40, even though neither changes.
        assertEquals(HudWork(lookups = 2), trace.work(20L..20))
        assertEquals(HudWork(lookups = 2), trace.work(40L..40))
        assertEquals(HudWork(lookups = 4), trace.work(3L..41))
        assertEquals(HudWork(), trace.work(42L..63, "Bob"))
        assertEquals(2, trace.work(42L..63).lookups)
        assertEquals(1, trace.work(42L..63).formats)
        assertEquals(2, trace.work(42L..63).renders)
    }

    @Test
    fun `joins and departures refresh shared totals once and respect each viewer's visibility`() {
        val trace = scenario("1.20.4") {
            fun counts(name: String) = client(name).sidebar!!.rows.map { it.text }
            for (name in listOf("Alice", "Bob")) {
                api.sidebars.show(join(name), "Players", listOf("%{safe-online}", "%{online}/%{max}"))
            }
            visibility("Alice", "Bob", false)
            advanceTo(5)
            assertEquals(listOf("2/20", "1"), counts("Alice"))
            assertEquals(listOf("2/20", "2"), counts("Bob"))
            join("Cal")
            advanceTo(9)
            assertEquals(listOf("3/20", "2"), counts("Alice"))
            assertEquals(listOf("3/20", "3"), counts("Bob"))
            disconnect("Cal")
            advanceTo(13)
            assertEquals(listOf("2/20", "1"), counts("Alice"))
            assertEquals(listOf("2/20", "2"), counts("Bob"))
            visibility("Alice", "Bob", true)
            advanceTo(36)
            assertEquals(listOf("2/20", "2"), counts("Alice"))
            capacity(80)
            advanceTo(60)
            assertEquals(listOf("2/80", "2"), counts("Bob"))
            advanceTo(101)
        }
        assertEquals(3, trace.work(6L..9).formats)
        assertEquals(3, trace.work(10L..12).formats)
        assertEquals(1, trace.work(13L..36).formats)
        assertEquals(HudWork(), trace.work(13L..36, "Bob"))
        assertEquals(1, trace.work(37L..60).formats)
        assertEquals(HudWork(lookups = 2), trace.work(61L..101))
    }

    @Test
    fun `one server clock follows each configuration's displayed fields across jumps and reloads`() {
        fun files(pattern: String) = mapOf(
            "placeholder.yml" to "dateFormat: \"$pattern\"\n",
            "advanced.yml" to "usingConfig: false\n",
        )
        val trace = withScenarioFiles(files("HH:mm 'seconds'")) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                val bob = join("Bob")
                for (player in listOf(alice, bob)) api.sidebars.show(player, "%{server-time}", listOf("%{server-time}"))
                advanceTo(43)
                assertEquals("00:00 seconds", client("Alice").sidebar!!.title)
                serverTime(java.time.Instant.parse("2026-03-01T22:48:59.600Z"))
                advanceTo(47)
                assertEquals("22:48 seconds", client("Bob").sidebar!!.title)
                advanceTo(54)
                assertEquals("22:49 seconds", client("Alice").sidebar!!.rows.single().text)
                serverTime(java.time.Instant.parse("2026-01-01T12:15:00Z"))
                advanceTo(58)
                assertEquals("12:15 seconds", client("Alice").sidebar!!.title)
                reload(files("HH:mm:ss"))
                api.sidebars.show(bob, "%{server-time}", emptyList())
                advanceTo(81)
                assertEquals("12:15:01", client("Bob").sidebar!!.title)
                assertEquals("12:15 seconds", client("Alice").sidebar!!.title)
                disconnect("Alice")
                disconnect("Bob")
                advanceTo(125)
            }
        }
        assertEquals(1, trace.work(0L..2).formats)
        assertEquals(HudWork(lookups = 41), trace.work(3L..43))
        assertEquals(3, trace.work(44L..57).formats)
        assertEquals(2, trace.work(58L..80).formats)
        assertEquals(HudWork(), trace.work(83L..125))
    }

    @Test
    fun `world changes move API fields to the right clocks and counts without refreshing other worlds`() {
        val trace = scenario("1.20.4") {
            val alice = join("Alice")
            val bob = join("Bob")
            val cal = join("Cal", world = "island")
            worldTime("island", 9000)
            for (player in listOf(alice, bob, cal)) {
                api.sidebars.show(player, "%{world} %{world-online}", listOf("%{12h-world-time}", "%{24h-world-time}"))
            }
            fun state(name: String) = client(name).sidebar!!.run { listOf(title) + rows.map { it.text } }
            advanceTo(5)
            assertEquals(listOf("world 2", "06:00", "06:00 AM"), state("Bob"))
            assertEquals(listOf("island 1", "15:00", "03:00 PM"), state("Cal"))
            worldTime("world", 13000)
            advanceTo(9)
            assertEquals(listOf("world 2", "19:00", "07:00 PM"), state("Alice"))
            changeWorld("Bob", "island")
            advanceTo(13)
            assertEquals(listOf("island 2", "15:00", "03:00 PM"), state("Bob"))
            assertEquals(state("Cal"), state("Bob"))
            assertEquals(listOf("world 1", "19:00", "07:00 PM"), state("Alice"))
            advanceTo(20)
            assertEquals(listOf("island 2", "15:01", "03:01 PM"), state("Bob"))
            disconnect("Cal")
            advanceTo(24)
            assertEquals(listOf("island 1", "15:01", "03:01 PM"), state("Bob"))
        }
        assertEquals(8, trace.work(0L..2).formats)
        assertEquals(HudWork(lookups = 12), trace.work(3L..5))
        assertEquals(2, trace.work(6L..8).formats)
        assertEquals(HudWork(), trace.work(6L..8, "Cal"))
        assertEquals(2, trace.work(9L..13).formats)
        assertEquals(2, trace.work(14L..20).formats)
    }

    @Test
    fun `raw world ticks and fractional seconds continue to update at tick frequency`() {
        val trace = withScenarioFiles(mapOf("placeholder.yml" to "dateFormat: 'ss.SSS'\n", "advanced.yml" to "usingConfig: false\n")) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                api.sidebars.show(alice, "%{world-time}", listOf("%{server-time}"))
                // Two ticks cover the configured debounce and Bukkit delivery.
                advanceTo(5)
                assertEquals("3", client("Alice").sidebar!!.title)
                assertEquals("00.150", client("Alice").sidebar!!.rows.single().text)
                advanceTo(6)
                timing(tps = 10, lagMillis = 25)
                advanceTo(12)
                assertEquals("11", client("Alice").sidebar!!.title)
                assertEquals("00.925", client("Alice").sidebar!!.rows.single().text)
                disconnect("Alice")
                advanceTo(40)
            }
        }
        assertEquals(26, trace.work().formats)
        assertEquals(HudWork(), trace.work(14L..40))
    }

    @Test
    fun `a fast clock cannot starve a slower display interval`() {
        val files = mapOf("scoreboard.yml" to "updateIntervalMilliseconds: 200")
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                api.sidebars.show(join("Alice"), "%{world-time}", emptyList())
                advanceTo(6)
                assertEquals("4", client("Alice").sidebar!!.title)
                advanceTo(10)
                assertEquals("8", client("Alice").sidebar!!.title)
            }
        }
    }

    @Test
    fun `account names stay fixed while adjacent totals change across reconnects`() {
        val trace = scenario("1.20.4") {
            fun start() = api.playerLists.show(join("Alice"), "Hi %{player}", "%{username} %{online}")
            fun list() = client("Alice").apply { playerListOpen = true }.playerList!!
            start()
            advanceTo(3)
            assertEquals("Hi Alice", list().header)
            assertEquals("Alice 1", list().footer)
            updatePlayer("Alice", displayName = "Ace")
            join("Bob")
            advanceTo(27)
            assertEquals("Hi Alice", list().header)
            assertEquals("Alice 2", list().footer)
            disconnect("Alice")
            advanceTo(30)
            start()
            advanceTo(33)
            assertEquals("Hi Alice", list().header)
            assertEquals("Alice 2", list().footer)
            advanceTo(76)
        }
        assertEquals(1, trace.work(4L..27).formats)
        assertEquals(1, trace.work(4L..27).renders)
        assertEquals(HudWork(), trace.work(34L..76))
    }
}
