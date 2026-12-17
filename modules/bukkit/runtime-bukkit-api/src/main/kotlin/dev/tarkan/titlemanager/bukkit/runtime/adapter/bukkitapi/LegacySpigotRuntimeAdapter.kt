@file:Suppress("DEPRECATION")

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
import net.kyori.adventure.text.Component
import dev.tarkan.titlemanager.bukkit.runtime.hudTextSerializer
import net.kyori.adventure.title.Title
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer
import net.md_5.bungee.chat.ComponentSerializer
import net.md_5.bungee.api.ChatMessageType
import net.md_5.bungee.api.chat.TextComponent
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.scoreboard.DisplaySlot
import org.bukkit.scoreboard.Objective
import org.bukkit.scoreboard.Scoreboard
import org.bukkit.scoreboard.Team
import java.time.Duration
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class LegacySpigotRuntimeAdapter(
    private val server: Server,
    private val serverVersion: RuntimeServerVersion
) : RuntimeVersionModule {
    override val id = "legacy-spigot-api"
    override val displayName = "$id (${serverVersion.displayVersion})"
    override val threadingPolicy = RuntimeThreadingPolicy.mainThreadOnly()
    // Keep the existing mixed routes through v1_16_R1. The two remaining
    // revisions have no packaged module and expose the complete Spigot API.
    private val playerListApi = serverVersion.nmsVersion in setOf("v1_16_R2", "v1_16_R3")
    override val capabilities = listOf(
        DiagnosticsStatus(RuntimeCapability.TITLES, RuntimeCapabilityStatus.AVAILABLE, RuntimeCapabilityDetail.SPIGOT_TITLE_API),
        DiagnosticsStatus(RuntimeCapability.ACTIONBAR, RuntimeCapabilityStatus.AVAILABLE, RuntimeCapabilityDetail.SPIGOT_CHAT_MESSAGE_TYPE_API),
        DiagnosticsStatus(
            RuntimeCapability.PLAYER_LIST,
            if (playerListApi) RuntimeCapabilityStatus.AVAILABLE else RuntimeCapabilityStatus.UNAVAILABLE,
            if (playerListApi) "Spigot Player.setPlayerListHeaderFooter" else RuntimeCapabilityDetail.LEGACY_PLAYER_LIST_REQUIRES_NMS
        ),
        DiagnosticsStatus(RuntimeCapability.SIDEBAR, RuntimeCapabilityStatus.AVAILABLE, RuntimeCapabilityDetail.BUKKIT_SCOREBOARD_STRING_API),
        DiagnosticsStatus(
            RuntimeCapability.DIRECT_NMS,
            RuntimeCapabilityStatus.UNAVAILABLE,
            "legacy Spigot API fallback selected; direct NMS module not available for ${serverVersion.displayVersion}"
        )
    )

    private val titleTimes = ConcurrentHashMap<UUID, LegacyTitleTicks>()

    override fun sendTitleTimes(player: Player, times: Title.Times) {
        titleTimes[player.uniqueId] = LegacyTitleTicks.from(times)
    }

    override fun sendTitle(player: Player, title: Component) {
        val times = titleTimes.current(player)
        player.sendTitle(title.toLegacyText(), "", times.fadeIn, times.stay, times.fadeOut)
    }

    override fun sendSubtitle(player: Player, subtitle: Component) {
        val times = titleTimes.current(player)
        player.sendTitle("", subtitle.toLegacyText(), times.fadeIn, times.stay, times.fadeOut)
    }

    override val sendsBothTitleLines: Boolean get() = true
    override fun clearTitleAndSubtitle(player: Player) = sendTitle(player, Component.empty())

    override fun showTitle(player: Player, title: Title) {
        val times = LegacyTitleTicks.from(title.times() ?: DEFAULT_TITLE_TIMES)
        player.sendTitle(title.title().toLegacyText(), title.subtitle().toLegacyText(), times.fadeIn, times.stay, times.fadeOut)
    }

    override fun sendActionBar(player: Player, actionBar: Component) {
        if (serverVersion.minecraftVersion?.startsWith("1.16") == true && actionBar.requiresComponent()) {
            player.sendSpigotActionbar(actionBar)
        } else {
            player.spigot().sendMessage(ChatMessageType.ACTION_BAR, *TextComponent.fromLegacyText(actionBar.toLegacyText()))
        }
    }

    override fun sendPlayerListHeaderAndFooter(player: Player, header: Component, footer: Component) {
        if (!playerListApi) {
            throw UnsupportedOperationException("${RuntimeCapability.PLAYER_LIST} is unavailable in the legacy Spigot API runtime")
        }
        player.setPlayerListHeaderFooter(header.toLegacyText(), footer.toLegacyText())
    }

    override fun createSidebar(player: Player): RuntimeSidebar {
        val scoreboard = server.scoreboardManager.newScoreboard

        player.scoreboard = scoreboard

        return ScoreboardRuntimeSidebar(server, player, LegacySpigotScoreboardHandler(scoreboard, serverVersion))
    }

    override fun close() {
        titleTimes.clear()
    }

    private fun ConcurrentHashMap<UUID, LegacyTitleTicks>.current(player: Player): LegacyTitleTicks {
        return get(player.uniqueId) ?: DEFAULT_TITLE_TICKS
    }

    companion object {
        fun isCompatible(serverVersion: RuntimeServerVersion): Boolean {
            val version = serverVersion.minecraftVersion ?: return false
            val parts = version.split('.').mapNotNull { it.toIntOrNull() }
            val major = parts.getOrNull(0) ?: return false
            val minor = parts.getOrNull(1) ?: return false

            return major == 1 && minor in 12..16
        }

        private val DEFAULT_TITLE_TICKS = LegacyTitleTicks(10, 70, 20)
        private val DEFAULT_TITLE_TIMES = Title.Times.times(
            Duration.ofMillis(500),
            Duration.ofMillis(3500),
            Duration.ofMillis(1000)
        )
    }
}

private fun Component.bungee() = ComponentSerializer.parse(GsonComponentSerializer.gson().serialize(this))

internal fun Player.sendSpigotActionbar(actionbar: Component) {
    spigot().sendMessage(ChatMessageType.ACTION_BAR, *actionbar.bungee())
}

fun Player.sendSpigotChat(message: Component) {
    spigot().sendMessage(*message.bungee())
}

/** Before 1.16 the Bungee serializer expects hoverEvent.value instead of contents. */
fun Player.sendLegacySpigotChat(message: Component) {
    val json = GsonComponentSerializer.colorDownsamplingGson().serialize(message)
    spigot().sendMessage(*ComponentSerializer.parse(json))
}

internal fun Component.toLegacyText(): String {
    return hudTextSerializer.serialize(this)
}

class LegacySpigotTitleOnlyRuntimeAdapter(
    private val server: Server,
    private val serverVersion: RuntimeServerVersion
) : RuntimeVersionModule {
    override val id = "legacy-spigot-title-api"
    override val displayName = "$id (${serverVersion.displayVersion})"
    override val threadingPolicy = RuntimeThreadingPolicy.mainThreadOnly()
    override val capabilities = listOf(
        DiagnosticsStatus(RuntimeCapability.TITLES, RuntimeCapabilityStatus.AVAILABLE, RuntimeCapabilityDetail.SPIGOT_TITLE_API_WITHOUT_TIMING),
        DiagnosticsStatus(
            RuntimeCapability.ACTIONBAR,
            RuntimeCapabilityStatus.UNAVAILABLE,
            RuntimeCapabilityDetail.LEGACY_ACTIONBAR_REQUIRES_NMS
        ),
        DiagnosticsStatus(
            RuntimeCapability.PLAYER_LIST,
            RuntimeCapabilityStatus.UNAVAILABLE,
            RuntimeCapabilityDetail.LEGACY_PLAYER_LIST_REQUIRES_NMS
        ),
        DiagnosticsStatus(RuntimeCapability.SIDEBAR, RuntimeCapabilityStatus.AVAILABLE, RuntimeCapabilityDetail.BUKKIT_SCOREBOARD_STRING_API),
        DiagnosticsStatus(
            RuntimeCapability.DIRECT_NMS,
            RuntimeCapabilityStatus.UNAVAILABLE,
            "legacy Spigot title fallback selected; direct NMS module not available for ${serverVersion.displayVersion}"
        )
    )

    override fun sendTitleTimes(player: Player, times: Title.Times) {
    }

    override fun sendTitle(player: Player, title: Component) {
        player.sendTitle(title.toLegacyText(), "")
    }

    override fun sendSubtitle(player: Player, subtitle: Component) {
        player.sendTitle("", subtitle.toLegacyText())
    }

    override val sendsBothTitleLines: Boolean get() = true
    override fun clearTitleAndSubtitle(player: Player) = sendTitle(player, Component.empty())

    override fun showTitle(player: Player, title: Title) {
        player.sendTitle(title.title().toLegacyText(), title.subtitle().toLegacyText())
    }

    override fun sendActionBar(player: Player, actionBar: Component) {
        throw UnsupportedOperationException("${RuntimeCapability.ACTIONBAR} is unavailable in the title-only legacy Spigot API runtime")
    }

    override fun sendPlayerListHeaderAndFooter(player: Player, header: Component, footer: Component) {
        throw UnsupportedOperationException("${RuntimeCapability.PLAYER_LIST} is unavailable in the title-only legacy Spigot API runtime")
    }

    override fun createSidebar(player: Player): RuntimeSidebar {
        val scoreboard = server.scoreboardManager.newScoreboard

        player.scoreboard = scoreboard

        return ScoreboardRuntimeSidebar(server, player, LegacySpigotScoreboardHandler(scoreboard, serverVersion))
    }

    companion object {
        fun isCompatible(serverVersion: RuntimeServerVersion): Boolean {
            val version = serverVersion.minecraftVersion ?: return false
            val parts = version.split('.').mapNotNull { it.toIntOrNull() }
            val major = parts.getOrNull(0) ?: return false
            val minor = parts.getOrNull(1) ?: return false

            return major == 1 && minor in 8..11
        }
    }
}


private class LegacySpigotScoreboardHandler(
    override val scoreboard: Scoreboard,
    version: RuntimeServerVersion,
    title: String = RuntimeTextConstants.SCOREBOARD_DEFAULT_TITLE,
    private val lines: MutableMap<Int, String> = ConcurrentHashMap()
) : ScoreboardRuntimeSidebarHandler() {
    private val minor = version.minecraftVersion?.split('.')?.getOrNull(1)?.toIntOrNull()
    private val extended = minor in 13..16
    private val titleLimit = if (extended) 128 else RuntimeTextConstants.LEGACY_SCOREBOARD_TITLE_LIMIT
    private val teamLimit = if (extended) 64 else RuntimeTextConstants.LEGACY_SCOREBOARD_TEAM_TEXT_LIMIT
    private var objective: Objective

    override var title: String = ""
        set(value) {
            if (field == value) {
                return
            }

            field = value
            objective.setDisplayName(value.heading(titleLimit))
        }

    init {
        this.objective = getOrCreateObjective()
        this.title = title
        this.objective.displaySlot = DisplaySlot.SIDEBAR
    }

    override fun get(index: Int) = lines[index]

    override fun set(index: Int, text: String) {
        lines[index] = text

        val team = getOrCreateTeam(index)
        team.setRow(text, teamLimit, stripColors = minor == 16)
        objective.getScore(getTeamName(index)).score = RuntimeTextConstants.sidebarScore(index)
    }

    override fun remove(index: Int) {
        if (lines.remove(index) != null) resetEntry(getTeamName(index))
    }


    private fun getTeamName(index: Int): String = RuntimeTextConstants.scoreboardEntry(index)

    private fun getOrCreateObjective(): Objective {
        val name = SidebarObjectiveNames.next()

        return scoreboard.getObjective(name) ?: scoreboard.registerNewObjective(name, RuntimeTextConstants.SCOREBOARD_OBJECTIVE_CRITERIA)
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

private data class LegacyTitleTicks(
    val fadeIn: Int,
    val stay: Int,
    val fadeOut: Int
) {
    companion object {
        fun from(times: Title.Times): LegacyTitleTicks {
            return LegacyTitleTicks(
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
