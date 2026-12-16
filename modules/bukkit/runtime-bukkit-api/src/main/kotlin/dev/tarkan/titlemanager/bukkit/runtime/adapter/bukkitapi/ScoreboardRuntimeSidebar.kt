package dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi

import dev.tarkan.titlemanager.bukkit.diagnostics.LimitedSidebar
import dev.tarkan.titlemanager.bukkit.runtime.RuntimeTextConstants
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.scoreboard.Objective
import org.bukkit.scoreboard.Scoreboard
import org.bukkit.scoreboard.Team

internal abstract class ScoreboardRuntimeSidebarHandler {
    abstract val scoreboard: Scoreboard
    protected abstract val objective: Objective
    protected abstract val titleLimit: Int
    protected abstract val teamLimit: Int?
    protected abstract val stripColors: Boolean
    protected abstract val colors: SidebarColors
    var onTruncation: (String, Int) -> Unit = { _, _ -> }

    private var displayedTitle = RuntimeTextConstants.SCOREBOARD_DEFAULT_TITLE
    var title = displayedTitle
        set(value) {
            if (field == value) return
            val heading = value.sidebarPart(titleLimit)
            if (value.visibleTextRemains(heading.length)) onTruncation("heading", titleLimit)
            if (!colors.equivalent(displayedTitle, heading)) {
                objective.setDisplayName(heading)
                displayedTitle = heading
            }
            field = value
        }

    // One main-thread record per active row. A new Bukkit team starts with empty fields.
    private val rows = arrayOfNulls<SidebarRow>(RuntimeTextConstants.SCOREBOARD_ENTRIES.size)

    fun get(index: Int): String? = rows[index]?.text

    fun set(index: Int, value: String) {
        val existing = rows[index]
        if (existing?.text == value) return
        val name = RuntimeTextConstants.scoreboardEntry(index)
        val row = existing ?: SidebarRow(scoreboard.registerNewTeam(name).apply { addEntry(name) }, colors)
        row.update(value, teamLimit, stripColors, onTruncation)
        if (existing == null) {
            objective.getScore(name).score = RuntimeTextConstants.sidebarScore(index)
            rows[index] = row
        }
    }

    fun remove(index: Int) {
        val row = rows[index] ?: return
        rows[index] = null
        scoreboard.resetScores(RuntimeTextConstants.scoreboardEntry(index))
        row.team.unregister()
    }

    fun close() {
        scoreboard.objectives.forEach(Objective::unregister)
    }
}

internal class ScoreboardRuntimeSidebar(
    private val server: Server,
    private val owner: Player,
    private val handler: ScoreboardRuntimeSidebarHandler,
    private val requireSamePlayer: Boolean = false
) : LimitedSidebar {
    override var onTruncation: (String, Int) -> Unit by handler::onTruncation

    override var title: String
        get() = handler.title
        set(value) {
            handler.title = value
        }

    override fun isAppliedTo(player: Player): Boolean {
        return player.scoreboard == handler.scoreboard && (!requireSamePlayer || player.uniqueId == owner.uniqueId)
    }

    override fun get(index: Int): String? = handler.get(index)

    override fun set(index: Int, value: String) {
        handler.set(index, value)
    }

    override fun remove(index: Int) {
        handler.remove(index)
    }

    override fun close() {
        if (isAppliedTo(owner)) {
            owner.scoreboard = server.scoreboardManager.mainScoreboard
        }

        handler.close()
    }
}

private val rgbEscape = Regex("§x(?:§[0-9a-f]){6}", RegexOption.IGNORE_CASE)

// Bukkit counts UTF-16 code units, including formatting. Keep every escape
// (including all six RGB pairs) and surrogate pair on one side of the split.
internal fun String.sidebarPart(limit: Int): String {
    if (length <= limit) return this
    val rgb = lastIndexOf("§x", limit - 1, ignoreCase = true)
    if (rgb >= 0 && rgb + 14 > limit && rgbEscape.matchesAt(this, rgb)) return take(rgb)
    val last = this[limit - 1]
    return take(if (last == '§' || last.isHighSurrogate()) limit - 1 else limit)
}

private val sidebarFormat = Regex("${rgbEscape.pattern}|§[0-9a-fk-or]", RegexOption.IGNORE_CASE)

// Spigot 1.16.1 ChatColor.getLastColors treats the final RGB digit as a
// separate named color. Restore the complete color followed by its styles.
internal fun String.activeFormatting(): String = buildString {
    for (match in sidebarFormat.findAll(this@activeFormatting)) {
        if (match.value[1].lowercaseChar() !in 'k'..'o') clear()
        append(match.value)
    }
}

// Spigot CraftTeam counts UTF-16 units after stripping colors starting in 1.16.
// CraftObjective still counts the entire string including formatting.
private fun String.teamPart(limit: Int, stripColors: Boolean): String {
    if (!stripColors) return sidebarPart(limit)
    var end = 0
    var remaining = limit
    while (end < length && remaining > 0) {
        if (this[end] == '§') {
            val escape = sidebarFormat.matchAt(this, end)
            if (escape != null) {
                end += escape.value.length
                continue
            }
        }
        val width = Character.charCount(codePointAt(end))
        if (remaining < width) break
        remaining -= width
        end += width
    }
    return take(end)
}

private fun String.visibleTextRemains(end: Int) =
    end < length && sidebarFormat.replace(drop(end), "").isNotEmpty()

// CraftBukkit keeps only the last leading named color. Paper also encodes
// explicit style resets differently for one code and two (SidebarReferenceTest).
// Stop at any other escape, including the §x that starts an RGB sequence.
internal enum class SidebarColors {
    LITERAL, SPIGOT, PAPER;

    fun equivalent(previous: String, next: String): Boolean {
        if (previous == next) return true
        if (this == LITERAL || !previous.startsWith('§') || !next.startsWith('§')) return false
        val from = previous.lastLeadingColor()
        val to = next.lastLeadingColor()
        if (this == PAPER && from != to) return false
        val length = previous.length - from
        return length == next.length - to && previous.regionMatches(from, next, to, length)
    }

    private fun String.lastLeadingColor(): Int {
        var index = 0
        while (index + 1 < length && this[index] == '§' && this[index + 1].lowercaseChar() in "0123456789abcdef") {
            index += 2
        }
        return maxOf(0, index - 2)
    }
}

private class SidebarRow(val team: Team, private val colors: SidebarColors) {
    var text = ""
        private set
    private var prefix = ""
    private var suffix = ""

    fun update(value: String, limit: Int?, stripColors: Boolean, onTruncation: (String, Int) -> Unit) {
        val start = if (limit == null) value else value.teamPart(limit, stripColors)
        if (!colors.equivalent(prefix, start)) {
            team.setPrefix(start)
            prefix = start
        }
        val end = if (limit == null || start.length == value.length) "" else {
            val rest = value.drop(start.length)
            // The entry changes color. Restore active styles unless the suffix starts with a color or reset.
            val startsColor = rest.startsWith("§") && rest.length > 1 && rest[1].lowercaseChar() in "0123456789abcdefrx"
            val continuation = if (startsColor) rest else start.activeFormatting() + rest
            continuation.teamPart(limit, stripColors).also {
                if (continuation.visibleTextRemains(it.length)) onTruncation("row", limit * 2)
            }
        }
        if (!colors.equivalent(suffix, end)) {
            team.setSuffix(end)
            suffix = end
        }
        text = value
    }
}
