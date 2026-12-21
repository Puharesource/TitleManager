package dev.tarkan.titlemanager.text

import dev.tarkan.titlemanager.engine.text.RichStyle as PortableStyle
import dev.tarkan.titlemanager.engine.text.RichText as PortableText

/** Preserve the original hierarchy, assets and unresolved inheritance for portable transformations. */
fun RichText.toPortable(): PortableText = PortableText(
    text,
    PortableStyle()
        .withColor(style.color)
        .withFont(style.font)
        .withBold(style.bold)
        .withItalic(style.italic)
        .withUnderlined(style.underlined)
        .withStrikethrough(style.strikethrough)
        .withObfuscated(style.obfuscated)
        .withShadow(style.shadow?.argb),
    children.map { it.toPortable() },
    inlineObject,
)

/**
 * Validate Minecraft fonts and restore Player heads, Sprites and named icons.
 * Other elements must provide literal fallback text, which may be empty.
 */
fun PortableText.toMinecraft(): RichText = RichText(
    when (val item = element) {
        null, is InlineObject -> text
        else -> requireNotNull(item.fallback) { "A custom inline element needs fallback text for Minecraft." }
    },
    RichStyle(
        style.color,
        style.font,
        style.bold,
        style.italic,
        style.underlined,
        style.strikethrough,
        style.obfuscated,
        style.shadow?.let(::TextShadow),
    ),
    children.map { it.toMinecraft() },
    element as? InlineObject,
)
