package dev.tarkan.titlemanager.bukkit.text

import dev.tarkan.titlemanager.bukkit.api.internal.inlineTags
import dev.tarkan.titlemanager.bukkit.api.internal.toRichText
import dev.tarkan.titlemanager.bukkit.api.internal.visualTags
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.bukkit.configuration.NamedStyles
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.extensions.color
import dev.tarkan.titlemanager.text.RichText
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.minimessage.Context
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.ParsingException
import net.kyori.adventure.text.minimessage.tag.Inserting
import net.kyori.adventure.text.minimessage.tag.Tag
import net.kyori.adventure.text.minimessage.tag.resolver.ArgumentQueue
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver

internal fun TextFormat.parseComponent(source: String, styles: NamedStyles): Component = when (this) {
    TextFormat.LEGACY -> ComponentSerializer.deserialize(source.color())
    TextFormat.MINIMESSAGE -> parseVisual(source, styles)
    TextFormat.MIXED -> parseVisual(source.color(), styles)
}

private val codes = Regex("§x(?:§[0-9a-f]){6}|§[0-9a-fklmnor]", RegexOption.IGNORE_CASE)
private val tags = listOf(
    "black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple",
    "gold", "gray", "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white",
    "obfuscated", "bold", "strikethrough", "underlined", "italic", "reset",
)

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

private val inlineTag = Regex("""(?<!\\)<(?:head|sprite):(?:[^<>]++|<tm_\d+>)*>""", RegexOption.IGNORE_CASE)
private val slot = Regex("""<(tm_\d+)>""")

internal fun TextFormat.compose(
    source: String,
    values: List<Component>,
    styles: NamedStyles,
    unavailable: Set<Int> = emptySet(),
    formatting: HudFormatting? = null,
    icons: TagResolver? = null,
): Component {
    if (values.isEmpty() && icons == null) return parseComponent(source, styles)
    val markup = if (this == TextFormat.MIXED) source.color() else source
    val slots = TagResolver.builder()
    if (icons != null) slots.resolver(icons)
    values.forEachIndexed { index, component ->
        slots.tag("tm_$index", Tag.selfClosingInserting(component))
    }
    // A nested MiniMessage tag would end an unquoted argument. Keep only a slot
    // reference inside each identifier and leave normal component insertions alone.
    val protected = inlineTag.replace(markup) { tag ->
        slot.replace(tag.value) { "%{" + it.groupValues[1] + "}" }
    }
    if (protected != markup) slots.resolver(inlineTags(values, unavailable) { formatting?.inlineIssue(it) })
    return styles.parser.deserialize(legacyTags(protected), legacyColor, slots.build())
}

private fun parseVisual(source: String, styles: NamedStyles): Component {
    if ('§' !in source) return styles.parser.deserialize(source)
    if ('<' !in source) return ComponentSerializer.deserialize(source)
    return styles.parser.deserialize(legacyTags(source), legacyColor)
}

private fun legacyTags(input: String) = codes.replace(input) {
    val code = it.value[1].lowercaseChar()
    if (code == 'x') {
        "<tm_color:#" + it.value.drop(2).replace("§", "") + ">"
    } else {
        val index = "0123456789abcdefklmnor".indexOf(code)
        if (index < 16) "<tm_color:${tags[index]}>" else "<${tags[index]}>"
    }
}

// Strict parsing is only a lint pass. The renderer accepts resets and shorthand.
// MiniMessage normally renders malformed tag arguments literally. Distinguish
// those failures from lenient closing tags while the source location is known.
private class ValidatedTags(
    private val tags: TagResolver,
    private val onSpan: ((RichText) -> Unit)?,
) : TagResolver by tags {
    override fun resolve(name: String, arguments: ArgumentQueue, context: Context): Tag? {
        // MiniMessage also probes the resolver for closing tags such as </font>.
        if (!arguments.hasNext() && name != "head" && name != "sprite" && name != "icon" && name != "!shadow") {
            return tags.resolve(name, arguments, context)
        }
        return try {
            // Adventure accepts empty parts and silently discards a third argument.
            if (name == "font") {
                val first = arguments.pop().value()
                val path = if (arguments.hasNext()) arguments.pop().value() else first
                if (first.isEmpty() || first.startsWith(':') || path.isEmpty() || path.endsWith(':') || arguments.hasNext()) {
                    throw IllegalArgumentException("Invalid font. Expected namespace:path such as minecraft:uniform.")
                }
                arguments.reset()
            }
            val tag = tags.resolve(name, arguments, context)
            if (tag is Inserting) onSpan?.invoke(tag.value().toRichText())
            tag
        } catch (error: ParsingException) {
            throw IllegalArgumentException(error.detailMessage(), error)
        }
    }
}

internal fun createLint(styles: TagResolver, onSpan: ((RichText) -> Unit)? = null) = MiniMessage.builder().tags(ValidatedTags(TagResolver.resolver(visualTags, styles), onSpan)).strict(true).build()

private val unfinishedObject = Regex(
    """(?<!\\)<(?:sprite|head|icon):(?!(?:[^<>'"]++|'[^']*'|"[^"]*")*>)""",
    RegexOption.IGNORE_CASE,
)
private val emptyShadow = Regex("""(?<!\\)<shadow:?>""", RegexOption.IGNORE_CASE)
private val emptyStyle = Regex("""(?<!\\)<style:?>""", RegexOption.IGNORE_CASE)
private val reset = Regex("""(?<!\\)<reset>""", RegexOption.IGNORE_CASE)

internal fun checkSpans(source: String, location: String, warn: (String) -> Unit, lint: MiniMessage) {
    if ('<' !in source) return
    if (unfinishedObject.containsMatchIn(source)) {
        throw ConfigurationException("$location: Unclosed sprite, head or icon tag in $source. Check quotes and the closing >.")
    }
    if (emptyShadow.containsMatchIn(source)) {
        throw ConfigurationException("$location: Missing shadow color in $source. Use <shadow:black> or <!shadow>.")
    }
    if (emptyStyle.containsMatchIn(source)) {
        throw ConfigurationException("$location: Missing style name in $source. Use <style:name> from styles.yml.")
    }
    var line = 1
    for (part in reset.split(source)) {
        try {
            lint.deserializeToTree(part)
        } catch (error: IllegalArgumentException) {
            throw ConfigurationException("$location: Invalid MiniMessage in $part. ${error.message}", error)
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
