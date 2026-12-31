package dev.tarkan.titlemanager.bukkit.api.internal

import dev.tarkan.titlemanager.bukkit.api.ActionbarSession
import dev.tarkan.titlemanager.bukkit.api.ActionbarSuspension
import dev.tarkan.titlemanager.bukkit.api.Announcements
import dev.tarkan.titlemanager.bukkit.api.BossBarDisplay
import dev.tarkan.titlemanager.bukkit.api.BossBarHandle
import dev.tarkan.titlemanager.bukkit.api.BossBarOptions
import dev.tarkan.titlemanager.bukkit.api.BossBarSession
import dev.tarkan.titlemanager.bukkit.api.Sidebar
import dev.tarkan.titlemanager.bukkit.api.SidebarSession
import dev.tarkan.titlemanager.bukkit.api.TitleManagerCountdown
import dev.tarkan.titlemanager.bukkit.api.TitleManagerSession
import dev.tarkan.titlemanager.bukkit.api.TitleSession
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarDefinition
import dev.tarkan.titlemanager.minecraft.hud.title.Title
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.text.RichText
import dev.tarkan.titlemanager.time.CountdownTiming
import dev.tarkan.titlemanager.time.DisconnectPolicy
import dev.tarkan.titlemanager.time.Timing
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.util.UUID

/** @suppress */
interface DisplayRuntime {
    /** Send and schedule Announcements independently of other plugins and configured schedules. */
    fun announcements(owner: Plugin): Announcements

    /** Use a player UUID for an independent personal Countdown, or null for a server-wide one. */
    fun createCountdown(owner: Plugin, id: String, duration: TitleManagerDuration, playerUniqueId: UUID?): TitleManagerCountdown

    /** Create an idle Countdown from a portable timing definition. */
    fun createCountdown(owner: Plugin, id: String, timing: CountdownTiming, playerUniqueId: UUID?, onDisconnect: DisconnectPolicy): TitleManagerCountdown

    /** Pass null for server-wide support or a specific current connection. */
    fun bossBarSupport(player: Player?): Support

    /** Shows a personal native Boss bar. Throws UnsupportedOperationException on Minecraft 1.8. */
    fun showBossBar(player: Player, display: BossBarDisplay): BossBarSession

    /** Starts a named timed or controlled Boss bar for one player on the Bukkit main thread. */
    fun showBossBar(owner: Plugin, player: Player, id: String): BossBarHandle

    /** Starts a named Boss bar for all viewers, including late arrivals, on the Bukkit main thread. */
    fun broadcastBossBar(owner: Plugin, id: String): BossBarHandle

    /** Starts a personal Boss bar with these settings instead of the configured definition. */
    fun showBossBar(owner: Plugin, player: Player, id: String, options: BossBarOptions): BossBarHandle

    /** Starts one shared timeline for every viewer with these settings. */
    fun broadcastBossBar(owner: Plugin, id: String, options: BossBarOptions): BossBarHandle

    /** Starts a named broadcast for the players captured at this call. */
    fun broadcastBossBar(owner: Plugin, players: Collection<Player>, id: String): BossBarHandle

    /** Starts a programmatic broadcast for the players captured at this call. */
    fun broadcastBossBar(owner: Plugin, players: Collection<Player>, id: String, options: BossBarOptions): BossBarHandle

    /** Show a controlled definition for the current run of the supplied Countdown. */
    fun showBossBar(owner: Plugin, player: Player, id: String, options: BossBarOptions, countdown: TitleManagerCountdown): BossBarHandle

    fun broadcastBossBar(owner: Plugin, id: String, options: BossBarOptions, countdown: TitleManagerCountdown): BossBarHandle

    fun broadcastBossBar(owner: Plugin, players: Collection<Player>, id: String, options: BossBarOptions, countdown: TitleManagerCountdown): BossBarHandle

    /** Show both lines synchronously on the server thread, with exact Minecraft tick timings. */
    fun showTitle(player: Player, title: Title): TitleSession

    fun showTitle(player: Player, title: String, subtitle: String, timing: Timing): TitleManagerSession

    /** Shows a static Title. Text is literal. Inline icon sources and alternatives resolve once for the player. */
    fun showTitle(player: Player, title: RichText, timing: Timing): TitleManagerSession

    fun sendActionbar(player: Player, message: String): TitleManagerSession

    /** Shows a foreground for a positive tick or elapsed duration. Edits keep its original deadline. */
    fun sendActionbar(player: Player, message: String, duration: TitleManagerDuration): ActionbarSession

    /** Uses a definition from actionbar.yml. Unknown names throw [IllegalArgumentException]. */
    fun showActionbar(player: Player, id: String): ActionbarSession

    /** Suppresses all Actionbar output for this player until every request is closed. */
    fun suspendActionbar(owner: Plugin, player: Player): ActionbarSuspension

    /** Keeps this foreground visible until replaced or closed. */
    fun showPersistentActionbar(player: Player, message: String): ActionbarSession

    fun setPlayerListHeaderAndFooter(player: Player, header: String, footer: String): TitleManagerSession

    /**
     * Applies a managed Sidebar with the first line at the bottom. Bukkit scoreboards support at most 15 visible lines.
     *
     * @throws IllegalArgumentException when more than 15 lines are provided.
     */
    fun setSidebar(player: Player, title: String, lines: List<String>): TitleManagerSession

    /**
     * Applies a top-to-bottom Sidebar using the configured Sidebar text format and refresh interval.
     * Closing the returned session clears only this layout if it is still active.
     *
     * @throws IllegalArgumentException for invalid formatting or literal text in a score style.
     */
    fun setSidebar(player: Player, sidebar: Sidebar): TitleManagerSession

    /** Deliver a shared Minecraft Definition to one connection on the server thread. */
    fun setSidebar(player: Player, definition: SidebarDefinition, inputs: Placeholders<Player>): SidebarSession
}
