package dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi

import dev.tarkan.titlemanager.bukkit.diagnostics.DiagnosticsStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilityStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeServerVersion
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeSidebar
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeThreadingPolicy
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeVersionModule
import dev.tarkan.titlemanager.bukkit.diagnostics.SidebarScore
import dev.tarkan.titlemanager.bukkit.diagnostics.SidebarText
import dev.tarkan.titlemanager.bukkit.runtime.RuntimeCapabilityDetail
import dev.tarkan.titlemanager.bukkit.runtime.RuntimeTextConstants
import dev.tarkan.titlemanager.bukkit.runtime.SidebarObjectiveNames
import net.kyori.adventure.text.Component
import net.kyori.adventure.title.Title
import java.time.Duration
import net.md_5.bungee.api.ChatMessageType
import net.md_5.bungee.api.chat.TextComponent
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.scoreboard.DisplaySlot
import org.bukkit.scoreboard.Objective
import org.bukkit.scoreboard.Scoreboard
import org.bukkit.scoreboard.Team
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class BukkitApiRuntimeAdapter @JvmOverloads constructor(
    private val server: Server,
    private val serverVersion: RuntimeServerVersion = RuntimeServerVersion.from(server),
    private val paper: PaperComponents? = PaperComponents.detect()
) : RuntimeVersionModule {
    override val id = "bukkit-api"
    override val displayName = "$id (${serverVersion.displayVersion})"
    override val threadingPolicy = RuntimeThreadingPolicy.mainThreadOnly()
    override val capabilities get() = listOf(
        DiagnosticsStatus(RuntimeCapability.TITLES, RuntimeCapabilityStatus.AVAILABLE, RuntimeCapabilityDetail.ADVENTURE_API),
        DiagnosticsStatus(
            RuntimeCapability.ACTIONBAR, RuntimeCapabilityStatus.AVAILABLE,
            if (paperActionbar) RuntimeCapabilityDetail.ADVENTURE_API else RuntimeCapabilityDetail.SPIGOT_CHAT_MESSAGE_TYPE_API
        ),
        DiagnosticsStatus(RuntimeCapability.PLAYER_LIST, RuntimeCapabilityStatus.AVAILABLE, RuntimeCapabilityDetail.ADVENTURE_API),
        DiagnosticsStatus(RuntimeCapability.SIDEBAR, RuntimeCapabilityStatus.AVAILABLE, RuntimeCapabilityDetail.BUKKIT_SCOREBOARD_API),
        DiagnosticsStatus(RuntimeCapability.DIRECT_NMS, RuntimeCapabilityStatus.UNAVAILABLE, "no direct module selected for ${serverVersion.displayVersion}")
    )

    private val titleTimes = ConcurrentHashMap<UUID, BukkitApiTitleTicks>()

    override fun supportsTitleFonts(player: Player) = paper != null

    override fun sendTitleTimes(player: Player, times: Title.Times) {
        titleTimes[player.uniqueId] = BukkitApiTitleTicks.from(times)
    }

    override fun sendTitle(player: Player, title: Component) {
        val times = titleTimes.current(player)
        send(player, title, Component.empty(), times)
    }

    override fun sendSubtitle(player: Player, subtitle: Component) {
        val times = titleTimes.current(player)
        send(player, Component.empty(), subtitle, times)
    }

    override val sendsBothTitleLines: Boolean get() = true
    override fun clearTitleAndSubtitle(player: Player) = sendTitle(player, Component.empty())

    override fun showTitle(player: Player, title: Title) {
        val times = BukkitApiTitleTicks.from(title.times() ?: DEFAULT_TITLE_TIMES)
        send(player, title.title(), title.subtitle(), times)
    }

    private fun send(player: Player, title: Component, subtitle: Component, times: BukkitApiTitleTicks) {
        if (paper != null && (title.requiresComponent() || subtitle.requiresComponent())) {
            paper.showTitle(player, title, subtitle, times.fadeIn, times.stay, times.fadeOut)
        } else {
            player.sendTitle(title.toLegacyText(), subtitle.toLegacyText(), times.fadeIn, times.stay, times.fadeOut)
        }
    }

    private var paperActionbar = true

    @Suppress("DEPRECATION")
    override fun sendActionBar(player: Player, actionBar: Component) {
        if (actionBar.requiresComponent()) {
            if (paper == null) player.sendSpigotActionbar(actionBar) else paper.sendActionbar(player, actionBar)
            return
        }
        val text = actionBar.toLegacyText()
        if (paperActionbar) {
            try {
                // Paper drops empty strings. A reset alone clears the previous message.
                player.sendActionBar(text.ifEmpty { "§r" })
                return
            } catch (_: NoSuchMethodError) {
                // Spigot provides the Bungee chat overload instead.
                paperActionbar = false
            }
        }
        player.spigot().sendMessage(ChatMessageType.ACTION_BAR, *TextComponent.fromLegacyText(text))
    }

    override fun sendPlayerListHeaderAndFooter(player: Player, header: Component, footer: Component) {
        if (paper != null && (header.requiresComponent() || footer.requiresComponent())) {
            paper.playerList(player, header, footer)
        } else {
            player.setPlayerListHeaderFooter(header.toLegacyText(), footer.toLegacyText())
        }
    }

    override fun close() {
        titleTimes.clear()
    }

    private fun ConcurrentHashMap<UUID, BukkitApiTitleTicks>.current(player: Player): BukkitApiTitleTicks {
        return get(player.uniqueId) ?: DEFAULT_TITLE_TICKS
    }

    private val scoreFormats by lazy { PaperScoreFormats.detect(server) }

    override fun createSidebar(player: Player): RuntimeSidebar {
        val scoreboard = server.scoreboardManager.newScoreboard

        player.scoreboard = scoreboard

        return ScoreboardRuntimeSidebar(server, player, BukkitApiScoreboardHandler(
            scoreboard, serverVersion.matchesNmsVersion("v1_17_R1"), scoreFormats, paper
        ))
    }

    companion object {
        private val DEFAULT_TITLE_TICKS = BukkitApiTitleTicks(10, 70, 20)
        private val DEFAULT_TITLE_TIMES = Title.Times.times(
            Duration.ofMillis(500),
            Duration.ofMillis(3500),
            Duration.ofMillis(1000)
        )

        fun isCompatible(serverVersion: RuntimeServerVersion): Boolean {
            val version = serverVersion.minecraftVersion ?: return true
            val parts = version.split('.').mapNotNull { it.toIntOrNull() }
            val major = parts.getOrNull(0) ?: return false
            val minor = parts.getOrNull(1) ?: return false

            return major > 1 || (major == 1 && minor >= 17)
        }
    }
}

private data class BukkitApiTitleTicks(
    val fadeIn: Int,
    val stay: Int,
    val fadeOut: Int
) {
    companion object {
        fun from(times: Title.Times): BukkitApiTitleTicks {
            return BukkitApiTitleTicks(
                fadeIn = times.fadeIn().toTicks(),
                stay = times.stay().toTicks(),
                fadeOut = times.fadeOut().toTicks()
            )
        }

        private fun Duration.toTicks(): Int {
            return toMillis()
                .coerceAtLeast(0)
                .div(50)
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt()
        }
    }
}


private class BukkitApiScoreboardHandler(
    override val scoreboard: Scoreboard,
    private val limitedTeamFields: Boolean,
    private val scoreFormats: PaperScoreFormats?,
    private val paper: PaperComponents?,
    title: String = RuntimeTextConstants.SCOREBOARD_DEFAULT_TITLE
) : ScoreboardRuntimeSidebarHandler() {
    private data class Line(val text: SidebarText, val score: SidebarScore)
    private val lines = ConcurrentHashMap<Int, Line>()
    override val supportsCustomScores get() = scoreFormats != null
    private var objective: Objective

    override val supportsFonts get() = paper != null
    private var heading: SidebarText = SidebarText.Legacy("")
    override var title: String
        get() = heading.legacy
        set(value) = heading(SidebarText.Legacy(value))

    override fun heading(text: SidebarText) {
        if (heading == text) return
        heading = text
        if (paper != null && text is SidebarText.Styled) paper.heading(objective, text.component)
        else objective.setDisplayName(text.legacy.heading(128))
    }

    init {
        this.objective = getOrCreateObjective(title.sidebarPart(128))
        this.title = title
        this.objective.displaySlot = DisplaySlot.SIDEBAR
    }

    override fun get(index: Int) = lines[index]?.text?.legacy

    override fun set(index: Int, value: String) {
        set(index, value, SidebarScore.Native)
    }

    override fun set(index: Int, text: String, score: SidebarScore) = set(index, SidebarText.Legacy(text), score)

    override fun set(index: Int, text: SidebarText, score: SidebarScore): Boolean {
        val previous = lines[index]
        if (previous?.text != text) {
            val team = getOrCreateTeam(index)
            if (paper != null && text is SidebarText.Styled) paper.prefix(team, text.component)
            else if (limitedTeamFields) team.setRow(text.legacy, 64, stripColors = true)
            else team.setPrefix(text.legacy)
        }
        if (previous?.score != score) {
            val entry = objective.getScore(getTeamName(index))
            // Paper immediately sends each setter. Install the format before
            // the first ordering score so an empty value never flashes red.
            if (score != SidebarScore.Native || previous != null) scoreFormats?.apply(entry, score)
            if (previous == null) entry.score = RuntimeTextConstants.sidebarScore(index)
        }
        lines[index] = Line(text, score)
        return supportsCustomScores || score == SidebarScore.Native
    }

    override fun remove(index: Int) {
        if (lines.remove(index) != null) resetEntry(getTeamName(index))
    }

    private fun getTeamName(index: Int): String = RuntimeTextConstants.scoreboardEntry(index)

    // The string overload is available before Bukkit introduced Criteria.
    @Suppress("DEPRECATION")
    private fun getOrCreateObjective(title: String = this.title): Objective {
        val name = SidebarObjectiveNames.next()

        return scoreboard.getObjective(name) ?: scoreboard.registerNewObjective(name, "dummy", title)
    }

    private fun getOrCreateTeam(index: Int): Team {
        val name = getTeamName(index)
        var team = scoreboard.getTeam(name)

        if (team != null) {
            return team
        }

        team = scoreboard.registerNewTeam(name)
        team.addEntry(name)

        return team
    }

}
