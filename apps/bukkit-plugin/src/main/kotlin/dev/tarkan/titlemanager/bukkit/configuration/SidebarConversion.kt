package dev.tarkan.titlemanager.bukkit.configuration

import com.charleskorn.kaml.Yaml
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import org.snakeyaml.engine.v2.common.FlowStyle
import org.snakeyaml.engine.v2.common.ScalarStyle
import org.snakeyaml.engine.v2.nodes.MappingNode
import org.snakeyaml.engine.v2.nodes.NodeTuple
import org.snakeyaml.engine.v2.nodes.ScalarNode
import org.snakeyaml.engine.v2.nodes.SequenceNode
import org.snakeyaml.engine.v2.nodes.Tag

@Serializable
data class SidebarConversion(val proposed: String, val comparisons: List<String>, val applied: Boolean, val fileName: String)

internal fun convertSidebar(source: String, sidebar: ScoreboardConfiguration, fileName: String): SidebarConversion? {
    if (sidebar.rows != null && sidebar.worlds.values.all { it.rows != null }) return null
    try {
        val proposed = convertLayouts(source, sidebar)
        val converted = ScoreboardConfiguration(Yaml.default.decodeFromString<ScoreboardFile>(proposed), sidebar.textFormat, sidebar.namedStyles)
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
            before.updateIntervalMilliseconds == after.updateIntervalMilliseconds && before.showScores == after.showScores &&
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
    root.convertRows(sidebar, "Main Sidebar")
    if (sidebar.worlds.isNotEmpty()) {
        val worlds = root.mapping("worlds")
        val existing = worlds.value.associate { (it.keyNode as ScalarNode).value to it.valueNode as MappingNode }
        for ((name, world) in sidebar.worlds) {
            val layout = existing[name] ?: worlds.mapping(name)
            if (sidebar.rows == null) {
                // A legacy world replaces the whole Sidebar. Pin its own defaults
                // before changing the main layout to one that inherits instead.
                layout.put("enabled", bool(world.enabled))
                layout.put("updateIntervalMilliseconds", ScalarNode(Tag.INT, world.updateIntervalMilliseconds.toString(), ScalarStyle.PLAIN))
                layout.put("title", quotedText(world.title))
                layout.put("showScores", bool(world.showScores))
                if (sidebar.scoreStyle != null && world.scoreStyle == null) layout.put("inheritScoreStyle", bool(false))
            }
            layout.convertRows(world, "World '$name'")
        }
    }
    return root.renderYaml()
}

private fun MappingNode.convertRows(layout: ScoreboardConfigurationPart, label: String) {
    if (layout.rows != null) return
    val lines = layout.content.lines()
    require(lines.size <= MAX_SCOREBOARD_LINES) {
        "$label has ${lines.size} lines. Reduce it to $MAX_SCOREBOARD_LINES rows before conversion."
    }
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
    value[index] = NodeTuple(key, rows)
}

private fun bool(value: Boolean) = ScalarNode(Tag.BOOL, value.toString(), ScalarStyle.PLAIN)
