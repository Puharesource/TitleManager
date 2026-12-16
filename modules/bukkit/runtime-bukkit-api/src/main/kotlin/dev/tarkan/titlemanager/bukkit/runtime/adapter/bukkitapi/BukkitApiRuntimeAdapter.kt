package dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi

import dev.tarkan.titlemanager.bukkit.diagnostics.DiagnosticsStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilityStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeServerVersion
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeSidebar
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeThreadingPolicy
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeVersionModule
import dev.tarkan.titlemanager.bukkit.runtime.RuntimeCapabilityDetail
import dev.tarkan.titlemanager.bukkit.runtime.RuntimeTextConstants
import dev.tarkan.titlemanager.bukkit.runtime.SidebarObjectiveNames
import io.papermc.paper.scoreboard.numbers.NumberFormat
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
import java.util.concurrent.atomic.AtomicBoolean

class BukkitApiRuntimeAdapter(
    private val server: Server,
    private val serverVersion: RuntimeServerVersion = RuntimeServerVersion.from(server)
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

    override fun sendTitleTimes(player: Player, times: Title.Times) {
        titleTimes[player.uniqueId] = BukkitApiTitleTicks.from(times)
    }

    override fun sendTitle(player: Player, title: Component) {
        val times = titleTimes.current(player)
        player.sendTitle(title.toLegacyText(), "", times.fadeIn, times.stay, times.fadeOut)
    }

    override fun sendSubtitle(player: Player, subtitle: Component) {
        val times = titleTimes.current(player)
        player.sendTitle("", subtitle.toLegacyText(), times.fadeIn, times.stay, times.fadeOut)
    }

    // Bukkit sends both lines together, even when only one changes.
    override fun clearTitleAndSubtitle(player: Player) = sendTitle(player, Component.empty())

    override fun showTitle(player: Player, title: Title) {
        val times = BukkitApiTitleTicks.from(title.times() ?: DEFAULT_TITLE_TIMES)
        player.sendTitle(title.title().toLegacyText(), title.subtitle().toLegacyText(), times.fadeIn, times.stay, times.fadeOut)
    }

    private var paperActionbar = true

    @Suppress("DEPRECATION")
    override fun sendActionBar(player: Player, actionBar: Component) {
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
        player.setPlayerListHeaderFooter(header.toLegacyText(), footer.toLegacyText())
    }

    override fun close() {
        titleTimes.clear()
    }

    private fun ConcurrentHashMap<UUID, BukkitApiTitleTicks>.current(player: Player): BukkitApiTitleTicks {
        return get(player.uniqueId) ?: DEFAULT_TITLE_TICKS
    }

    override fun createSidebar(player: Player): RuntimeSidebar {
        val scoreboard = server.scoreboardManager.newScoreboard

        player.scoreboard = scoreboard

        return ScoreboardRuntimeSidebar(server, player, BukkitApiScoreboardHandler(scoreboard, serverVersion.matchesNmsVersion("v1_17_R1")))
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
    title: String = RuntimeTextConstants.SCOREBOARD_DEFAULT_TITLE,
    private val lines: MutableMap<Int, String> = ConcurrentHashMap()
) : ScoreboardRuntimeSidebarHandler() {
    private var objective: Objective
    private val isUpdatePending = AtomicBoolean(false)

    override var title: String = ""
        set(value) {
            if (field == value) {
                return
            }
            field = value
            objective.setDisplayName(value.heading(128))
            isUpdatePending.set(true)
        }

    init {
        this.objective = getOrCreateObjective(title.sidebarPart(128))
        this.title = title
        this.objective.displaySlot = DisplaySlot.SIDEBAR
    }

    override fun get(index: Int) = lines[index]

    override fun set(index: Int, text: String) {
        val isNew = lines[index] != text
        lines[index] = text
        val team = getOrCreateTeam(index)
        if (limitedTeamFields) team.setRow(text, 64, stripColors = true, onTruncation)
        else team.setPrefix(text)
        objective.getScore(getTeamName(index)).score = RuntimeTextConstants.sidebarScore(index)

        if (isNew) {
            isUpdatePending.set(true)
        }
    }

    private var scoreFormats = true

    override fun hideScore(index: Int): Boolean {
        if (!scoreFormats) return false
        val score = objective.getScore(getTeamName(index))
        scoreFormats = try {
            score.numberFormat(NumberFormat.blank())
            true
        } catch (_: NoClassDefFoundError) {
            false
        } catch (_: NoSuchMethodError) {
            false
        } catch (_: RuntimeException) {
            // Some implementations expose the Paper signature but reject the operation.
            false
        }
        return scoreFormats
    }

    override fun remove(index: Int) {
        val existed = lines.remove(index) != null

        if (existed) {
            val teamName = getTeamName(index)
            scoreboard.resetScores(teamName)
            scoreboard.getTeam(teamName)?.unregister()
            isUpdatePending.set(true)
        }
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
