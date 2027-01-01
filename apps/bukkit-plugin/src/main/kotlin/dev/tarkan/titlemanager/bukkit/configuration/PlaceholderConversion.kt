package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.integration.externalTokens
import dev.tarkan.titlemanager.engine.placeholder.Literal
import dev.tarkan.titlemanager.minecraft.expressions.MinecraftGrammar
import it.krzeminski.snakeyaml.engine.kmp.nodes.MappingNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.NodeTuple
import it.krzeminski.snakeyaml.engine.kmp.nodes.ScalarNode

internal fun convertPlaceholders(sources: Map<String, String>, placeholderFile: String): Map<String, String> = buildMap {
    for ((name, source) in sources) {
        try {
            if (name.startsWith("animations/")) {
                val converted = requests(source)
                if (converted != source) put(name, converted)
                continue
            }
            val root = parseMapping(source)
            var changed = name == placeholderFile && root.convertIntervals()
            root.editFields { path, key, value ->
                if (!authoredField(name, placeholderFile, path, key)) return@editFields value
                requests(value).also { if (it != value) changed = true }
            }
            if (changed) put(name, root.renderYaml())
        } catch (failure: Exception) {
            throw ConfigurationLoadException(name, failure)
        }
    }
}

private fun authoredField(name: String, placeholderFile: String, path: String, key: String) =
    when (name) {
        placeholderFile -> path.startsWith("aliases.")
        ConfigurationFiles.ICONS_CONFIGURATION_FILE_NAME -> key in setOf("sprite", "head", "fallback")
        else -> key in displayFields || key == "value"
    }

private fun MappingNode.convertIntervals(): Boolean {
    var changed = false
    value = value.map { entry ->
        val key = (entry.keyNode as ScalarNode).value
        val milliseconds = key == "refreshIntervalsMilliseconds"
        if (!milliseconds && key != "refreshIntervals") return@map entry
        val overrides = entry.valueNode as MappingNode
        overrides.value = overrides.value.map { pair ->
            val old = (pair.keyNode as ScalarNode).value
            val name = if (externalTokens.matches(old)) explicitRequest(old) else old
            if (old != name) changed = true
            val interval = if (milliseconds) duration((pair.valueNode as ScalarNode).value + "ms") else pair.valueNode
            NodeTuple(if (old != name) quotedText(name) else pair.keyNode, interval)
        }
        if (!milliseconds) return@map entry
        changed = true
        NodeTuple(duration("refreshIntervals"), overrides)
    }
    return changed
}

// Keep expression arguments and fallbacks byte-for-byte, including literal percent signs.
private fun requests(source: String): String {
    if ('%' !in source) return source
    val result = StringBuilder(source)
    for (part in MinecraftGrammar.LEGACY.located(source).asReversed()) {
        val literal = (part.expression as? Literal)?.text ?: continue
        val converted = externalTokens.replace(literal) { explicitRequest(it.value) }
        if (literal != converted) result.replace(part.offset, part.offset + literal.length, converted)
    }
    return result.toString()
}
