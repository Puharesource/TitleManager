package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.extensions.splitTypedLineBreak
import dev.tarkan.titlemanager.minecraft.authoring.LegacyAnnouncement
import kotlinx.serialization.Serializable
import org.snakeyaml.engine.v2.common.FlowStyle
import org.snakeyaml.engine.v2.common.ScalarStyle
import org.snakeyaml.engine.v2.nodes.MappingNode
import org.snakeyaml.engine.v2.nodes.NodeTuple
import org.snakeyaml.engine.v2.nodes.ScalarNode
import org.snakeyaml.engine.v2.nodes.SequenceNode
import org.snakeyaml.engine.v2.nodes.Tag

@Serializable
data class AnnouncementConversion(val proposed: String, val applied: Boolean, val fileName: String)

internal fun convertAnnouncements(source: String, config: AnnouncerConfiguration): String {
    val root = parseMapping(source)
    val original = root.value.toList()
    val legacySection = original.single { (it.keyNode as ScalarNode).value == "announcements" }
    val existing = original.find { (it.keyNode as ScalarNode).value == "schedules" }
    root.value.remove(legacySection)
    val schedules = root.mapping("schedules")
    for ((id, legacy) in config.announcements) {
        require(id !in config.schedules) { "Rename announcements.$id before conversion. schedules.$id already exists." }
        val schedule = schedules.mapping(id)
        // The file declares seconds even though the old scheduler internally counted ticks.
        schedule.put("interval", duration("${legacy.interval}s"))
        val timings = schedule.mapping("defaults").mapping("timings")
        timings.put("fadeIn", duration("${legacy.timings.fadeIn}t"))
        timings.put("stay", duration("${legacy.timings.stay}t"))
        timings.put("fadeOut", duration("${legacy.timings.fadeOut}t"))
        val entries = legacy.messages()
        schedule.put("messages", SequenceNode(Tag.SEQ, entries, FlowStyle.BLOCK))
    }
    // Keep unrelated settings and comments outside the emitted schedules.
    if (root.flowStyle == FlowStyle.FLOW) return source.replaceFlow(legacySection, existing, schedules)
    val lines = source.lines().toMutableList()
    val replacement = MappingNode(Tag.MAP, mutableListOf(), FlowStyle.BLOCK)
    replacement.put("schedules", schedules)
    val changes = listOfNotNull(legacySection, existing).sortedByDescending { it.keyNode.startMark.get().line }
    for (section in changes) {
        val mark = section.keyNode.startMark.get()
        val start = mark.line
        val indent = lines[start].take(mark.column)
        require(indent.isBlank()) { "Use one root setting per line before conversion" }
        val next = original.getOrNull(original.indexOf(section) + 1)
        var end = next?.keyNode?.startMark?.get()?.line ?: lines.size
        while (end > start && (lines[end - 1].isBlank() || lines[end - 1].trimStart().startsWith('#') || lines[end - 1].startsWith("..."))) end--
        lines.subList(start, end).clear()
        if (section === (existing ?: legacySection)) {
            lines.addAll(start, replacement.renderYaml().trimEnd('\n').lines().map { indent + it })
        }
    }
    return lines.joinToString(if ("\r\n" in source) "\r\n" else "\n")
}

private fun LegacyAnnouncement.messages() = List(maxOf(titles.size, actionbar.size)) { index ->
    val entry = MappingNode(Tag.MAP, mutableListOf(), FlowStyle.BLOCK)
    titles.getOrNull(index)?.let { title ->
        val parts = title.splitTypedLineBreak(2)
        if (parts.first().isNotEmpty() || parts.size == 1) entry.put("title", quotedText(parts.first()))
        parts.getOrNull(1)?.let { entry.put("subtitle", quotedText(it)) }
    }
    actionbar.getOrNull(index)?.let { entry.put("actionbar", quotedText(it)) }
    entry
}

private fun String.replaceFlow(legacy: NodeTuple, existing: NodeTuple?, schedules: MappingNode): String {
    schedules.flowStyle = FlowStyle.FLOW
    val rendered = schedules.renderYaml().trimEnd()
    val result = StringBuilder(this)
    // SnakeYAML marks count Unicode code points. Apply edits from the end so earlier offsets stay valid.
    for (section in listOfNotNull(legacy, existing).sortedByDescending { it.keyNode.startMark.get().index }) {
        val start = offsetByCodePoints(0, section.keyNode.startMark.get().index)
        val end = offsetByCodePoints(0, section.valueNode.endMark.get().index)
        if (section === (existing ?: legacy)) {
            result.replace(start, end, "schedules: $rendered")
        } else {
            // A final trailing comma is valid YAML. Never consume a following comment.
            val separator = nextNonWhitespace(end)
            result.delete(start, if (getOrNull(separator) == ',') separator + 1 else end)
        }
    }
    return result.toString()
}

private fun String.nextNonWhitespace(start: Int): Int {
    var position = start
    while (position < length && this[position].isWhitespace()) position++
    return position
}

private fun duration(value: String) = ScalarNode(Tag.STR, value, ScalarStyle.PLAIN)
