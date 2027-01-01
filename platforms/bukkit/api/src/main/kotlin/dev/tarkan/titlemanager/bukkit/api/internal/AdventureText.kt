package dev.tarkan.titlemanager.bukkit.api.internal

import dev.tarkan.titlemanager.bukkit.api.HudText
import dev.tarkan.titlemanager.text.InlineObject
import dev.tarkan.titlemanager.text.RichStyle
import dev.tarkan.titlemanager.text.RichText
import dev.tarkan.titlemanager.text.TextShadow
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.TranslatableComponent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.ShadowColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.Tag
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags

// Adventure truncates out-of-range alpha instead of rejecting it. Use the same
// colour and opacity checks for authoring, API construction and styles.yml.
private val shadowTags = TagResolver.builder()
    .tag("shadow") { args, context ->
        val color = args.popOr("Missing shadow color").value()
        val opacity = if (args.hasNext()) {
            args.pop().value().toDoubleOrNull()
                ?: throw context.newException("Use a decimal shadow opacity from 0 to 1.")
        } else {
            null
        }
        if (args.hasNext()) throw context.newException("Use <shadow:color> or <shadow:color:opacity>.")
        val shadow = try {
            if (opacity == null) HudText.shadow(color) else HudText.shadow(color, opacity)
        } catch (error: IllegalArgumentException) {
            throw context.newException(error.message.orEmpty())
        }
        Tag.styling(ShadowColor.shadowColor(shadow.argb))
    }
    .tag("!shadow") { args, context ->
        if (args.hasNext()) throw context.newException("Use <!shadow> without arguments.")
        Tag.styling(ShadowColor.none())
    }
    .build()

// Shared by the parser and the plugin's lint and delivery paths. Keep shaded Adventure
// signatures out of the public documentation and Java completion suggestions.

/** @suppress */
@get:JvmSynthetic
val visualTags = TagResolver.resolver(
    StandardTags.color(),
    StandardTags.decorations(),
    StandardTags.font(),
    shadowTags,
    StandardTags.gradient(),
    StandardTags.rainbow(),
    StandardTags.reset(),
    inlineTags,
)

/** @suppress */
@get:JvmSynthetic
val miniMessage = MiniMessage.builder().tags(visualTags).build()

/** @suppress */
@JvmSynthetic
fun Component.toRichText(authored: Boolean = true): RichText {
    require(this is TextComponent || (authored && this is TranslatableComponent)) { "Resolve non-text Adventure components to literal text before importing them." }
    fun state(key: TextDecoration) = when (decoration(key)) {
        TextDecoration.State.NOT_SET -> null
        TextDecoration.State.TRUE -> true
        TextDecoration.State.FALSE -> false
    }
    val style = RichStyle(
        color = color()?.let { if (it is NamedTextColor) it.toString() else it.asHexString() },
        font = font()?.asString(),
        bold = state(TextDecoration.BOLD),
        italic = state(TextDecoration.ITALIC),
        underlined = state(TextDecoration.UNDERLINED),
        strikethrough = state(TextDecoration.STRIKETHROUGH),
        obfuscated = state(TextDecoration.OBFUSCATED),
        shadow = shadowColor()?.let { TextShadow(it.value()) },
    )
    return RichText(
        (this as? TextComponent)?.content().orEmpty(),
        style,
        children().map { it.toRichText(authored) },
        (this as? TranslatableComponent)?.inlineObject(),
    )
}

/** @suppress */
@JvmSynthetic
fun RichText.toComponent(color: (String) -> TextColor): Component = toComponent(color, { _, atlas -> atlas })

/** @suppress */
@JvmSynthetic
fun RichText.toComponent(
    color: (String) -> TextColor,
    spriteAtlas: (Key, Key?) -> Key?,
    keepFallback: Boolean = false,
    resolve: ((InlineObject) -> RichText?)? = null,
): Component {
    val content = inlineObject?.let { resolve?.invoke(it) } ?: this
    val image = content.inlineObject?.contents(spriteAtlas)
    val fallback = content.inlineObject?.fallback
    val builder = when {
        image == null -> Component.text().content(content.text)

        // ObjectComponent has no alternative. Carry both values until HudFormatting
        // selects one for the surface. The server-independent JSON export skips this wrapper.
        keepFallback && fallback != null -> Component.translatable().key("titlemanager.icon")
            .fallback(fallback).arguments(Component.`object`(image))

        else -> Component.`object`().contents(image)
    }
    style.color?.let { builder.color(color(it)) }
    style.font?.let { builder.font(Key.key(it)) }
    style.bold?.let { builder.decoration(TextDecoration.BOLD, it) }
    style.italic?.let { builder.decoration(TextDecoration.ITALIC, it) }
    style.underlined?.let { builder.decoration(TextDecoration.UNDERLINED, it) }
    style.strikethrough?.let { builder.decoration(TextDecoration.STRIKETHROUGH, it) }
    style.obfuscated?.let { builder.decoration(TextDecoration.OBFUSCATED, it) }
    style.shadow?.let { builder.shadowColor(ShadowColor.shadowColor(it.argb)) }
    for (child in children) builder.append(child.toComponent(color, spriteAtlas, keepFallback, resolve))
    return builder.asComponent()
}
