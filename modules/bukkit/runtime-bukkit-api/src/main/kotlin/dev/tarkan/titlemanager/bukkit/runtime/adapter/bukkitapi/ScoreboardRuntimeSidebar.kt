package dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi

import dev.tarkan.titlemanager.bukkit.diagnostics.LimitedSidebar
import dev.tarkan.titlemanager.bukkit.diagnostics.SidebarScore
import dev.tarkan.titlemanager.bukkit.diagnostics.SidebarText
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.scoreboard.Objective
import org.bukkit.scoreboard.Scoreboard
import org.bukkit.scoreboard.Team

internal abstract class ScoreboardRuntimeSidebarHandler {
    abstract val scoreboard: Scoreboard
    abstract var title: String
    var onTruncation: (String, Int) -> Unit = { _, _ -> }

    protected fun String.heading(limit: Int) = sidebarPart(limit).also {
        if (visibleTextRemains(it.length)) onTruncation("heading", limit)
    }

    abstract fun get(index: Int): String?

    abstract fun set(index: Int, value: String)

    open val supportsFonts = false
    open fun heading(text: SidebarText) { title = text.legacy }
    open fun set(index: Int, text: SidebarText, score: SidebarScore) = set(index, text.legacy, score)
    open val supportsCustomScores = false

    open fun set(index: Int, text: String, score: SidebarScore): Boolean {
        set(index, text)
        return score == SidebarScore.Native
    }

    // A changed inline value may be clipped to the same pair of team fields.
    private val deliveredRows = mutableMapOf<String, Pair<String, String>>()

    protected fun Team.setRow(text: String, limit: Int, stripColors: Boolean) {
        val prefix = text.teamPart(limit, stripColors)
        val rest = text.drop(prefix.length)
        // The entry between the two runs changes color. Restore active styles
        // unless the suffix starts with its own color or reset.
        val startsColor = rest.startsWith("§") && rest.length > 1 && rest[1].lowercaseChar() in "0123456789abcdefrx"
        val carry = if (rest.isEmpty() || startsColor) "" else prefix.activeFormatting()
        val continuation = carry + rest
        val suffix = continuation.teamPart(limit, stripColors)
        val previous = deliveredRows[name]
        if (previous?.first != prefix) setPrefix(prefix)
        if (previous?.second != suffix) setSuffix(suffix)
        deliveredRows[name] = prefix to suffix
        if (continuation.visibleTextRemains(suffix.length)) onTruncation("row", limit * 2)
    }

    protected fun resetEntry(name: String) {
        deliveredRows.remove(name)
        scoreboard.resetScores(name)
        scoreboard.getTeam(name)?.unregister()
    }

    abstract fun remove(index: Int)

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

    override val supportsFonts get() = handler.supportsFonts
    override fun heading(text: SidebarText) = handler.heading(text)
    override fun set(index: Int, text: SidebarText, score: SidebarScore) = handler.set(index, text, score)
    override val supportsCustomScores get() = handler.supportsCustomScores

    override fun set(index: Int, value: String, showScore: Boolean) =
        set(index, value, if (showScore) SidebarScore.Native else SidebarScore.Blank)

    override fun set(index: Int, text: String, score: SidebarScore) = handler.set(index, text, score)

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
