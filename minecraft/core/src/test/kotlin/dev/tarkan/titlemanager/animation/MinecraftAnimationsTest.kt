package dev.tarkan.titlemanager.animation

import dev.tarkan.titlemanager.api.NamedGradient
import dev.tarkan.titlemanager.engine.animation.AnimationDefinition
import dev.tarkan.titlemanager.engine.animation.AnimationEffect
import dev.tarkan.titlemanager.engine.animation.AnimationEngine
import dev.tarkan.titlemanager.engine.animation.AnimationFrame
import dev.tarkan.titlemanager.engine.animation.PreparedAnimation
import dev.tarkan.titlemanager.engine.animation.typewriter
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.engine.text.RichText
import dev.tarkan.titlemanager.minecraft.expressions.MinecraftGrammar
import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import dev.tarkan.titlemanager.text.InlineObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class MinecraftAnimationsTest {
    @Test
    fun anExplicitLimitIncludesTheFinalHoldOfALongEffect() {
        val engine = AnimationEngine()
        engine.owner().effect(
            "demo:clock",
            AnimationEffect { content, _ ->
                AnimationDefinition {
                    PreparedAnimation { time ->
                        if (time < 2000) AnimationFrame(RichText("Wait"), 1) else AnimationFrame(content, null)
                    }
                }
            },
            "clock",
        )
        val source = "\${clock:Ready}"
        val defaults = MinecraftAnimations(TextMode.LEGACY, engine)
        assertFailsWith<IllegalArgumentException> { defaults.compile(source, false) }
        val extended = MinecraftAnimations(TextMode.LEGACY, engine, maxEffectFrames = 2001)
        val animation = extended.compile(source, false)
        assertEquals("Wait", animation.frameAt(1999).content.plainText())
        assertEquals("Ready", animation.frameAt(2000).content.plainText())
        assertNull(animation.frameAt(2000).remainingMillis)
        engine.close()
    }

    @Test
    fun namedFileUsesElapsedTimeAndInheritsPhasesAcrossALoop() {
        val files = MinecraftAnimations(TextMode.MIXED)
        files.file("pulse", "[1;2;1]Blue\nGold\n[2]Pink\n")
        val loop = files.compile("\${pulse}", true)
        val alice = loop.startAt(100)
        val bob = loop.startAt(300)
        assertEquals("Pink", alice.frameAt(550).content.plainText())
        assertEquals(50L, alice.frameAt(550).remainingMillis)
        assertEquals("Blue", alice.frameAt(600).content.plainText())
        assertEquals("Gold", bob.frameAt(550).content.plainText())
        assertEquals("Blue", alice.frameAt(100).content.plainText())
        val once = files.compile("\${pulse}", false).frameAt(60_000)
        assertEquals("Pink", once.content.plainText())
        assertNull(once.remainingMillis)
    }

    @Test
    fun revealKeepsTheSpriteAndPlaceholderInsideTheOuterStyle() {
        val files = MinecraftAnimations(TextMode.MINIMESSAGE)
        val inputs = Placeholders<Unit>().evaluate(Unit, mapOf("name" to "é!"))
        files.file("hello", "[2]<gold>\${text_write:<sprite:item/diamond>%{name}}</gold>")
        val reveal = files.compile("\${hello}", true, inputs)
        val frame = reveal.frameAt(2_050)
        val runs = frame.content.runs()
        assertEquals(2, runs.size)
        assertEquals("gold", runs.first().style.color)
        assertEquals("gold", runs.last().style.color)
        assertEquals("é", runs.last().text)
        assertEquals(950L, frame.remainingMillis)
        assertEquals("", reveal.frameAt(4_000).content.plainText())
    }

    @Test
    fun aPlayerHeadUsesOneStepAndInheritsTheOuterColor() {
        val files = MinecraftAnimations(TextMode.MINIMESSAGE)
        val inputs = Placeholders<Unit>().evaluate(Unit, mapOf("name" to "Alice"))
        val animation = files.compile("<gold>\${text_write:<head:%{name}:false>!}</gold>", true, inputs)
        val head = animation.frameAt(1000).content.runs().single()
        assertEquals(InlineObject.PlayerHead("Alice", false), head.element)
        assertEquals("gold", head.style.color)
        assertEquals("!", animation.frameAt(2000).content.runs().last().text)
    }

    @Test
    fun qualifiedRevealKeepsLegacyArgumentsAndInputsLiteral() {
        val engine = AnimationEngine()
        val files = MinecraftAnimations(TextMode.LEGACY, engine)
        val owner = engine.owner()
        owner.effect("demo:write", AnimationEffect(::typewriter), "demo")
        val inputs = Placeholders<Unit>().evaluate(Unit, mapOf("name" to "&a"))
        val source = "\${demo::write:%{name}}"
        val qualified = files.compile(source, false, inputs, MinecraftGrammar.QUALIFIED)
        assertEquals(":write:&a", files.compile(source, false, inputs).frameAt(30_000).content.plainText())
        owner.close()
        assertEquals("&", qualified.frameAt(1_000).content.plainText())
        assertEquals("&a", qualified.frameAt(2_000).content.plainText())
        assertNull(qualified.frameAt(2_000).remainingMillis)
    }

    @Test
    fun establishedMotionAndHoldUseRichGlyphs() {
        val files = MinecraftAnimations(TextMode.MIXED)
        val wave = files.compile("\${motion:[steps=split+sparkle,ticks=2,hold=20]A<sprite:item/diamond>}", true)
        val frame = wave.frameAt(750)
        assertEquals(750L, frame.remainingMillis)
        assertEquals(InlineObject.Sprite("item/diamond"), frame.content.runs().last().element)
    }

    @Test
    fun establishedFileContinuesAfterTheHighlightAndScroll() {
        val files = MinecraftAnimations(TextMode.MIXED)
        files.file("sequence", "\${shine:[0;1;0][0;3;0][0;4;0][&3;&b]A}\n\${marquee:[0;2;0][1]AB}\n\${countdown:2}")
        val playback = files.compile("\${sequence}", true)
        assertEquals("dark_aqua", playback.frameAt(149).content.runs().single().style.color)
        assertEquals("aqua", playback.frameAt(150).content.runs().single().style.color)
        assertEquals("B", playback.frameAt(600).content.plainText())
        assertEquals("2", playback.frameAt(700).content.plainText())
        assertEquals("1", playback.frameAt(1700).content.plainText())
        assertEquals("A", playback.frameAt(2700).content.plainText())
    }

    @Test
    fun gradientsKeepMillisecondStepsAndTheLegacyCyclePrefix() {
        val files = MinecraftAnimations(TextMode.MIXED)
        files.gradient("sun", NamedGradient(arrayOf("#ff0000", "#00ff00"), "HSL"), 2)
        val gradient = files.compile("\${gradient:[0;200;0][sun]AB}", false)
        val cycle = files.compile("\${cycle:[0;200;0]sun}B", false)
        assertEquals(1L, gradient.frameAt(199).remainingMillis)
        assertEquals("#FFFF00", gradient.frameAt(200).content.runs().first().style.color?.uppercase())
        assertEquals("#FFFF00", cycle.frameAt(200).content.runs().single().style.color?.uppercase())
    }
}
