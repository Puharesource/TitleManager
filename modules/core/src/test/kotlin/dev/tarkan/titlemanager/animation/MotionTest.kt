package dev.tarkan.titlemanager.animation

import dev.tarkan.titlemanager.api.TitleManagerCoreApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MotionTest {
    private fun timeline(effect: String) = TitleManagerCoreApi.createAnimationTimeline("\${$effect}")
    private fun plain(text: String) = TitleManagerCoreApi.renderLegacyText(text).joinToString("") { it.text }

    @Test
    fun everyExamplePlaysOnBothPlatforms() {
        for (motion in Motion.entries) {
            val result = timeline(motion.id + ":" + motion.example)
            assertTrue(result.isSuccess, motion.id + result.errors.joinToString { it.message })
            assertTrue(result.frames.map { it.text }.distinct().size > 1, motion.id)
            assertTrue(result.frames.all { it.stayMilliseconds > 0 && "Unknown-" !in it.text }, motion.id)
        }
    }

    @Test
    fun endpointsAndDirection() {
        for ((example, end) in mapOf(
            "counter:9;1" to "1",
            "odometer:999;1000" to "1000",
            "morph:Red;Blue" to "Blue",
            "scramble:👩‍🚀é" to "👩‍🚀é",
            "timer:5" to "0",
            "roulette:Red;Gold" to "» Gold «",
        )) {
            assertEquals(end, plain(timeline(example).frames.last().text))
        }
        val frames = timeline("transfer:[direction=reverse,width=4]<sprite:item/diamond>").frames
        assertTrue(plain(frames.first().text).endsWith("<sprite:item/diamond>"))
        assertTrue(plain(frames.last().text).startsWith("<sprite:item/diamond>"))
    }

    @Test
    fun longTickerShowsEveryMessage() {
        val messages = ('A'..'D').map { it.toString().repeat(38) }
        val frames = timeline("ticker:" + messages.joinToString(";")).frames.map { plain(it.text) }
        assertTrue(frames.containsAll(messages))
    }

    @Test
    fun compositionAndLimits() {
        val result = timeline("motion:[steps=split+sparkle~pulse,delay=3,repeat=2,ticks=1]Hi")
        assertEquals(74, result.frames.size)
        assertEquals(200.0, result.frames.first().stayMilliseconds)
        assertEquals("Hi", plain(result.frames.last().text))
        for (invalid in listOf(
            "counter:[ticks=0]5",
            "motion:[steps=split+words]Hi",
            "bounce:[width=9999999]Hello",
            "scramble:" + "x".repeat(300),
        )) {
            assertFalse(timeline(invalid).isSuccess, invalid)
        }
    }
}
