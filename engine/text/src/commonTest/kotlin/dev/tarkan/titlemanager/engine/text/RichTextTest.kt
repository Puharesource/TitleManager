package dev.tarkan.titlemanager.engine.text

import kotlin.test.Test
import kotlin.test.assertEquals

class RichTextTest {
    @Test
    fun literalAndNestedContentRenderTheSameWithoutParsingMarkup() {
        val literal = RichText("<quest>&1")
        val nested = RichText(children = listOf(literal))
        assertEquals(listOf(literal), nested.runs())
    }

    private data class Crest(val guild: Int, override val fallback: String) : InlineElement

    @Test
    fun customIconsInheritNestedStylesWithoutAffectingSiblings() {
        val style = RichStyle().withFont("Guild Hall 12pt").withBold(true).withShadow(0x40102030)
        val crest = Crest(27, "[Sun]")
        val badge = RichText(
            "A",
            RichStyle().withBold(false).withShadow(0),
            children = listOf(RichText(element = crest)),
        )
        val spans = mutableListOf(badge, RichText("B"))
        val text = RichText(style = style, children = spans)
        spans.clear()
        val resolved = style.withBold(false).withShadow(0)
        assertEquals(
            listOf(RichText("A", resolved), RichText(style = resolved, element = crest), RichText("B", style)),
            text.runs(),
        )
        assertEquals("A[Sun]B", text.plainText())
    }

    @Test
    fun truncationKeepsCrossStyleGraphemesFlagsJoinedEmojiAndInlineElementsWhole() {
        val accent = RichStyle().withItalic(true)
        val crest = Crest(27, "[Sun]")
        val text = RichText(
            "e",
            children = listOf(
                RichText("\u0301🇩", accent),
                RichText("🇰👩🏽‍"),
                RichText("💻", accent),
                RichText(element = crest),
                RichText("!", accent),
            ),
        )
        assertEquals(listOf("e\u0301", "🇩🇰", "👩🏽‍💻", "[Sun]", "!"), text.graphemes().map { it.plainText() })
        assertEquals(listOf(RichText("e"), RichText("\u0301", accent)), text.truncate(1).runs())
        assertEquals("e\u0301🇩🇰👩🏽‍💻", text.truncate(3).plainText())
        assertEquals(crest, text.truncate(4).runs().last().element)
        assertEquals("", text.truncate(0).plainText())
        assertEquals(text, text.truncate(99))
    }

    @Test
    fun aGradientCanRecolorEachGraphemeWithoutRewritingItsPartsOrTheIcon() {
        val crest = Crest(27, "[Sun]")
        val text = RichText(
            "e",
            RichStyle().withBold(true),
            listOf(RichText("\u0301", RichStyle().withBold(false)), RichText(element = crest), RichText("!")),
        )
        val colors = listOf("sky", "ocean", "ink")
        val shaded = text.styleGraphemes { index, style -> style.withColor(colors[index]) }
        assertEquals(listOf("sky", "sky", "ocean", "ink"), shaded.runs().map { it.style.color })
        assertEquals(listOf(true, false, true, true), shaded.runs().map { it.style.bold })
        assertEquals(crest, shaded.runs()[2].element)
        assertEquals("e\u0301[Sun]!", shaded.plainText())
    }
}
