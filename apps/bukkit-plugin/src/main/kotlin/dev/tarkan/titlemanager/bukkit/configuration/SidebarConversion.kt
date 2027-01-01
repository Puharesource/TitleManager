package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.minecraft.yaml.YamlReader
import it.krzeminski.snakeyaml.engine.kmp.common.FlowStyle
import it.krzeminski.snakeyaml.engine.kmp.common.ScalarStyle
import it.krzeminski.snakeyaml.engine.kmp.nodes.MappingNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.NodeTuple
import it.krzeminski.snakeyaml.engine.kmp.nodes.ScalarNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.SequenceNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.Tag
import kotlinx.serialization.Serializable

@Serializable
data class SidebarConversion(val proposed: String, val comparisons: List<String>, val applied: Boolean, val fileName: String)

internal fun convertSidebar(source: String, sidebar: ScoreboardConfiguration, fileName: String): SidebarConversion? {
    if (sidebar.rows != null && sidebar.worlds.values.all { it.rows != null }) return null
    try {
        val proposed = convertLayouts(source, sidebar)
        val converted = ScoreboardConfiguration(YamlReader.sidebar(fileName, proposed), sidebar.textFormat, sidebar.namedStyles)
        val comparisons = buildList {
            add(compareLayout("Main", sidebar, converted))
            require(sidebar.worlds.keys == converted.worlds.keys) { "Conversion changed the set of Sidebar worlds." }
            for ((name, world) in sidebar.worlds) {
                add(compareLayout("World '$name'", world, converted.worlds.getValue(name)))
            }
        }
        return SidebarConversion(proposed, comparisons, applied = false, fileName = fileName)
    } catch (error: Exception) {
        throw ConfigurationLoadException(fileName, error)
    }
}

private fun compareLayout(label: String, before: ScoreboardConfigurationPart, after: ScoreboardConfigurationPart): String {
    val rows = before.rows ?: before.content.lines().asReversed().map { SidebarRow(it) }
    require(
        rows == after.rows && before.title == after.title && before.enabled == after.enabled &&
            before.updateInterval == after.updateInterval && before.showScores == after.showScores &&
            before.scoreStyle == after.scoreStyle && before.textFormat == after.textFormat,
    ) {
        "$label would change during Sidebar conversion. Check the original settings."
    }
    val status = if (before.enabled) "enabled" else "disabled"
    val order = if (before.rows == null) "bottom-first content" else "top-first rows"
    return "$label: $order → top-first rows, ${rows.size} rows, $status, showScores=${before.showScores}. Layout verified."
}

private fun convertLayouts(source: String, sidebar: ScoreboardConfiguration): String {
    val root = parseMapping(source)
    root.convertRows(sidebar)
    if (sidebar.worlds.isNotEmpty()) {
        val worlds = root.mapping("worlds")
        val existing = worlds.value.associate { (it.keyNode as ScalarNode).value to it.valueNode as MappingNode }
        for ((name, world) in sidebar.worlds) {
            val layout = existing[name] ?: worlds.mapping(name)
            if (sidebar.rows == null) {
                // A legacy world replaces the whole Sidebar. Pin its own defaults
                // before changing the main layout to one that inherits instead.
                layout.put("enabled", bool(world.enabled))
                if (layout.value.none { (it.keyNode as ScalarNode).value == "updateIntervalMilliseconds" }) {
                    layout.put("updateInterval", duration(world.updateInterval.configString()))
                }
                layout.put("title", quotedText(world.title))
                layout.put("showScores", bool(world.showScores))
                if (sidebar.scoreStyle != null && world.scoreStyle == null) layout.put("inheritScoreStyle", bool(false))
            }
            layout.convertRows(world)
        }
    }
    return root.renderYaml()
}

private fun MappingNode.convertRows(layout: ScoreboardConfigurationPart) {
    if (layout.rows != null) return
    val lines = layout.content.lines()
    put("showScores", bool(layout.showScores))
    val rows = SequenceNode(Tag.SEQ, lines.asReversed().map(::quotedText), FlowStyle.BLOCK)
    val index = value.indexOfFirst { (it.keyNode as ScalarNode).value == "content" }
    if (index < 0) {
        put("rows", rows)
        return
    }

    // Keep the new key in the author's position. Block headers attach inline comments to
    // the key, while quoted and plain scalars can carry the comment on the value.
    val old = value[index]
    val key = ScalarNode(Tag.STR, "rows", ScalarStyle.PLAIN)
    key.blockComments = old.keyNode.blockComments.orEmpty() + old.valueNode.blockComments.orEmpty()
    key.inLineComments = old.keyNode.inLineComments.orEmpty() + old.valueNode.inLineComments.orEmpty()
    rows.endComments = old.valueNode.endComments
    value = value.toMutableList().apply { set(index, NodeTuple(key, rows)) }
}

private fun bool(value: Boolean) = ScalarNode(Tag.BOOL, value.toString(), ScalarStyle.PLAIN)
