package dev.tarkan.titlemanager.engine.animation

import dev.tarkan.titlemanager.engine.text.InlineElement
import dev.tarkan.titlemanager.engine.text.RichStyle
import dev.tarkan.titlemanager.engine.text.RichText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AnimationTest {
    private object Key : InlineElement {
        override val fallback = "[bronze key]"
    }

    @Test
    fun eachStepRevealsOneStyledGraphemeOrIcon() {
        val style = RichStyle().withBold(true)
        val quest = RichText("e", style, listOf(RichText("\u0301"), RichText(element = Key), RichText("!")))
        val reveal = typewriter(quest, stepMillis = 50)
        assertEquals("", reveal.frameAt(49).content.plainText())
        assertEquals("e\u0301", reveal.frameAt(50).content.plainText())
        val visible = reveal.frameAt(100).content
        assertEquals("e\u0301[bronze key]", visible.plainText())
        assertEquals(RichText(style = style, element = Key), visible.runs().last())
        assertEquals(quest, reveal.frameAt(150).content)
    }

    @Test
    fun twoRunsCanSeekAndCloseIndependently() {
        val quest = typewriter("<key>", 10)
        val prepared = quest.prepare()
        val early = prepared.startAt(100)
        val late = quest.startAt(120)
        assertEquals("<key>", early.frameAt(150).content.plainText())
        assertEquals("<ke", late.frameAt(150).content.plainText())
        assertEquals("<", early.frameAt(110).content.plainText())
        assertEquals(late.frameAt(150).content, early.frameAt(130).content)
        early.close()
        early.close()
        assertFailsWith<IllegalStateException> { early.frameAt(140) }
        assertEquals("<key>", late.frameAt(180).content.plainText())
        assertEquals("<k", prepared.frameAt(20).content.plainText())
    }

    @Test
    fun aStallSkipsToTheCurrentFrameWithoutMovingTheNextChange() {
        val playback = typewriter("Castle", 50).startAt(1000)
        assertEquals("C", playback.frameAt(1050).content.plainText())
        val afterStall = playback.frameAt(1247)
        assertEquals("Cast", afterStall.content.plainText())
        assertEquals(3L, afterStall.remainingMillis)
        assertEquals("Castl", playback.frameAt(1250).content.plainText())
        assertEquals(null, playback.frameAt(Long.MAX_VALUE).remainingMillis)
        assertEquals(null, typewriter("", 50).frameAt(0).remainingMillis)
    }

    @Test
    fun onlyRequestedTimesReachAnExternalEffectAcrossSharedRuns() {
        var preparations = 0
        val samples = mutableListOf<Long>()
        val effect = AnimationDefinition {
            preparations++
            PreparedAnimation { time ->
                samples.add(time)
                AnimationFrame(RichText("$time"), 1)
            }
        }
        val first = effect.startAt(100)
        val second = effect.prepare().startAt(300)
        first.frameAt(100)
        first.frameAt(500)
        second.frameAt(500)
        assertEquals(listOf(0L, 400L, 200L), samples)
        assertEquals(1, preparations)
    }

    @Test
    fun invalidTimingsCannotProduceOverdueFramesOrWrapAround() {
        assertFailsWith<IllegalArgumentException> { typewriter("Now", 0) }
        assertFailsWith<IllegalArgumentException> { typewriter("Now", -1) }
        assertFailsWith<IllegalArgumentException> { AnimationFrame(RichText(), 0) }
        val animation = typewriter("Now", 1)
        assertFailsWith<IllegalArgumentException> { animation.frameAt(-1) }
        assertFailsWith<IllegalArgumentException> { animation.startAt(-1) }
        assertFailsWith<IllegalArgumentException> { animation.startAt(Long.MAX_VALUE).frameAt(Long.MIN_VALUE) }
    }
}
