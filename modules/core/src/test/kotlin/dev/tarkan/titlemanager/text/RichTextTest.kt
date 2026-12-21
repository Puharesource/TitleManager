package dev.tarkan.titlemanager.text

import dev.tarkan.titlemanager.engine.text.InlineElement
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import dev.tarkan.titlemanager.engine.text.RichStyle as PortableStyle
import dev.tarkan.titlemanager.engine.text.RichText as PortableText

class RichTextTest {
    @Test
    fun fontKeysCanUsePackPathsButMustIdentifyANamespaceAndPath() {
        val key = "my-server.ui:headings/welcome_1"
        assertEquals(key, RichStyle(font = key).font)
        for (invalid in listOf("heading", ":heading", "hud:", "HUD:heading", "hud:bad key", "hud:x:y")) {
            val failure = assertFailsWith<IllegalArgumentException> { RichStyle(font = invalid) }
            assertContains(failure.message.orEmpty(), invalid)
            assertContains(failure.message.orEmpty(), "namespace:path")
        }
    }

    @Test
    fun portableTransformsRetainMinecraftAssetsStylesAndFallbacks() {
        val style = RichStyle(font = "ui:badges", shadow = TextShadow.disabled())
        val icons = listOf(
            InlineObject.PlayerHead("Alex", hat = false, fallback = "Alex"),
            InlineObject.Sprite("ui:fish", "ui:items", fallback = "Fish"),
            InlineObject.NamedIcon("star"),
        )
        val original = RichText("Hi", style, icons.map { RichText("", inlineObject = it) })
        val portable = original.toPortable()
        assertEquals(original, portable.toMinecraft())
        val transformed = portable.truncate(4).toMinecraft().runs()
        assertEquals(icons.take(2), transformed.mapNotNull { it.inlineObject })
        assertEquals(style, transformed.last().style)
        assertEquals("HiAlexFish", portable.plainText())
    }

    @Test
    fun minecraftUsesExplicitIconFallbacksAndRejectsUnsupportedAssets() {
        class Badge(override val fallback: String?) : InlineElement
        val badge = PortableText(element = Badge("<gold>"), style = PortableStyle().withItalic(true))
        assertEquals(richText("<gold>", italic = true), badge.toMinecraft())
        assertFailsWith<IllegalArgumentException> { PortableText(element = Badge(null)).toMinecraft() }
        val foreign = PortableText("A", PortableStyle().withFont("Guild Hall 12pt"))
        assertFailsWith<IllegalArgumentException> { foreign.toMinecraft() }
    }
}
