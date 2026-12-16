package dev.tarkan.titlemanager.bukkit.text

import dev.tarkan.titlemanager.text.RichText
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration

/** Preserve local overrides, including explicit false, until the selected adapter writes the Title. */
internal fun RichText.toComponent(formatting: HudFormatting): Component {
    val builder = Component.text().content(text)
    style.color?.let { builder.color(formatting.titleColor(it)) }
    style.font?.let { builder.font(Key.key(it)) }
    style.bold?.let { builder.decoration(TextDecoration.BOLD, it) }
    style.italic?.let { builder.decoration(TextDecoration.ITALIC, it) }
    style.underlined?.let { builder.decoration(TextDecoration.UNDERLINED, it) }
    style.strikethrough?.let { builder.decoration(TextDecoration.STRIKETHROUGH, it) }
    style.obfuscated?.let { builder.decoration(TextDecoration.OBFUSCATED, it) }
    for (child in children) builder.append(child.toComponent(formatting))
    return builder.build()
}
