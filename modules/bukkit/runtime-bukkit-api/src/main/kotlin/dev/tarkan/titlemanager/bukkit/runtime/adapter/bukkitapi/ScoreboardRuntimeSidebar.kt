package dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi

import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeSidebar
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.scoreboard.Objective
import org.bukkit.scoreboard.Scoreboard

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
