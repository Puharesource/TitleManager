package dev.tarkan.titlemanager.animation

import dev.tarkan.titlemanager.api.NamedGradient
import dev.tarkan.titlemanager.api.TitleManagerCoreApi
import dev.tarkan.titlemanager.engine.animation.AnimationDefinition
import dev.tarkan.titlemanager.engine.animation.gradient
import dev.tarkan.titlemanager.engine.animation.marquee
import dev.tarkan.titlemanager.engine.animation.shine
import dev.tarkan.titlemanager.engine.animation.typewriter
import dev.tarkan.titlemanager.engine.text.RichStyle
import dev.tarkan.titlemanager.engine.text.RichText
import dev.tarkan.titlemanager.minecraft.formatting.MinecraftText
import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import kotlin.test.Test
import kotlin.test.assertEquals

class EffectReplayTest {
    private val label = "e\u0301👩🏽‍💻!"

    @Test
    fun clampedGradientAdvancesOncePerVisibleGraphemeAfterAStall() {
        val fade = NamedGradient(arrayOf("#000000", "#ffffff"), "OKLCH")
        val palette = fade.sampleColors(fade.clampedPrecision(label), true)
        val direct = gradient(RichText(label), 50, arrayOf("#000000", "#636363", "#ffffff", "#636363")).prepare()
        val files = MinecraftAnimations(TextMode.MIXED)
        files.gradient("fade", fade, 100)
        val minecraft = files.compile("\${cgradient:[0;50;0][fade]$label}", true).prepare()

        for (elapsed in listOf(0L, 573L, 600L, 50L)) {
            val expected = direct.frameAt(elapsed)
            val actual = minecraft.frameAt(elapsed)
            val browser = fade.renderFrame(label, "", palette, (elapsed / 50 % palette.size).toInt())
            val colors = expected.content.runs().map { it.text to it.style.color?.lowercase() }
            assertEquals(expected.remainingMillis, actual.remainingMillis)
            assertEquals(colors, actual.content.runs().map { it.text to it.style.color?.lowercase() })
            assertEquals(colors, TitleManagerCoreApi.renderLegacyText(browser).map { it.text to it.color?.lowercase() })
        }
    }

    @Test
    fun legacyFileMarkersAndRichEffectsKeepTheSameFrameBoundaries() {
        val text = RichText(label)
        val files = MinecraftAnimations(TextMode.LEGACY)
        fun replay(source: String, direct: AnimationDefinition, vararg samples: Long) {
            files.file("test", "[0;1;0]$source")
            val minecraft = files.compile("\${test}", false).prepare()
            val browser = TitleManagerCoreApi.createAnimationTimelineWithTimingScale("[0;1;0]$source", 50)
            for (elapsed in samples) {
                val expected = direct.frameAt(elapsed)
                val frame = minecraft.frameAt(elapsed)
                val preview = checkNotNull(browser.frameAt(elapsed.toDouble()))
                fun spans(value: RichText) = value.graphemes().map { it.plainText() to it.runs().single().style.color }
                assertEquals(spans(expected.content), spans(frame.content), source)
                assertEquals(spans(expected.content), spans(MinecraftText.parse(preview.text, TextMode.LEGACY)), source)
                assertEquals(expected.remainingMillis, frame.remainingMillis, source)
                assertEquals(expected.remainingMillis, preview.endMilliseconds!!.toLong() - elapsed, source)
            }
        }

        replay("\${text_write:$label}", typewriter(text, 1000), 0, 2050, 1000)
        replay("\${marquee:[0;2;0][4]$label}", marquee(text, 100, 4), 0, 199, 100)
        val sweep = shine(text, 50, RichStyle().withColor("dark_aqua"), RichStyle().withColor("aqua"))
        replay("\${shine:[0;1;0][&3;&b]$label}", sweep, 0, 273, 50)
    }
}
