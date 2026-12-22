package dev.tarkan.titlemanager.minecraft.platform

import dev.tarkan.titlemanager.minecraft.hud.actionbar.ActionbarTimeline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ActionbarTimelineTest {
    @Test
    fun resumingTheLastFrameChangesClientVisibilityOnly() {
        val timeline = ActionbarTimeline()
        timeline.nativeFrame(200)
        assertFalse(timeline.visible(200))
        timeline.delivered(1700)
        assertEquals(1500L, timeline.nativeRemaining(1700))
        assertFalse(timeline.refreshDue(2699))
        assertTrue(timeline.refreshDue(2700))
        assertEquals(0L, timeline.nativeRemaining(3200))
        assertTrue(timeline.visible(4699))
        assertFalse(timeline.visible(4700))
    }

    @Test
    fun evenTheLatestRepresentableFrameGetsItsFullLifetime() {
        val timeline = ActionbarTimeline()
        timeline.nativeFrame(Long.MAX_VALUE)
        assertEquals(Long.MAX_VALUE, timeline.nativeRemaining(0))
        assertEquals(3000L, timeline.nativeRemaining(Long.MAX_VALUE))
    }
}
