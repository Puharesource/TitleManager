package dev.tarkan.titlemanager.bukkit.listeners

import com.destroystokyo.paper.event.player.PlayerConnectionCloseEvent
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.storage.PlayerStorage
import org.bukkit.event.EventPriority
import org.bukkit.event.player.AsyncPlayerPreLoginEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerResourcePackStatusEvent
import org.bukkit.event.server.PluginDisableEvent
import org.koin.java.KoinJavaComponent.inject

class PlayerContextListener(plugin: TitleManagerPlugin, coroutineScopeManager: CoroutineScopeManager) : TitleManagerListener(plugin, coroutineScopeManager) {
    private val playerContextManager: PlayerContextManager by inject(PlayerContextManager::class.java)
    private val playerStorage: PlayerStorage by inject(PlayerStorage::class.java)

    init {
        registerEventExecutor<AsyncPlayerPreLoginEvent>(priority = EventPriority.HIGHEST) { event ->
            playerStorage.load(event.uniqueId)
        }

        registerEventExecutor<PlayerConnectionCloseEvent> { event ->
            playerStorage.unload(event.playerUniqueId)
        }

        registerEventExecutor<PluginDisableEvent> { event ->
            if (event.plugin !== plugin) {
                plugin.ownedCountdowns.release(event.plugin)
                playerContextManager.announcer.release(event.plugin)
                playerContextManager.releaseActionbarSuspensions(event.plugin)
            }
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

        registerEventExecutor<PlayerQuitEvent> { event ->
            playerContextManager.removeContext(event.player)
        }
    }
}