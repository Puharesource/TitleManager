package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.bukkit.api.sidebar
import dev.tarkan.titlemanager.engine.animation.AnimationFrame
import dev.tarkan.titlemanager.engine.animation.typewriter
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.engine.placeholder.Request
import dev.tarkan.titlemanager.engine.placeholder.placeholder
import dev.tarkan.titlemanager.engine.playback.Content
import dev.tarkan.titlemanager.engine.text.InlineElement
import dev.tarkan.titlemanager.engine.text.RichStyle
import dev.tarkan.titlemanager.engine.text.RichText
import dev.tarkan.titlemanager.hud.ScoreFormat
import dev.tarkan.titlemanager.hud.Sidebar
import dev.tarkan.titlemanager.hud.SidebarPacket
import dev.tarkan.titlemanager.hud.SidebarRow
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarDefinition
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarLine
import dev.tarkan.titlemanager.minecraft.hud.sidebar.literal
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerResourcePackStatusEvent
import org.bukkit.event.player.PlayerResourcePackStatusEvent.Status
import org.mockbukkit.mockbukkit.MockBukkit
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InstalledSidebarTest {
    @Test
    fun `string lines stay bottom first and a structured replacement reads top first`() {
        val trace = scenario("1.20.4") {
            val alice = join("Alice")
            val guide = MockBukkit.createMockPlugin("Guide")
            val first = TitleManagerServices.requireFor(guide).sidebars
            val second = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Arena")).sidebars
            val old = first.show(alice, "Guide", listOf("Bottom", "", "Top"))
            advanceTo(2)
            val rows = listOf(SidebarRow("Top", 2), SidebarRow("", 1), SidebarRow("Bottom", 0))
            assertEquals(Sidebar("Guide", rows), client("Alice").sidebar)
            val current = second.show(
                alice,
                sidebar {
                    title("Arena")
                    row("First")
                    emptyRow()
                    row("Last")
                },
            )
            assertTrue(old.isClosed)
            old.close()
            alice.server.pluginManager.disablePlugin(guide)
            advanceTo(200)
            assertEquals(Sidebar("Arena", listOf(SidebarRow("First", null), SidebarRow("", null), SidebarRow("Last", null))), client("Alice").sidebar)
            disconnect("Alice")
            assertTrue(current.isClosed)
        }
        assertEquals(HudWork(), trace.work(5L..199))
        assertTrue(trace.packets.none { it.tick in 5L..199 })
    }

    @Test
    fun `pack failure and a fallback edit refresh only affected fields on the current timeline`() {
        val pack = UUID.randomUUID()
        fun settings(label: String) = mapOf("advanced.yml" to "usingConfig: false\nfontFallbacks:\n  hud:logo: {packId: $pack, text: $label}")
        val logo = literal(RichText("\uE000", RichStyle().withFont("hud:logo")))
        val title = typewriter("Go", 250)
        val design = SidebarDefinition.builder().heading(logo)
            .row(SidebarLine(logo, logo)).row(SidebarLine(Content { time, _ -> title.frameAt(time) })).build()
        val trace = scenario("1.20.4") {
            reload(settings("Shop"))
            val alice = join("Alice")
            val session = TitleManagerServices.requireFor(MockBukkit.createMockPlugin()).sidebars.show(alice, design)
            fun checkBoard(text: String, timer: String) {
                val rows = listOf(SidebarRow(text, 1, text), SidebarRow(timer, null))
                assertEquals(Sidebar(text, rows), client("Alice").sidebar)
                assertTrue(!session.isClosed)
            }
            advanceTo(1)
            checkBoard("\uE000", "")
            alice.server.pluginManager.callEvent(PlayerResourcePackStatusEvent(alice, pack, Status.DECLINED))
            checkBoard("Shop", "")
            advanceTo(4)
            reload(settings("Store"))
            advanceTo(5)
            checkBoard("Store", "G")
            alice.server.pluginManager.callEvent(PlayerResourcePackStatusEvent(alice, pack, Status.SUCCESSFULLY_LOADED))
            advanceTo(10)
            checkBoard("\uE000", "Go")
            advanceTo(60)
        }
        assertEquals(3, trace.work(1L..3).conversions)
        assertEquals(HudWork(), trace.work(11L..60))
    }

    @Test
    fun `a failed timed row leaves the heading on its original timeline`() {
        val heading = typewriter("Shop", 100)
        val broken = Content { time, _ ->
            check(time == 0L) { "Balance unavailable" }
            AnimationFrame(RichText("Coins"), 100)
        }
        val design = SidebarDefinition.builder().heading(Content { time, _ -> heading.frameAt(time) }).row(SidebarLine(broken)).build()
        val trace = scenario("1.20.4") {
            val alice = join("Alice")
            TitleManagerServices.requireFor(MockBukkit.createMockPlugin()).sidebars.show(alice, design)
            advanceTo(2)
            assertEquals("S", client("Alice").sidebar!!.title)
            advanceTo(8)
            assertEquals(Sidebar("Shop", listOf(SidebarRow("Coins", null))), client("Alice").sidebar)
            advanceTo(60)
        }
        assertEquals(4, trace.work(2L..8).conversions)
        assertEquals(HudWork(), trace.work(9L..60))
    }

    @Test
    fun `a shared Shop has independent owners and no recurring work`() {
        val design = SidebarDefinition.builder().heading("Shop").row("Coins", "10").row("").row("Home").build()
        val shop = Sidebar("Shop", listOf(SidebarRow("Coins", 2, "10"), SidebarRow("", null), SidebarRow("Home", null)))
        for (route in listOf(null, "nms-v1_20_R3")) {
            val trace = scenario("1.20.4", adapter = route) {
                val alice = join("Alice")
                val bob = join("Bob")
                val quest = MockBukkit.createMockPlugin("Quest")
                val first = TitleManagerServices.requireFor(quest).sidebars
                val second = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Market")).sidebars
                advanceTo(1)
                val old = first.show(alice, design)
                val current = second.show(bob, design)
                assertEquals(SupportLevel.FULL, current.support.level)
                advanceTo(2)
                assertEquals(shop, client("Alice").sidebar)
                assertEquals(shop, client("Bob").sidebar)
                alice.server.pluginManager.disablePlugin(quest)
                assertTrue(old.isClosed)
                advanceTo(1200)
                assertNull(client("Alice").sidebar)
                assertEquals(shop, client("Bob").sidebar)
                disconnect("Bob")
                assertTrue(current.isClosed)
            }
            assertEquals(HudWork(), trace.work(3L..1199))
        }
    }

    @Test
    fun `native score styling and custom replacements degrade explicitly on old targets`() {
        val design = SidebarDefinition.legacyBuilder().heading("Shop")
            .row("Total").scoreStyle(RichStyle().withColor("gold").withBold(true))
            .row("Caption", "")
            .row(SidebarLine(literal("Coins"), literal("35"), null, null, literal("Balance 35")))
            .build()
        for ((version, adapter) in listOf("1.20.4" to null, "1.20.4" to "nms-v1_20_R3", "1.20.2" to null, "1.20.2" to "nms-v1_20_R2")) {
            scenario(version, adapter = adapter) {
                val alice = join("Alice")
                val session = TitleManagerServices.requireFor(MockBukkit.createMockPlugin()).sidebars.show(alice, design)
                advanceTo(1)
                val rows = if (version == "1.20.4") {
                    assertEquals(SupportLevel.FULL, session.support.level)
                    listOf(SidebarRow("Coins", 2, "35"), SidebarRow("Caption", null), SidebarRow("Total", 0, "§6§l0"))
                } else {
                    assertEquals(SupportLevel.DEGRADED, session.support.level)
                    assertContains(session.support.reason, "inline")
                    assertContains(checkNotNull(hudWarning), "inline")
                    listOf(SidebarRow("Balance 35", 2), SidebarRow("Caption", 1), SidebarRow("Total", 0))
                }
                assertEquals(Sidebar("Shop", rows), client("Alice").sidebar)
            }
        }
    }

    @Test
    fun `one fixed value changes then a shortened board removes its top score before replacement`() {
        fun design(value: String) = SidebarDefinition.builder().heading("Shop").row("Ping", value).row("End").build()
        val shorter = SidebarDefinition.builder().heading("Shop").row("End").build()
        for (route in listOf(null, "nms-v1_20_R3")) {
            val trace = scenario("1.20.4", adapter = route) {
                val alice = join("Alice")
                val shop = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Shop")).sidebars
                advanceTo(1)
                val first = shop.show(alice, design("10"))
                fun stream() = decoded("Alice").filterIsInstance<SidebarPacket>()
                val original = stream()
                val coins = original.filterIsInstance<SidebarPacket.Score>().single { it.value == 1 }
                advanceTo(2)
                first.update(design("61ms"))
                // Fixed text from the independent Paper capture in SidebarValueTest.
                val packet = packets("Alice").last()
                assertEquals(0x5f, packet.id)
                assertEquals("010208000436316d73", packet.payload.toHexString().takeLast(18))
                assertEquals(listOf(coins.copy(format = ScoreFormat.Fixed("61ms"))), stream().drop(original.size))
                assertEquals(SidebarRow("Ping", 1, "61ms"), client("Alice").sidebar!!.rows.first())
                advanceTo(3)
                first.update(shorter)
                assertEquals(listOf(SidebarRow("End", null)), client("Alice").sidebar!!.rows)
                assertEquals(2, stream().drop(original.size + 1).size)
                advanceTo(4)
                val replacement = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Market")).sidebars.show(alice, shorter)
                assertTrue(first.isClosed)
                assertEquals(2, stream().filterIsInstance<SidebarPacket.Display>().count { it.name.isNotEmpty() })
                first.update(design("99"))
                first.close()
                advanceTo(5)
                assertEquals(listOf(SidebarRow("End", null)), client("Alice").sidebar!!.rows)
                replacement.close()
                assertNull(client("Alice").sidebar)
            }
            assertEquals(1, trace.work(2L..2).conversions)
            assertEquals(0, trace.work(3L..3).conversions)
        }
    }

    @Test
    fun `the Shop preview advances across a stall and only the subscribed balance changes`() {
        val title = typewriter("Shop", 50)
        val coins = placeholder("coins")
        val design = SidebarDefinition.builder()
            .heading(Content { time, _ -> title.frameAt(time) })
            .row(SidebarLine(literal("Coins"), Content { _, input -> AnimationFrame(checkNotNull(input.display(coins)), null) }))
            .row("Home").row("").row("Again").row("Again").build()
        for (route in listOf(null, "nms-v1_20_R3")) {
            val trace = scenario("1.20.4", adapter = route) {
                val alice = join("Alice")
                var balance = 10
                val inputs = Placeholders<Player>().provider("coins") { _, _ -> balance }
                val sidebars = TitleManagerServices.requireFor(MockBukkit.createMockPlugin()).sidebars
                advanceTo(1)
                val display = sidebars.show(alice, design, inputs)
                timing(lagMillis = 125)
                advanceTo(2)
                timing(lagMillis = 0)
                val rows = listOf(SidebarRow("Coins", 4, "10"), SidebarRow("Home", null), SidebarRow("", null), SidebarRow("Again", null), SidebarRow("Again", null))
                assertEquals(Sidebar("Sho", rows), client("Alice").sidebar)
                advanceTo(3)
                assertEquals(Sidebar("Shop", rows), client("Alice").sidebar)
                advanceTo(4)
                balance = 35
                display.changed(Request("coins"))
                assertEquals(listOf(SidebarRow("Coins", 4, "35")) + rows.drop(1), client("Alice").sidebar!!.rows)
                advanceTo(5)
                display.changed(Request("coins"))
                advanceTo(1200)
                display.close()
            }
            assertEquals(1, trace.work(2L..2).packets)
            assertEquals(HudWork(renders = 1, lookups = 1, conversions = 1, scheduled = 1, packets = 1, bytes = if (route == null) 31 else 27), trace.work(4L..4))
            assertEquals(HudWork(lookups = 1, scheduled = 1), trace.work(5L..1199))
        }
    }

    @Test
    fun `reload retains the connection until a replacement or disconnect retires its handle`() {
        val trace = scenario("1.20.4") {
            val sidebars = TitleManagerServices.requireFor(MockBukkit.createMockPlugin()).sidebars
            val title = typewriter("Old", 250)
            val old = SidebarDefinition.builder().heading(Content { time, _ -> title.frameAt(time) }).build()
            val fresh = SidebarDefinition.builder().heading("Fresh").build()
            repeat(8) {
                val player = join("Alice")
                val stale = sidebars.show(player, old)
                disconnect("Alice")
                assertTrue(stale.isClosed)
                assertFailsWith<IllegalStateException> { sidebars.show(player, old) }
            }
            val player = join("Alice")
            val stale = sidebars.show(player, old)
            reload(mapOf("advanced.yml" to "usingConfig: false"))
            assertTrue(!stale.isClosed)
            sidebars.show(player, fresh)
            assertTrue(stale.isClosed)
            stale.update(old)
            stale.close()
            advanceTo(100)
            assertEquals("Fresh", client("Alice").sidebar!!.title)
        }
        assertEquals(HudWork(), trace.work(4L..99))
    }

    @Test
    fun `a failed initial provider leaves no unowned objective`() {
        scenario("1.20.4") {
            val alice = join("Alice")
            val sidebars = TitleManagerServices.requireFor(MockBukkit.createMockPlugin()).sidebars
            val broken = SidebarDefinition.builder().heading(Content { _, _ -> error("missing balance") }).build()
            assertFailsWith<IllegalStateException> { sidebars.show(alice, broken) }
            assertNull(client("Alice").sidebar)
        }
    }

    @Test
    fun `a different clipped tail costs one conversion and sends nothing across the Spigot limit change`() {
        for ((version, limit) in mapOf("1.12.2" to 32, "1.13" to 128)) {
            val text = "A".repeat(limit)
            fun design(tail: String) = SidebarDefinition.legacyBuilder().heading("Shop").row(text + tail).build()
            fun run(route: String?) = scenario(version, adapter = route) {
                val player = join("Alice")
                val sidebars = TitleManagerServices.requireFor(MockBukkit.createMockPlugin()).sidebars
                advanceTo(1)
                val display = sidebars.show(player, design("X"))
                assertContains(display.support.reason, "$limit UTF-16")
                assertEquals(SupportLevel.DEGRADED, display.support.level)
                advanceTo(2)
                display.update(design("Y"))
                advanceTo(10)
                assertEquals(Sidebar("Shop", listOf(SidebarRow(text, 0))), client("Alice").sidebar)
            }
            val automatic = run(null)
            run(automatic.adapter).assertMatches(automatic)
            assertEquals(HudWork(renders = 1, conversions = 1, scheduled = 1), automatic.work(2L..10))
        }
    }

    @Test
    fun `an impossible icon rejects an edit before removing scores and a literal alternative reports degradation`() {
        class Badge(override val fallback: String?) : InlineElement
        fun badges(fallback: String?) = SidebarDefinition.builder()
            .heading(literal(RichText(element = Badge(fallback))))
            .row("Member").build()
        scenario("1.20.4") {
            val alice = join("Alice")
            val design = SidebarDefinition.builder().heading("Shop").row("Coins").row("Exit").build()
            val session = TitleManagerServices.requireFor(MockBukkit.createMockPlugin()).sidebars.show(alice, design)
            val sent = packets("Alice")
            assertFailsWith<IllegalArgumentException> { session.update(badges(null)) }
            assertEquals(sent, packets("Alice"))
            session.update(badges("<gold>"))
            assertEquals(SupportLevel.DEGRADED, session.support.level)
            assertEquals(Sidebar("<gold>", listOf(SidebarRow("Member", null))), client("Alice").sidebar)
        }
    }
}
