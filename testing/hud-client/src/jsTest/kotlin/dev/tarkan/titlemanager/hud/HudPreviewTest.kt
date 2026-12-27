package dev.tarkan.titlemanager.hud

import dev.tarkan.titlemanager.api.TitleManagerCoreApi
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class HudPreviewTest {
    @Test
    fun previewsUseTheClientForLayoutAndDisplayLimits() {
        val frame = HudPreview()
        frame.welcome("TM Example Server", "Welcome, Steve!")
        frame.actionbar("Explore")
        frame.sidebar("Score", Array(18) { "Row $it" })
        frame.bossBar("Hunt", 0.5, "pink", "segmented-10")
        frame.playerList("Online", "Join us", arrayOf("Steve", "Alex"), intArrayOf(52, 94))
        assertEquals("TM Example Server", frame.title)
        assertEquals("Welcome, Steve!", frame.subtitle)
        assertEquals("Explore", frame.action)
        assertContentEquals(Array(15) { "Row $it" }, frame.rows)
        assertEquals("Hunt", frame.barText)
        assertEquals("PINK", frame.barColor)
        assertEquals(10, frame.barSegments)
        assertEquals(0.5f, frame.progress)
        assertContentEquals(arrayOf("Alex", "Steve"), frame.players)
        assertContentEquals(intArrayOf(94, 52), frame.ping)
    }

    @Test
    fun sidebarUsesFixedValuesWithoutShowingVanillaScores() {
        val frame = HudPreview()
        frame.sidebar("Mining", arrayOf("Name", "Level"), arrayOf("Steve", "42"))
        assertContentEquals(arrayOf("Steve", "42"), frame.rowValues)
    }

    @Test
    fun previewFramesRoundTripThroughTheCore() {
        for (motion in listOf("Wave", "Pulse", "Type", "Still")) {
            val lines = previewAnimation("Sky 🪐", arrayOf("#1177ff", "#ff8844"), "OKLCH", motion, 4, "&l")
            val frames = TitleManagerCoreApi.createAnimationTimelineWithTimingScale(lines, 50).frames
            val last = frames.last()
            assertEquals(200.0, last.stayMilliseconds)
            assertEquals("Sky 🪐", TitleManagerCoreApi.renderLegacyText(last.text).joinToString("") { it.text })
        }
    }
}
