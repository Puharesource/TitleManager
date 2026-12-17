package dev.tarkan.titlemanager.bukkit.configuration

import com.charleskorn.kaml.Yaml
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import org.snakeyaml.engine.v2.api.Dump
import org.snakeyaml.engine.v2.api.DumpSettings
import org.snakeyaml.engine.v2.api.LoadSettings
import org.snakeyaml.engine.v2.api.StreamDataWriter
import org.snakeyaml.engine.v2.api.lowlevel.Compose
import org.snakeyaml.engine.v2.common.FlowStyle
import org.snakeyaml.engine.v2.common.ScalarStyle
import org.snakeyaml.engine.v2.nodes.*
import java.io.StringWriter
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.*
import kotlin.io.path.*

@Serializable
data class SidebarConversion(val proposed: String, val comparisons: List<String>, val applied: Boolean)

internal fun convertSidebar(file: Path, source: String, sidebar: ScoreboardConfiguration, apply: Boolean): SidebarConversion? {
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
        if (apply) {
            val staged = Files.createTempFile(file.parent, ".scoreboard-", ".tmp")
            try {
                Files.copy(file, staged, REPLACE_EXISTING, COPY_ATTRIBUTES)
                staged.writeText(proposed)
                require(!file.isSymbolicLink() && file.readText() == source) { "File changed during validation. Preview again." }
                Files.move(staged, file, ATOMIC_MOVE, REPLACE_EXISTING)
            } finally {
                staged.deleteIfExists()
            }
        }
        return SidebarConversion(proposed, comparisons, apply)
    } catch (error: Exception) {
        throw ConfigurationLoadException(file.name, error)
    }
}

private fun compareLayout(label: String, before: ScoreboardConfigurationPart, after: ScoreboardConfigurationPart): String {
    val rows = before.rows ?: before.content.lines().asReversed().map { SidebarRow(it) }
    require(rows == after.rows && before.title == after.title && before.enabled == after.enabled &&
        before.updateIntervalMilliseconds == after.updateIntervalMilliseconds && before.showScores == after.showScores &&
        before.scoreStyle == after.scoreStyle && before.textFormat == after.textFormat) {
        "$label would change during Sidebar conversion. Check the original settings."
    }
    val status = if (before.enabled) "enabled" else "disabled"
    val order = if (before.rows == null) "bottom-first content" else "top-first rows"
    return "$label: $order → top-first rows, ${rows.size} rows, $status, showScores=${before.showScores}. Layout verified."
}

private fun convertLayouts(source: String, sidebar: ScoreboardConfiguration): String {
    val root = Compose(LoadSettings.builder().setParseComments(true).build()).composeString(source).get() as MappingNode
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
                layout.put("title", text(world.title))
                layout.put("showScores", bool(world.showScores))
                if (sidebar.scoreStyle != null && world.scoreStyle == null) layout.put("inheritScoreStyle", bool(false))
            }
            layout.convertRows(world, "World '$name'")
        }
    }
    val settings = DumpSettings.builder().setDumpComments(true).setSplitLines(false)
        .setIndentWithIndicator(true).setIndicatorIndent(2).build()
    val writer = object : StringWriter(), StreamDataWriter {
        override fun flush() = super<StringWriter>.flush()
    }
    Dump(settings).dumpNode(root, writer)
    return writer.toString()
}

private fun MappingNode.convertRows(layout: ScoreboardConfigurationPart, label: String) {
    if (layout.rows != null) return
    value.removeAll { (it.keyNode as ScalarNode).value == "content" }
    val lines = layout.content.lines()
    require(lines.size <= MAX_SCOREBOARD_LINES) {
        "$label has ${lines.size} lines. Reduce it to $MAX_SCOREBOARD_LINES rows before conversion."
    }
    put("showScores", bool(layout.showScores))
    put("rows", SequenceNode(Tag.SEQ, lines.asReversed().map(::text), FlowStyle.BLOCK))
}

private fun bool(value: Boolean) = ScalarNode(Tag.BOOL, value.toString(), ScalarStyle.PLAIN)
private fun text(value: String) = ScalarNode(Tag.STR, value, ScalarStyle.DOUBLE_QUOTED)

private fun MappingNode.mapping(name: String) =
    put(name, MappingNode(Tag.MAP, mutableListOf(), FlowStyle.BLOCK)) as MappingNode

private fun MappingNode.put(name: String, node: Node): Node {
    val existing = value.firstOrNull { (it.keyNode as ScalarNode).value == name }
    if (existing != null) {
        if (existing.valueNode.tag != Tag.NULL) return existing.valueNode
        value.remove(existing)
    }
    value.add(NodeTuple(ScalarNode(Tag.STR, name, ScalarStyle.PLAIN), node))
    return node
}
