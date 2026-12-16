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

        registerEventExecutor<PlayerChangedWorldEvent>(priority = EventPriority.MONITOR) {
            builtIns.changedWorld(it.player)
        }

        registerEventExecutor<PlayerJoinEvent>(priority = EventPriority.MONITOR) {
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
            plugin.server.pluginManager.registerEvent(type, this, EventPriority.MONITOR,
                { _, event -> builtIns.visibilityChanged((event as PlayerEvent).player) }, plugin)
        }

        registerEventExecutor<PlayerQuitEvent> { event ->
            builtIns.rosterChanged()
            playerContextManager.removeContext(event.player)
        }
    }
}