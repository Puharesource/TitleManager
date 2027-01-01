package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.api.TitleManagerCoreApi
import dev.tarkan.titlemanager.bukkit.api.internal.visualTags
import dev.tarkan.titlemanager.bukkit.extensions.splitTypedLineBreak
import it.krzeminski.snakeyaml.engine.kmp.common.ScalarStyle
import it.krzeminski.snakeyaml.engine.kmp.nodes.AnchorNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.MappingNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.Node
import it.krzeminski.snakeyaml.engine.kmp.nodes.NodeTuple
import it.krzeminski.snakeyaml.engine.kmp.nodes.ScalarNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.SequenceNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.Tag
import kotlinx.serialization.Serializable
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import java.nio.file.Path

@Serializable
data class TextConversion(val proposed: Map<String, String>, val applied: Boolean)

internal fun convertText(
    sources: Map<String, String>,
    config: ConfigurationManager,
    files: List<Path>,
    warn: (String) -> Unit,
): Map<String, String> = buildMap {
    val global = config.advancedConfiguration.textFormat
    for ((name, override) in config.featureFormats()) {
        val source = sources[name] ?: continue
        if (config.welcomes != null && name in listOf("welcome-title.yml", "welcome-actionbar.yml")) continue
        val format = override ?: global
        val unified = name == ConfigurationFiles.WELCOME_CONFIGURATION_FILE_NAME
        val bar = if (unified) config.welcomes?.actionbarTextFormat ?: global else format
        if (format == TextFormat.MINIMESSAGE && bar == format) continue
        try {
            val root = parseMapping(source)
            val assets = FormattingSources(files, config.placeholderConfiguration)
            var ambiguous = false
            val changed = mutableSetOf<String>()
            // Omitted fields and worlds can still resolve to legacy defaults.
            val fields = root.value.filter { it.valueNode.tag != Tag.NULL }.map { (it.keyNode as ScalarNode).value }
            var mixed = when (name) {
                "player-list.yml" -> !fields.containsAll(listOf("header", "footer")) || config.playerListConfiguration.worlds.isNotEmpty()
                config.sidebarFile -> "title" !in fields || ("rows" !in fields && ("content" !in fields || config.scoreboardConfiguration.worlds.isNotEmpty()))
                else -> false
            }
            val separateBar = unified && "actionbarTextFormat" in fields
            root.editFields { path, key, value ->
                if (key == "scoreStyle") mixed = true
                if (key !in displayFields && !(name == config.sidebarFile && key == "value")) return@editFields value
                val actionbar = separateBar && (key == "actionbar" || path.endsWith("actionbar.text"))
                val mode = if (actionbar) bar else format
                if (mode == TextFormat.MINIMESSAGE) return@editFields value
                assets.visit("$name: $path", value) { location, text, _ ->
                    if (mode == TextFormat.MIXED || hasMarkup(text) || incompleteRgb.containsMatchIn(text)) {
                        ambiguous = true
                        warn("$location: Mixed or ambiguous text. Review tags, RGB codes and textFormat manually. Leaving $name unchanged.")
                    }
                }
                if (ambiguous) return@editFields value
                // Shared assets must continue to work in other features that still use legacy.
                if ("\${" in value || ("%{" in value && config.placeholderConfiguration.aliases.isNotEmpty())) mixed = true
                val converted = convertField(key, value)
                if (converted != value) changed += if (actionbar) "actionbarTextFormat" else "textFormat"
                converted
            }
            if (changed.isNotEmpty() && !ambiguous) {
                for (field in changed) root.setFormat(field, if (mixed) "mixed" else "minimessage")
                put(name, root.renderYaml())
            }
        } catch (error: Exception) {
            throw ConfigurationLoadException(name, error)
        }
    }
}

// Sidebar rows and legacy Title parts are rendered independently.
private fun convertField(key: String, value: String): String = when (key) {
    "content" -> value.lines().joinToString("\n", transform = ::convertLegacy)

    "titles" -> {
        val parts = value.splitTypedLineBreak(2)
        val marker = if (parts.size == 1) "" else value.substring(parts.first().length, value.length - parts.last().length)
        parts.joinToString(marker, transform = ::convertLegacy)
    }

    else -> convertLegacy(value)
}

private val incompleteRgb = Regex("""[&§]x(?!(?:[&§][a-f0-9]){6})""", RegexOption.IGNORE_CASE)
private val tag = Regex("""</?([!#\w-]+)(?=[:/>])""")
private fun hasMarkup(text: String) = tag.findAll(text).any {
    val name = it.groupValues[1].lowercase().removePrefix("!")
    name == "style" || visualTags.has(name)
}

private fun MappingNode.setFormat(name: String, format: String) {
    val node = ScalarNode(Tag.STR, format, ScalarStyle.PLAIN)
    val existing = value.indexOfFirst { (it.keyNode as ScalarNode).value == name }
    if (existing < 0) {
        put(name, node)
    } else {
        value = value.toMutableList().apply { set(existing, NodeTuple(get(existing).keyNode, node)) }
    }
}

internal val displayFields = setOf(
    "title", "subtitle", "header", "footer", "text", "content", "rows", "fallback",
    "titles", "actionbar", "chat", "hover",
)

internal fun Node.editFields(path: String = "", key: String = "", edit: (String, String, String) -> String): Node {
    when (this) {
        is MappingNode -> value = value.map { tuple ->
            val field = (tuple.keyNode as ScalarNode).value
            if (path.isEmpty() && field == "extensions") return@map tuple
            val location = if (path.isEmpty()) field else "$path.$field"
            NodeTuple(tuple.keyNode, tuple.valueNode.editFields(location, field, edit))
        }

        is SequenceNode -> {
            val children = value.mapIndexed { index, child -> child.editFields("$path[$index]", key, edit) }
            return SequenceNode(tag, children, flowStyle).also {
                it.inLineComments = inLineComments
                it.blockComments = blockComments
                it.endComments = endComments
            }
        }

        is AnchorNode -> return this

        is ScalarNode -> if (tag != Tag.NULL) {
            val text = edit(path, key, value)
            if (text != value) {
                return quotedText(text).also {
                    it.inLineComments = inLineComments
                    it.blockComments = blockComments
                    it.endComments = endComments
                }
            }
        }
    }
    return this
}

// Protect the exact spelling of animation data (including nested placeholders), escapes and arguments.
private val expression = Regex("""[$%]\{(?:%\{(?:[^}\\]++|\\.)*}|[^}%\\]++|%(?!\{)|\\.)*}""")

private fun convertLegacy(source: String): String {
    if ("%{" !in source && "\${" !in source) return convertRuns(source)
    val expressions = mutableListOf<String>()
    val token = generateSequence("\u0000") { it + "\u0000" }.first { it !in source }
    val plain = expression.replace(source) {
        expressions += it.value
        token
    }
    val converted = convertRuns(plain)
    if (expressions.isEmpty()) return converted
    var index = 0
    return Regex(Regex.escape(token)).replace(converted) { expressions[index++] }
}

// MiniMessage's serializer can omit trailing closing tags. Write each complete run explicitly.
private fun convertRuns(source: String) = buildString {
    for (run in TitleManagerCoreApi.renderLegacyText(source)) {
        val tags = buildList {
            run.color?.let { add(NamedTextColor.namedColor(TextColor.fromHexString(it)!!.value())?.toString() ?: it) }
            if (run.bold) add("bold")
            if (run.italic) add("italic")
            if (run.underlined) add("underlined")
            if (run.strikethrough) add("strikethrough")
            if (run.obfuscated) add("obfuscated")
        }
        tags.forEach { append("<$it>") }
        append(run.text.replace("\\", "\\\\").replace("<", "\\<"))
        tags.asReversed().forEach { append("</$it>") }
    }
}
