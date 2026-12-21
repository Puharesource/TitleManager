package dev.tarkan.titlemanager.bukkit.listeners

import com.destroystokyo.paper.event.player.PlayerConnectionCloseEvent
import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.context.BuiltInPlaceholders
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.storage.PlayerStorage
import org.bukkit.event.EventPriority
import org.bukkit.event.player.AsyncPlayerPreLoginEvent
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerResourcePackStatusEvent
import org.bukkit.event.server.PluginDisableEvent
import org.koin.java.KoinJavaComponent.inject

class PlayerContextListener(plugin: TitleManagerPlugin, coroutineScopeManager: CoroutineScopeManager) : TitleManagerListener(plugin, coroutineScopeManager) {
    private val playerContextManager: PlayerContextManager by inject(PlayerContextManager::class.java)
    private val playerStorage: PlayerStorage by inject(PlayerStorage::class.java)

    private val builtIns: BuiltInPlaceholders by inject(BuiltInPlaceholders::class.java)

    init {
        registerEventExecutor<AsyncPlayerPreLoginEvent>(priority = EventPriority.HIGHEST) { event ->
            playerStorage.load(event.uniqueId)
        }

        registerEventExecutor<PlayerConnectionCloseEvent> { event ->
            playerStorage.unload(event.playerUniqueId)
        }

        registerEventExecutor<PluginDisableEvent> { event ->
            if (event.plugin !== plugin) {
                plugin.bossBars.release(event.plugin)
                plugin.ownedCountdowns.release(event.plugin)
                playerContextManager.announcer.release(event.plugin)
            }
        }

        // Retire installed foreground sessions at NORMAL before lifting the owner's silence.
        // Otherwise disable would briefly redisplay the outgoing message.
        registerEventExecutor<PluginDisableEvent>(priority = EventPriority.HIGH) { event ->
            if (event.plugin !== plugin) playerContextManager.releaseActionbarSuspensions(event.plugin)
        }

        // Older Bukkit versions either lack the event or cannot identify the reported pack.
        if (runCatching { PlayerResourcePackStatusEvent::class.java.getMethod("getID") }.isSuccess) {
            registerEventExecutor<PlayerResourcePackStatusEvent>(priority = EventPriority.MONITOR) { event ->
                val loaded = when (event.status.name) {
                    "SUCCESSFULLY_LOADED" -> true
                    "DECLINED", "FAILED_DOWNLOAD", "INVALID_URL", "FAILED_RELOAD", "DISCARDED" -> false
                    else -> null
                }
                playerContextManager.getContext(event.player).resourcePackStatus(event.getID().toString(), loaded)
            }
        }

        registerEventExecutor<PlayerChangedWorldEvent>(priority = EventPriority.MONITOR) {
            builtIns.changedWorld(it.player)
        }

        registerEventExecutor<PlayerJoinEvent>(priority = EventPriority.MONITOR) {
            plugin.ownedCountdowns.connectionChanged(it.player.uniqueId, online = true)
            builtIns.rosterChanged()
        }

        // Older versions have no visibility events. Sample canSee only on those versions.
        for (name in listOf("PlayerHideEntityEvent", "PlayerShowEntityEvent")) {
            val type = try {
                Class.forName("org.bukkit.event.player.$name").asSubclass(PlayerEvent::class.java)
            } catch (_: ClassNotFoundException) {
                builtIns.pollVisibility = true
                continue
            }
            plugin.server.pluginManager.registerEvent(
                type,
                this,
                EventPriority.MONITOR,
                { _, event -> builtIns.visibilityChanged((event as PlayerEvent).player) },
                plugin,
            )
        }

        registerEventExecutor<PlayerQuitEvent> { event ->
            builtIns.rosterChanged()
            plugin.ownedCountdowns.connectionChanged(event.player.uniqueId, online = false)
            playerContextManager.removeContext(event.player)
        }
    }
}
