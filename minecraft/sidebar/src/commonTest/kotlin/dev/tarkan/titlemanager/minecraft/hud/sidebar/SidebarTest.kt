@file:OptIn(dev.tarkan.titlemanager.ExperimentalTitleManagerApi::class)

package dev.tarkan.titlemanager.minecraft.hud.sidebar

import dev.tarkan.titlemanager.engine.animation.AnimationFrame
import dev.tarkan.titlemanager.engine.animation.typewriter
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.engine.placeholder.Request
import dev.tarkan.titlemanager.engine.placeholder.placeholder
import dev.tarkan.titlemanager.engine.playback.Content
import dev.tarkan.titlemanager.engine.playback.Playback
import dev.tarkan.titlemanager.engine.text.RichStyle
import dev.tarkan.titlemanager.engine.text.RichText
import dev.tarkan.titlemanager.minecraft.platform.MinecraftPlatform
import dev.tarkan.titlemanager.minecraft.platform.PlayerConnection
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

class SidebarTest {
    private val inputs = Placeholders<String>().evaluate("Alex")

    @Test
    fun repeatedAndBlankRowsOccupyTheirOwnSlots() {
        val builder = SidebarDefinition.builder().heading("Items").row("Top").row("").row("Top")
        val small = builder.build()
        repeat(12) { builder.row("") }
        val state = builder.build().frameAt(0, inputs, true)
        assertEquals("Items", state.heading.plainText())
        assertEquals(15, state.rows.size)
        assertEquals(listOf("Top", "", "Top"), state.rows.take(3).map { it.text.plainText() })
        assertEquals((14 downTo 0).toList(), state.rows.map { it.score })
        state.rows.forEach { assertNull(it.value) }
        assertEquals(3, small.frameAt(0, inputs, true).rows.size)
        assertFailsWith<IllegalArgumentException> { builder.row("").build() }
    }

    @Test
    fun legacyAndStructuredLayoutsPreserveScoresIndependentlyOfCustomValues() {
        val style = RichStyle().withColor("gold")
        val legacy = SidebarDefinition.legacyBuilder().row("Bottom").row("").row("Top").build()
        val state = legacy.frameAt(0, inputs, true)
        assertEquals(listOf("Top", "", "Bottom"), state.rows.map { it.text.plainText() })
        assertEquals(listOf("2", "1", "0"), state.rows.map { it.value?.plainText() })
        val layout = SidebarDefinition.builder().showScores(true).scoreStyle(style)
            .row("Top").row(SidebarLine(literal(""), null, false, null, null))
            .row("Coins", "42").row("Blank", "").build()
        val rows = layout.frameAt(0, inputs, true).rows
        assertEquals(listOf(3, 2, 1, 0), rows.map { it.score })
        assertEquals(listOf("3", null, "42", ""), rows.map { it.value?.plainText() })
        assertEquals(style, rows.first().value?.style)
        assertEquals(listOf(false, false, true, true), rows.map { it.custom })
    }

    @Test
    fun eachDeliveryChecksTheConnectionAndReportsTheEffectivePresentation() {
        val alice = PlayerConnection("Alice", "1")
        val bob = PlayerConnection("Bob", "1")
        val writes = mutableMapOf<PlayerConnection, SidebarState>()
        val delivery = object : SidebarDelivery {
            override fun show(player: PlayerConnection, state: SidebarState) {
                writes[player] = state
            }

            override fun clear(player: PlayerConnection) {
                writes.remove(player)
            }
        }
        val server = MinecraftPlatform.builder()
            .provide(Sidebars.delivery, delivery)
            .provide(Sidebars.customValues, CustomSidebarValues) {
                if (it == bob) Support(SupportLevel.UNKNOWN, "Client pending") else Support(SupportLevel.FULL, "Fixed score")
            }
            .build()
        val sidebars = Sidebars(server)
        val coins = RichText("12", RichStyle().withBold(true))
        val layout = SidebarDefinition.builder()
            .row(SidebarLine(literal("Coins"), literal(coins)))
            .row(SidebarLine(literal("Players"), literal("4"), null, null, literal("Four online")))
            .row("Time", "")
            .row("", "12ms")
            .row("Rank")
            .build()
        assertEquals(SupportLevel.FULL, sidebars.show(alice, layout, 0, inputs).level)
        assertEquals(coins, writes.getValue(alice).rows.first().value)
        val result = sidebars.show(bob, layout, 0, inputs)
        assertEquals(SupportLevel.DEGRADED, result.level)
        assertContains(result.reason, "Client pending")
        assertContains(result.reason, "inline")
        val state = writes.getValue(bob)
        assertEquals(listOf("Coins 12", "Four online", "Time", "12ms", "Rank"), state.rows.map { it.text.plainText() })
        assertEquals(coins, state.rows.first().text.runs().last())
        assertEquals(listOf("4", "3", "2", "1", "0"), state.rows.map { it.value?.plainText() })
        assertEquals(state.rows.map { it.text }, layout.frameAt(0, inputs, false).rows.map { it.text })
        val shorter = SidebarDefinition.builder().row("Rank").build()
        val instance = shorter.watch(Playback(Placeholders<PlayerConnection>()), bob, false) {}
        val stale = sidebars.show(alice, shorter.frameAt(0, inputs, false))
        assertEquals(SupportLevel.UNKNOWN, stale.level)
        assertEquals(5, writes.getValue(alice).rows.size)
        assertEquals(SupportLevel.DEGRADED, sidebars.show(bob, instance.current).level)
        assertEquals("Rank", writes.getValue(bob).rows.single().text.plainText())
        instance.close()
        val missing = Sidebars(MinecraftPlatform.builder().build()).show(bob, layout, 0, inputs)
        assertEquals(SupportLevel.UNAVAILABLE, missing.level)
        assertContains(missing.reason, "minecraft:sidebar")
        sidebars.clear(bob)
        assertEquals(setOf(alice), writes.keys)
    }

    @Test
    fun liveViewersShareHeadingAndRefreshOnlyChangedFields() {
        val reads = mutableListOf<String>()
        val rendered = mutableListOf<String>()
        val data = mutableMapOf("A/coins" to 10, "A/world" to "Home", "B/coins" to 15, "B/world" to "Home")
        val registry = Placeholders<String>().provider("data") { name, key ->
            val request = name + "/" + key
            reads.add(request)
            data[request]
        }
        fun field(key: String) = Content { _, values ->
            rendered.add(key)
            AnimationFrame(checkNotNull(values.display(placeholder("data", key))), null)
        }
        val title = typewriter("HUD", 50)
        val heading = Content { time, _ ->
            rendered.add("heading")
            title.frameAt(time)
        }
        val definition = SidebarDefinition.builder()
            .heading(heading)
            .row("Fixed").row(SidebarLine(field("world"))).row(SidebarLine(literal("Coins"), field("coins")))
            .build()
        val dirty = mutableListOf<String>()
        val live = Playback(registry)
        val alice = definition.watch(live, "A", true) { dirty.add("A") }
        val bob = definition.watch(live, "B", false) { dirty.add("B") }
        val initial = alice.current
        assertEquals("10", initial.rows.last().value?.plainText())
        assertEquals("Coins 15", bob.current.rows.last().text.plainText())
        assertEquals(listOf("heading", "world", "coins", "world", "coins"), rendered)
        assertEquals(4, reads.size)
        live.advanceTo(197)
        assertEquals("HUD", alice.current.heading.plainText())
        assertEquals("HUD", bob.current.heading.plainText())
        assertEquals(2, rendered.count { it == "heading" })
        assertNull(live.nextWakeMillis)
        rendered.clear()
        reads.clear()
        dirty.clear()
        repeat(50) { live.advanceTo(200L + it) }
        assertEquals(emptyList(), dirty)
        data["A/coins"] = 20
        live.changed("A", Request("data", "coins"))
        assertEquals("20", alice.current.rows.last().value?.plainText())
        assertEquals(listOf("A"), dirty)
        assertEquals(listOf("coins"), rendered)
        assertEquals(listOf("A/coins"), reads)
        data["A/world"] = "End"
        live.changed("A", Request("data", "world"))
        assertSame(initial.rows.first(), alice.current.rows.first())
        assertEquals("End", alice.current.rows[1].text.plainText())
        assertEquals("Home", bob.current.rows[1].text.plainText())
        assertEquals(listOf("coins", "world"), rendered)
        assertEquals(listOf("A/coins", "A/world"), reads)
        assertEquals(listOf("A", "A"), dirty)
        alice.close()
        alice.close()
        live.changed("A", Request("data", "world"))
        assertEquals(2, reads.size)
        assertFailsWith<IllegalStateException> { alice.current }
        bob.close()
    }
}
