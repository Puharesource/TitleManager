package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.PlayerListPacket
import dev.tarkan.titlemanager.hud.TitlePacket
import dev.tarkan.titlemanager.time.Timing
import kotlin.test.Test
import kotlin.test.assertEquals

class WorkScenarioTest {
    @Test
    fun `a retired opt-out cannot repeat unchanged Player list and Sidebar frames`() {
        val inputs = mapOf(
            "advanced.yml" to "usingConfig: false\npreventDuplicatePackets: false\n",
            "animations/repeat.txt" to "[0;2;0]Blue\n[0;2;0]Blue\n"
        )
        val trace = withViewerFiles(inputs) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                val frame = "\${repeat}"
                api.setPlayerListHeaderAndFooter(alice, frame, "")
                api.setSidebar(alice, frame, listOf(frame))
                advanceTo(12)
                val client = client("Alice").apply { playerListOpen = true }
                assertEquals("Blue", client.playerList!!.header)
                assertEquals("Blue", client.sidebar!!.title)
                assertEquals("Blue", client.sidebar!!.rows.single().text)
            }
        }
        assertEquals(HudWork(renders = 4, conversions = 4, scheduled = 6, packets = 8, bytes = 272),
            trace.work(0L..2))
        assertEquals(HudWork(renders = 20, scheduled = 30), trace.work(3L..12))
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
            api.setPlayerListHeaderAndFooter(alice, "Hello", "")
            advanceTo(1)
            assertEquals(listOf(PlayerListPacket.HeaderFooter("Hello", "")), decoded("Alice"))
            advanceTo(1200)
            assertEquals("Hello", client("Alice").apply { playerListOpen = true }.playerList!!.header)
        }
        assertEquals(HudWork(renders = 2, conversions = 2, scheduled = 2, packets = 1, bytes = 12),
            trace.work(0L..1, "Alice", Display.PLAYER_LIST))
        assertEquals(HudWork(), trace.work(2L..1200))
    }

    @Test
    fun `a quiet Player list still expands placeholders before a rank change reaches the client`() {
        val guest = IntegrationResponses(ranks = mapOf("Alice" to "Guest"))
        val trace = scenario("1.20.4", integrations = guest) {
            api.setPlayerListHeaderAndFooter(join("Alice"), "%hud_rank%", "%{name}")
            advanceTo(25)
            assertEquals("Guest", client("Alice").apply { playerListOpen = true }.playerList!!.header)
            integrations(IntegrationResponses(ranks = mapOf("Alice" to "Guide")))
            advanceTo(45)
            assertEquals("Guide", client("Alice").apply { playerListOpen = true }.playerList!!.header)
            assertEquals(listOf(1L, 42L), packets("Alice").map { it.tick })
        }
        assertEquals(HudWork(), trace.work(2L..19))
        assertEquals(HudWork(lookups = 1, scheduled = 1), trace.work(20L..20))
        assertEquals(HudWork(renders = 2, lookups = 2, scheduled = 3), trace.work(2L..25))
        assertEquals(HudWork(renders = 2, lookups = 2, conversions = 2, scheduled = 4, packets = 1, bytes = 17),
            trace.work(26L..45))
    }

    @Test
    fun `a static Sidebar delivers its heading and row once per player`() {
        val trace = scenario("1.20.4") {
            val alice = join("Alice")
            val bob = join("Bob")
            api.setSidebar(alice, "Stats", listOf("Coins"))
            api.setPlayerListHeaderAndFooter(bob, "Hello", "")
            advanceTo(2)
            assertEquals("Stats", client("Alice").sidebar!!.title)
            assertEquals("Coins", client("Alice").sidebar!!.rows.single().text)
            advanceTo(1200)
            assertEquals("Coins", client("Alice").sidebar!!.rows.single().text)
        }
        assertEquals(HudWork(renders = 2, conversions = 2, scheduled = 2, packets = 7, bytes = 263),
            trace.work(0L..2, "Alice", Display.SIDEBAR))
        assertEquals(HudWork(), trace.work(player = "Bob", display = Display.SIDEBAR))
        assertEquals(HudWork(), trace.work(3L..1200))
    }

    @Test
    fun `automatic and forced Replays preserve Actionbar refresh work and Title timing`() {
        // Sizes include the ID in the independent Hello captures in ActionbarDeliveryTest.
        for ((version, adapter, size) in listOf(
            Triple("1.8.8", null, 10L), Triple("1.20.4", null, 32L), Triple("1.20.4", "nms-v1_20_R3", 9L)
        )) {
            fun run() = scenario(version, adapter = adapter) {
                val alice = join("Alice")
                api.showTitle(alice, "Quest", "Active", Timing.createStatic(6000u))
                api.sendActionbar(alice, "Hello")
                advanceTo(51)
                assertEquals(0.5, client("Alice").actionbarOpacity)
                api.sendActionbar(alice, "Hello")
                advanceTo(52)
                assertEquals(1.0, client("Alice").actionbarOpacity)
                advanceTo(111)
                assertEquals("Hello", client("Alice").actionbar)
                advanceTo(112)
                assertEquals(null, client("Alice").actionbar)
                assertEquals("Quest", client("Alice").title)
                assertEquals(
                    listOf(TitlePacket.Times(0, 140, 0), TitlePacket.Title("Quest"), TitlePacket.Subtitle("Active")),
                    decoded("Alice").filterIsInstance<TitlePacket>()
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
