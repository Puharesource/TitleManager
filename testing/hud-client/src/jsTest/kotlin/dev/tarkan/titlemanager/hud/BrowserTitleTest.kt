package dev.tarkan.titlemanager.hud

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BrowserTitleTest {
    @Test
    fun viewerReceivesTitleRunsWithInheritedFontsAndExplicitDecorationChanges() {
        val viewer = BrowserClient("1.20.2", BrowserClock("{}"), "Alex", 0)
        val json = """{"text":"Hi ","font":"hud:heading","italic":true,"extra":[{"text":"Alex","italic":false,"color":"green"},"!"]}"""
        viewer.receive(0, 0.0, "Alex", 0x61, (byteArrayOf(json.length.toByte()) + json.encodeToByteArray()).toHexString())
        val runs = viewer.titleRuns
        assertEquals(3, runs.length)
        assertEquals("Alex", runs[1].text)
        assertEquals("green", runs[1].color)
        assertEquals("hud:heading", runs[1].font)
        assertEquals(false, runs[1].italic)
        assertEquals("!", runs[2].text)
        assertEquals(true, runs[2].italic)
        viewer.advanceToMillis(5000.0)
        assertNull(viewer.titleRuns)
    }
}
