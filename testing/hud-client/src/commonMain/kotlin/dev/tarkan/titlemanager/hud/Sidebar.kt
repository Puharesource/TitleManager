package dev.tarkan.titlemanager.hud

import dev.tarkan.titlemanager.text.RichStyle
import dev.tarkan.titlemanager.text.RichText

data class Sidebar(val title: String, val rows: List<SidebarRow>) {
    var richTitle: RichText? = null
        internal set
}

/** [value] is the formatted right column. A blank format keeps [score] null for existing callers. */
data class SidebarRow(val text: String, val score: Int?, val value: String = score?.let { "§c$it" }.orEmpty()) {
    var richText: RichText? = null
        internal set
    var richValue: RichText? = null
        internal set
}

sealed interface ScoreFormat {
    data object Blank : ScoreFormat
    data class Styled(val style: String) : ScoreFormat {
        var richStyle: RichStyle? = null
            internal set
    }
    data class Fixed(val text: String) : ScoreFormat {
        var richText: RichText? = null
            internal set
    }
}

sealed interface SidebarPacket : HudPacket {
    data class Objective(val name: String, val mode: Int, val title: String?, val format: ScoreFormat? = null) : SidebarPacket {
        var richTitle: RichText? = null
            internal set
        val blank get() = format == ScoreFormat.Blank
    }
    data class Display(val slot: Int, val name: String) : SidebarPacket
    data class Score(
        val entry: String,
        val objective: String?,
        val value: Int?,
        val display: String? = null,
        val format: ScoreFormat? = null,
    ) : SidebarPacket {
        var richDisplay: RichText? = null
            internal set
        val blank get() = format == ScoreFormat.Blank
    }
    data class Team(val name: String, val mode: Int, val prefix: String, val suffix: String, val entries: List<String>) : SidebarPacket {
        var richPrefix: RichText? = null
            internal set
        var richSuffix: RichText? = null
            internal set
    }
}

private val formattingOnly = Regex("(§[0-9a-fk-orA-FK-OR])+")

internal class Scoreboard {
    private val objectives = mutableMapOf<String, SidebarPacket.Objective>()
    private val teams = mutableMapOf<String, SidebarPacket.Team>()
    private val membership = mutableMapOf<String, String>()
    private val scores = mutableMapOf<Pair<String, String>, SidebarPacket.Score>()
    private var displayed = ""

    val sidebar: Sidebar?
        get() {
            val objective = objectives[displayed] ?: return null
            val rows = scores.values.filter { it.objective == displayed && !it.entry.startsWith('#') }
                .sortedWith(compareByDescending<SidebarPacket.Score> { it.value }.thenBy { it.entry.lowercase() })
                .take(15).map { score ->
                    val team = teams[membership[score.entry]]
                    val entry = score.display ?: score.entry
                    val visible = if (formattingOnly.matches(entry)) "" else entry
                    val text = if (team == null) visible else team.prefix + visible + team.suffix
                    when (val format = score.format ?: objective.format) {
                        null -> SidebarRow(text, score.value)

                        ScoreFormat.Blank -> SidebarRow(text, null)

                        is ScoreFormat.Styled -> SidebarRow(text, score.value, format.style + score.value).apply {
                            richValue = format.richStyle?.let { RichText(score.value.toString(), it) }
                        }

                        is ScoreFormat.Fixed -> SidebarRow(text, score.value, format.text).apply {
                            richValue = format.richText
                        }
                    }.apply {
                        richText = if (team?.richPrefix == null) {
                            score.richDisplay
                        } else {
                            RichText(
                                "",
                                children = listOfNotNull(team.richPrefix, score.richDisplay ?: RichText(visible), team.richSuffix),
                            )
                        }
                    }
                }
            return Sidebar(checkNotNull(objective.title), rows).apply { richTitle = objective.richTitle }
        }

    fun apply(packet: SidebarPacket) {
        when (packet) {
            is SidebarPacket.Display -> if (packet.slot == 1) displayed = packet.name

            is SidebarPacket.Objective -> if (packet.mode == 1) {
                objectives.remove(packet.name)
                scores.keys.removeAll { it.first == packet.name }
                if (displayed == packet.name) displayed = ""
            } else {
                objectives[packet.name] = packet
            }

            is SidebarPacket.Score -> if (packet.value == null) {
                scores.keys.removeAll { it.second == packet.entry && (packet.objective == null || it.first == packet.objective) }
            } else {
                scores[checkNotNull(packet.objective) to packet.entry] = packet
            }

            is SidebarPacket.Team -> when (packet.mode) {
                1 -> {
                    teams.remove(packet.name)
                    membership.values.removeAll { it == packet.name }
                }

                4 -> packet.entries.forEach { if (membership[it] == packet.name) membership.remove(it) }

                else -> {
                    if (packet.mode != 3) teams[packet.name] = packet
                    packet.entries.forEach { membership[it] = packet.name }
                }
            }
        }
    }
}

private fun Payload.flag() = byte().also { require(it in 0..1) } == 1
private fun Payload.scoreFormat(): ScoreFormat? {
    if (!flag()) return null
    return when (val type = varInt()) {
        0 -> ScoreFormat.Blank
        1 -> scoreStyle()
        2 -> readText(nbt = true).let { ScoreFormat.Fixed(it.text).apply { richText = it.rich } }
        else -> throw IllegalArgumentException("Unsupported Sidebar score format $type")
    }
}

internal fun Payload.sidebarPacket(version: String, id: Int): SidebarPacket? {
    val wire = paperProtocols[version]
    val (objective, display, team, score, reset) = when (version) {
        "1.8", "1.8.3", "1.8.8" -> listOf(0x3b, 0x3d, 0x3e, 0x3c, -1)
        "1.9", "1.9.4", "1.10.2", "1.11.2" -> listOf(0x3f, 0x38, 0x41, 0x42, -1)
        "1.12.2" -> listOf(0x42, 0x3b, 0x44, 0x45, -1)
        "1.13", "1.13.2" -> listOf(0x45, 0x3e, 0x47, 0x48, -1)
        "1.14.4" -> listOf(0x49, 0x42, 0x4b, 0x4c, -1)
        "1.15.2", "1.16.1", "1.16.3", "1.16.5" -> listOf(0x4a, 0x43, 0x4c, 0x4d, -1)
        "1.17.1" -> listOf(0x53, 0x4c, 0x55, 0x56, -1)
        else -> wire?.run { listOf(objective, display, team, score, reset) } ?: return null
    }
    val modern = reset != -1
    val legacy = version.startsWith("1.") && version.substringAfter('.').substringBefore('.').toInt() <= 12
    fun text() = if (legacy) DecodedText(string()) else readText(nbt = modern)
    val packet = when (id) {
        objective -> {
            val name = string()
            val mode = byte().also { require(it in 0..2) }
            if (mode == 1) {
                SidebarPacket.Objective(name, mode, null)
            } else {
                val title = text()
                if (legacy) require(string() == "integer") else require(varInt() == 0)
                SidebarPacket.Objective(name, mode, title.text, if (modern) scoreFormat() else null).apply {
                    richTitle = title.rich
                }
            }
        }

        display -> SidebarPacket.Display(if (modern || version == "1.20.2") varInt() else byte(), string())

        score -> if (modern) {
            val entry = string()
            val name = string()
            val value = varInt()
            val label = if (flag()) readText(nbt = true) else null
            SidebarPacket.Score(entry, name, value, label?.text, scoreFormat()).apply { richDisplay = label?.rich }
        } else {
            val entry = string()
            val action = varInt().also { require(it in 0..1) }
            SidebarPacket.Score(entry, string().ifEmpty { null }, if (action == 0) varInt() else null)
        }

        reset -> {
            require(modern)
            SidebarPacket.Score(string(), if (flag()) string() else null, null)
        }

        team -> {
            val name = string()
            val mode = byte().also { require(it in 0..4) }
            var prefix = DecodedText("")
            var suffix = DecodedText("")
            if (mode == 0 || mode == 2) {
                text() // team display name
                if (wire?.teamEncoding == TeamEncoding.OPTIONAL_COLOR) {
                    prefix = text()
                    suffix = text()
                    require(varInt() in 0..3 && varInt() in 0..3)
                    if (flag()) require(varInt() in 0..15)
                    byte() // flags
                } else {
                    if (legacy) {
                        prefix = text()
                        suffix = text()
                    }
                    byte() // flags
                    if (wire?.teamEncoding == TeamEncoding.VARINTS) {
                        require(varInt() in 0..3 && varInt() in 0..3)
                    } else {
                        string() // name tag visibility
                        if (version != "1.8" && !version.startsWith("1.8.")) string() // collision
                    }
                    if (legacy) {
                        byte()
                    } else {
                        varInt() // color
                        prefix = text()
                        suffix = text()
                    }
                }
            }
            val entries = if (mode == 1 || mode == 2) emptyList() else List(varInt().also { require(it in 0..16384) }) { string() }
            SidebarPacket.Team(name, mode, prefix.text, suffix.text, entries).apply {
                // In legacy teams, formatting codes may continue across the joined strings.
                if (!legacy) {
                    richPrefix = prefix.rich
                    richSuffix = suffix.rich
                }
            }
        }

        else -> return null
    }
    requireEnd()
    return packet
}
