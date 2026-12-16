package dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi

import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeSidebar
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.scoreboard.Objective
import org.bukkit.scoreboard.Scoreboard
import org.bukkit.scoreboard.Team

internal interface ScoreboardRuntimeSidebarHandler {
    val scoreboard: Scoreboard
    var title: String

    fun get(index: Int): String?

    fun set(index: Int, value: String)

    fun remove(index: Int)

    fun close() {
        scoreboard.objectives.forEach(Objective::unregister)
    }
}

internal class ScoreboardRuntimeSidebar(
    private val server: Server,
    private val owner: Player,
    private val handler: ScoreboardRuntimeSidebarHandler,
    private val requireSamePlayer: Boolean = false
) : RuntimeSidebar {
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

internal fun Team.setRow(text: String, limit: Int, stripColors: Boolean) {
    val prefix = text.teamPart(limit, stripColors)
    val rest = text.drop(prefix.length)
    // The entry between the two runs changes color. Restore active styles
    // unless the suffix starts with its own color or reset.
    val startsColor = rest.startsWith("§") && rest.length > 1 && rest[1].lowercaseChar() in "0123456789abcdefrx"
    val carry = if (rest.isEmpty() || startsColor) "" else prefix.activeFormatting()
    setPrefix(prefix)
    setSuffix((carry + rest).teamPart(limit, stripColors))
}
