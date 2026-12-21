package dev.tarkan.titlemanager.bukkit.context

import dev.tarkan.titlemanager.bukkit.announcer.AnnouncerService
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.koin.java.KoinJavaComponent.inject
import java.io.Closeable
import java.util.concurrent.ConcurrentHashMap

class PlayerContextManager : Closeable {
    private val plugin: TitleManagerPlugin by inject(TitleManagerPlugin::class.java)

    internal val announcer: AnnouncerService by inject(AnnouncerService::class.java)
    internal val ownedCountdowns get() = plugin.ownedCountdowns
    internal val bossBars get() = plugin.bossBars

    private val contexts = ConcurrentHashMap<Player, PlayerContext>()
    internal val activeContextCount: Int
        get() = contexts.size

    fun getContext(player: Player): PlayerContext = contexts.getOrPut(player) {
        PlayerContext(player, plugin)
    }

    // Bukkit can compare two visits equal by UUID. Never reuse a replacement for a late clear.
    internal fun current(player: Player) = contexts[player]?.takeIf { it.player === player }

    internal fun releaseActionbarSuspensions(owner: Plugin) {
        contexts.values.forEach { it.releaseActionbarSuspensions(owner) }
    }

    internal fun detachRuntime() {
        contexts.values.forEach(PlayerContext::detachRuntime)
    }

    internal fun adopt(player: Player, previous: PlayerContextManager) {
        val context = previous.contexts.remove(player) ?: return
        context.attachRuntime()
        contexts[player] = context
    }

    fun removeContext(player: Player) {
        contexts.remove(player)?.close()
    }

    override fun close() {
        contexts.values.forEach(PlayerContext::close)
        contexts.clear()
    }
}
