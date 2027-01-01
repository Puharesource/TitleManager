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

    @Test
    fun marqueeSeeksToAWrappedWindowWithoutSplittingStyledUnits() {
        val label = RichText("e", RichStyle().withBold(true), listOf(RichText("\u0301"), RichText(element = Key), RichText("!")))
        val scroll = marquee(label, stepMillis = 50, width = 4)
        val late = scroll.frameAt(1_000_049)
        assertEquals("!e\u0301[bronze key]!", late.content.plainText())
        assertEquals(1L, late.remainingMillis)
        assertEquals(true, late.content.runs().all { it.style.bold == true })
        assertEquals("[bronze key]!e\u0301[bronze key]", scroll.frameAt(50).content.plainText())
        assertEquals(null, marquee(RichText("!"), 50, 2).frameAt(0).remainingMillis)
        assertFailsWith<IllegalArgumentException> { marquee(label, 50, 0) }
    }

    @Test
    fun shineMovesThreeUnitsAcrossInheritedStylesAndFinishesAtTheBaseStyle() {
        val base = RichStyle().withColor("blue")
        val bright = RichStyle().withColor("gold")
        val label = RichText("AB", RichStyle().withBold(true), listOf(RichText(element = Key), RichText("D")))
        val light = shine(label, 10, base, bright)
        val middle = light.frameAt(47)
        assertEquals(3L, middle.remainingMillis)
        val runs = middle.content.runs()
        assertEquals(listOf("blue", "gold", "gold", "gold"), runs.map { it.style.color })
        assertEquals(RichText(style = bright.withBold(true), element = Key), runs[2])
        assertEquals(light.frameAt(0).content, light.frameAt(70).content)
        assertEquals(null, light.frameAt(70).remainingMillis)
        assertEquals(28L, shine(RichText("A"), 10, base, bright).frameAt(12).remainingMillis)
    }

    @Test
    fun gradientSnapshotsThePaletteAndRotatesOnlyUncolouredUnitsOnEachClock() {
        val label = RichText("AB", children = listOf(RichText("!", RichStyle().withColor("white"))))
        val colors = arrayOf("red", "green", "blue")
        val wave = gradient(label, 10, colors)
        colors[0] = "changed"
        val early = wave.startAt(100)
        val late = wave.startAt(110)
        val frame = early.frameAt(121)
        assertEquals(9L, frame.remainingMillis)
        assertEquals(listOf("blue", "red", "white"), frame.content.runs().map { it.style.color })
        early.close()
        assertEquals(listOf("green", "blue", "white"), late.frameAt(121).content.runs().map { it.style.color })
        assertEquals(listOf("red", "green", "white"), late.frameAt(140).content.runs().map { it.style.color })
        assertEquals(null, gradient(label, 10, arrayOf("red", "red")).frameAt(0).remainingMillis)
        assertFailsWith<IllegalArgumentException> { gradient(label, 10, emptyArray()) }
    }

    @Test
    fun staticWindowsStayIdleWhileMovingOnesResumeOnceOnTheOriginalTimeline() {
        val clock = ManualAnimationScheduler()
        val engine = AnimationEngine(clock)
        engine.owner().effect("game:ticker", AnimationEffect { content, step -> marquee(content, step, 2) })
        val rows = mutableListOf<String>()
        engine.play("game:ticker", RichText("...."), 50, 0) { rows.add(it.plainText()) }
        assertEquals(0, clock.pendingCount)
        engine.play("game:ticker", RichText("ABCDE"), 50, 0) { rows.add(it.plainText()) }
        clock.advanceTo(249)
        assertEquals(listOf("..", "AB", "EA"), rows)
        clock.advanceTo(250)
        assertEquals(listOf("..", "AB", "EA", "AB"), rows)
        engine.close()
        assertEquals(0, clock.pendingCount)
    }

    @Test
    fun identicalAdjacentFramesShareOneDeadlineEvenAcrossTheLoopBoundary() {
        val window = marquee(RichText("AAABA"), 10, 2)
        assertEquals(27L, window.frameAt(43).remainingMillis)
        val same = gradient(RichText("AB"), 10, arrayOf("red", "red", "red", "blue", "red"))
        assertEquals(27L, same.frameAt(43).remainingMillis)
        val blue = RichStyle().withColor("blue")
        val bright = RichStyle().withColor("gold")
        val locked = shine(RichText("Go", RichStyle().withColor("green")), 10, blue, bright)
        assertEquals(null, locked.frameAt(0).remainingMillis)
    }
}
