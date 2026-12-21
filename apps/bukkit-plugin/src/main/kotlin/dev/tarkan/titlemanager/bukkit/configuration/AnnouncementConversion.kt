package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.extensions.splitTypedLineBreak
import kotlinx.serialization.Serializable
import org.snakeyaml.engine.v2.common.FlowStyle
import org.snakeyaml.engine.v2.common.ScalarStyle
import org.snakeyaml.engine.v2.nodes.MappingNode
import org.snakeyaml.engine.v2.nodes.ScalarNode
import org.snakeyaml.engine.v2.nodes.SequenceNode
import org.snakeyaml.engine.v2.nodes.Tag

@Serializable
data class AnnouncementConversion(val proposed: String, val applied: Boolean, val fileName: String)

internal fun convertAnnouncements(source: String, config: AnnouncerConfiguration): String {
    val root = parseMapping(source)
    root.value.removeAll { (it.keyNode as ScalarNode).value == "announcements" }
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
        val entries = List(maxOf(legacy.titles.size, legacy.actionbar.size)) { index ->
            val entry = MappingNode(Tag.MAP, mutableListOf(), FlowStyle.BLOCK)
            legacy.titles.getOrNull(index)?.let { title ->
                val parts = title.splitTypedLineBreak(2)
                if (parts.first().isNotEmpty() || parts.size == 1) entry.put("title", quotedText(parts.first()))
                parts.getOrNull(1)?.let { entry.put("subtitle", quotedText(it)) }
            }
            legacy.actionbar.getOrNull(index)?.let { entry.put("actionbar", quotedText(it)) }
            entry
        }
        schedule.put("messages", SequenceNode(Tag.SEQ, entries, FlowStyle.BLOCK))
    }
    return root.renderYaml()
}

private fun duration(value: String) = ScalarNode(Tag.STR, value, ScalarStyle.PLAIN)
