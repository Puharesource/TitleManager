package dev.tarkan.titlemanager.bukkit.text

import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.text.RichStyle
import dev.tarkan.titlemanager.text.RichText
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags

// HUD text never grants access to chat actions, data lookups or interactive events.
private val visualTags = TagResolver.resolver(
    StandardTags.color(), StandardTags.decorations(), StandardTags.font(),
    StandardTags.gradient(), StandardTags.rainbow(), StandardTags.reset()
)
private val miniMessage = MiniMessage.builder().tags(visualTags).build()

internal fun TextFormat.parse(source: String): RichText = when (this) {
    TextFormat.LEGACY -> ComponentSerializer.deserialize(source)
    else -> miniMessage.deserialize(source)
}.toRichText()

private fun Component.toRichText(): RichText {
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
        obfuscated = state(TextDecoration.OBFUSCATED)
    )
    return RichText((this as TextComponent).content(), style, children().map { it.toRichText() })
}
