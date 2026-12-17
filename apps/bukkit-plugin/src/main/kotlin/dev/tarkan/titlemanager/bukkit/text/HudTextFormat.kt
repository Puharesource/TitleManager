package dev.tarkan.titlemanager.bukkit.text

import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.extensions.color
import dev.tarkan.titlemanager.text.RichStyle
import dev.tarkan.titlemanager.text.RichText
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.minimessage.Context
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.ParsingException
import net.kyori.adventure.text.minimessage.tag.Tag
import net.kyori.adventure.text.minimessage.tag.resolver.ArgumentQueue
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags

// HUD text never grants access to chat actions, data lookups or interactive events.
private val visualTags = TagResolver.resolver(
    StandardTags.color(), StandardTags.decorations(), StandardTags.font(),
    StandardTags.gradient(), StandardTags.rainbow(), StandardTags.reset()
)
private val miniMessage = MiniMessage.builder().tags(visualTags).build()

internal fun TextFormat.parse(source: String): RichText = parseComponent(source).toRichText()

internal fun TextFormat.parseComponent(source: String): Component = when (this) {
    TextFormat.LEGACY -> ComponentSerializer.deserialize(source.color())
    TextFormat.MINIMESSAGE -> parseVisual(source)
    TextFormat.MIXED -> parseVisual(source.color())
}

private val codes = Regex("§x(?:§[0-9a-f]){6}|§[0-9a-fklmnor]", RegexOption.IGNORE_CASE)
private val tags = listOf("black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple",
    "gold", "gray", "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white",
    "obfuscated", "bold", "strikethrough", "underlined", "italic", "reset")

// A legacy colour clears decoration state. A MiniMessage reset would also
// discard any open spans, leaving their closing tags visible on screen.
private val legacyColor = TagResolver.resolver("tm_color") { args, context ->
    val value = args.popOr("Missing legacy colour").value()
    val color = NamedTextColor.NAMES.value(value) ?: TextColor.fromHexString(value)
        ?: throw context.newException("Invalid legacy colour")
    Tag.styling { style ->
        style.color(color)
        TextDecoration.values().forEach { style.decoration(it, false) }
    }
}

private fun parseVisual(source: String): Component {
    if ('§' !in source) return miniMessage.deserialize(source)
    if ('<' !in source) return ComponentSerializer.deserialize(source)
    return miniMessage.deserialize(legacyTags(source), legacyColor)
}

private fun legacyTags(input: String) = codes.replace(input) {
    val code = it.value[1].lowercaseChar()
    if (code == 'x') "<tm_color:#" + it.value.drop(2).replace("§", "") + ">"
    else {
        val index = "0123456789abcdefklmnor".indexOf(code)
        if (index < 16) "<tm_color:${tags[index]}>" else "<${tags[index]}>"
    }
}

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

// Strict parsing is only a lint pass. The renderer accepts resets and shorthand.
// MiniMessage normally renders malformed tag arguments literally. Distinguish
// those failures from lenient closing tags while the source location is known.
private val validatedTags = object : TagResolver by visualTags {
    override fun resolve(name: String, arguments: ArgumentQueue, context: Context): Tag? {
        // MiniMessage also probes the resolver for closing tags such as </font>.
        if (!arguments.hasNext()) return visualTags.resolve(name, arguments, context)
        return try {
            visualTags.resolve(name, arguments, context)
        } catch (error: ParsingException) {
            throw IllegalArgumentException(error.message, error)
        }
    }
}
private val lint = MiniMessage.builder().tags(validatedTags).strict(true).build()
private val reset = Regex("""(?<!\\)<reset>""", RegexOption.IGNORE_CASE)

internal fun checkSpans(source: String, location: String, warn: (String) -> Unit) {
    if ('<' !in source) return
    var line = 1
    for (part in reset.split(source)) {
        try {
            lint.deserializeToTree(part)
        } catch (error: IllegalArgumentException) {
            throw ConfigurationException("$location: Invalid MiniMessage. ${error.message}", error)
        } catch (error: ParsingException) {
            // A colour or decoration intentionally used until the end of the string is common.
            if ("</" in part || '\n' in part.trimEnd()) {
                val at = line + part.take(error.startIndex().coerceAtLeast(0)).count { it == '\n' }
                warn("$location, line $at: Check for an unclosed MiniMessage span. ${error.detailMessage()}")
            }
        }
        line += part.count { it == '\n' }
    }
}
