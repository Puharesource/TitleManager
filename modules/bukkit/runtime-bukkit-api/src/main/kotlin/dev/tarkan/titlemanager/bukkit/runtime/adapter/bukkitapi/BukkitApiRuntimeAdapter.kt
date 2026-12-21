package dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi

import dev.tarkan.titlemanager.bukkit.diagnostics.DiagnosticsStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilityStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimePlayerList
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
import net.md_5.bungee.api.ChatMessageType
import net.md_5.bungee.api.chat.TextComponent
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.scoreboard.DisplaySlot
import org.bukkit.scoreboard.Objective
import org.bukkit.scoreboard.Scoreboard
import java.time.Duration
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class BukkitApiRuntimeAdapter @JvmOverloads constructor(
    private val server: Server,
    private val serverVersion: RuntimeServerVersion = RuntimeServerVersion.from(server),
    private val paper: PaperComponents? = PaperComponents.detect(),
) : RuntimeVersionModule {
    override val id = "bukkit-api"
    override val displayName = "$id (${serverVersion.displayVersion})"
    override val threadingPolicy = RuntimeThreadingPolicy.mainThreadOnly()
    override val capabilities get() = listOf(
        DiagnosticsStatus(
            RuntimeCapability.TITLES,
            RuntimeCapabilityStatus.AVAILABLE,
            if (paper == null) RuntimeCapabilityDetail.SPIGOT_TITLE_API else "Bukkit Player.sendTitle for timed text, Paper Adventure for component styles",
        ),
        DiagnosticsStatus(
            RuntimeCapability.ACTIONBAR,
            RuntimeCapabilityStatus.AVAILABLE,
            if (paperActionbar) RuntimeCapabilityDetail.ADVENTURE_API else RuntimeCapabilityDetail.SPIGOT_CHAT_MESSAGE_TYPE_API,
        ),
        DiagnosticsStatus(RuntimeCapability.PLAYER_LIST, RuntimeCapabilityStatus.AVAILABLE, RuntimeCapabilityDetail.ADVENTURE_API),
        DiagnosticsStatus(RuntimeCapability.SIDEBAR, RuntimeCapabilityStatus.AVAILABLE, RuntimeCapabilityDetail.BUKKIT_SCOREBOARD_API),
        DiagnosticsStatus(RuntimeCapability.DIRECT_NMS, RuntimeCapabilityStatus.UNAVAILABLE, "no direct module selected for ${serverVersion.displayVersion}"),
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

    override fun createPlayerList(parse: (String) -> Component): RuntimePlayerList<*> = RuntimePlayerList({ parse(it).toLegacyText() }, Player::setPlayerListHeaderFooter)

    private var listFrames: ConvertedFrames<String>? = null

    override fun sendPlayerListHeaderAndFooter(player: Player, header: Component, footer: Component) {
        if (paper != null && (header.requiresComponent() || footer.requiresComponent())) {
            paper.playerList(player, header, footer)
        } else {
            val frames = listFrames ?: ConvertedFrames<String>().also { listFrames = it }
            player.setPlayerListHeaderFooter(
                frames.getOrPut(header) { header.toLegacyText() },
                frames.getOrPut(footer) { footer.toLegacyText() },
            )
        }
    }

    override fun release(player: Player) {
        titleTimes.remove(player.uniqueId)
    }

    override fun close() {
        listFrames = null
        paper?.clearSidebarFrames()
        titleTimes.clear()
    }

    private fun ConcurrentHashMap<UUID, BukkitApiTitleTicks>.current(player: Player): BukkitApiTitleTicks = get(player.uniqueId) ?: DEFAULT_TITLE_TICKS

    private val scoreFormats by lazy { PaperScoreFormats.detect(server) }

    override fun createSidebar(player: Player): RuntimeSidebar {
        val scoreboard = server.scoreboardManager.newScoreboard

        player.scoreboard = scoreboard

        return ScoreboardRuntimeSidebar(
            server,
            player,
            BukkitApiScoreboardHandler(
                scoreboard,
                serverVersion.matchesNmsVersion("v1_17_R1"),
                scoreFormats,
                paper,
            ),
        )
    }

    companion object {
        private val DEFAULT_TITLE_TICKS = BukkitApiTitleTicks(10, 70, 20)
        private val DEFAULT_TITLE_TIMES = Title.Times.times(
            Duration.ofMillis(500),
            Duration.ofMillis(3500),
            Duration.ofMillis(1000),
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
    val fadeOut: Int,
) {
    companion object {
        fun from(times: Title.Times): BukkitApiTitleTicks = BukkitApiTitleTicks(
            fadeIn = times.fadeIn().toTicks(),
            stay = times.stay().toTicks(),
            fadeOut = times.fadeOut().toTicks(),
        )

        private fun Duration.toTicks(): Int = toMillis()
            .coerceAtLeast(0)
            .div(50)
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
    }
}

private class BukkitApiScoreboardHandler(
    override val scoreboard: Scoreboard,
    private val limitedTeamFields: Boolean,
    override val scoreFormats: PaperScoreFormats?,
    override val paper: PaperComponents?,
    title: String = RuntimeTextConstants.SCOREBOARD_DEFAULT_TITLE,
) : ScoreboardRuntimeSidebarHandler() {
    override val objective: Objective
    override val colors = if (limitedTeamFields) SidebarColors.SPIGOT else SidebarColors.PAPER
    override val titleLimit = 128
    override val teamLimit = if (limitedTeamFields) 64 else null
    override val stripColors = true

    init {
        this.objective = getOrCreateObjective()
        // Paper registers a literal label. Use the same CraftChatMessage conversion as later headings.
        this.objective.displayName = title
        this.objective.displaySlot = DisplaySlot.SIDEBAR
    }

    // The string overload is available before Bukkit introduced Criteria.
    @Suppress("DEPRECATION")
    private fun getOrCreateObjective(): Objective {
        val name = SidebarObjectiveNames.next()

        return scoreboard.getObjective(name) ?: scoreboard.registerNewObjective(name, RuntimeTextConstants.SCOREBOARD_OBJECTIVE_CRITERIA, title)
    }
}
