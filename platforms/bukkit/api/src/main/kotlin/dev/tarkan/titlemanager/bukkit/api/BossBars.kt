package dev.tarkan.titlemanager.bukkit.api

import dev.tarkan.titlemanager.bukkit.api.internal.api
import dev.tarkan.titlemanager.minecraft.platform.Support
import org.bukkit.entity.Player

/**
 * Each activation belongs to your plugin. Reusing an id and audience replaces that activation.
 * A personal bar covers your broadcast with the same id until it ends.
 */
class BossBars internal constructor(private val manager: TitleManager) {
    /** Server capabilities. On older versions, requesting either fog or music enables both. */
    fun support(): Support = manager.api.bossBarSupport(null)

    fun support(player: Player): Support = manager.api.bossBarSupport(player)

    /** Show an independent native bar until closed, disconnect or owner disable. Requires Minecraft 1.9+. */
    fun show(player: Player, display: BossBarDisplay): BossBarSession = manager.trackBar(player, manager.api.showBossBar(player, display))

    /** Use the installed definition from boss-bars.yml. */
    fun show(player: Player, id: String): BossBarHandle = manager.api.showBossBar(manager.owner, player, id)

    fun show(player: Player, id: String, options: BossBarOptions): BossBarHandle = manager.api.showBossBar(manager.owner, player, id, options)

    /** Include late joiners on the original timeline. */
    fun broadcast(id: String): BossBarHandle = manager.api.broadcastBossBar(manager.owner, id)

    fun broadcast(id: String, options: BossBarOptions): BossBarHandle = manager.api.broadcastBossBar(manager.owner, id, options)

    /** Capture player identities now. Reconnecting members remain eligible. */
    fun broadcast(players: Collection<Player>, id: String): BossBarHandle = manager.api.broadcastBossBar(manager.owner, players, id)

    fun broadcast(players: Collection<Player>, id: String, options: BossBarOptions): BossBarHandle = manager.api.broadcastBossBar(manager.owner, players, id, options)

    /**
     * Follow the active Countdown run. Each second, update progress and replace {seconds} in the label.
     * Use a controlled definition and a Countdown belonging to your plugin and this player or the server.
     */
    fun show(player: Player, id: String, options: BossBarOptions, countdown: TitleManagerCountdown): BossBarHandle = manager.api.showBossBar(manager.owner, player, id, options, countdown)

    /** Follow a server-wide Countdown, including late joiners. */
    fun broadcast(id: String, options: BossBarOptions, countdown: TitleManagerCountdown): BossBarHandle = manager.api.broadcastBossBar(manager.owner, id, options, countdown)

    /** Follow a server-wide Countdown for the captured players only. */
    fun broadcast(players: Collection<Player>, id: String, options: BossBarOptions, countdown: TitleManagerCountdown): BossBarHandle = manager.api.broadcastBossBar(manager.owner, players, id, options, countdown)
}
