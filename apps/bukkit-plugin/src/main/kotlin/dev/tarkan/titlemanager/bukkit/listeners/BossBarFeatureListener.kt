package dev.tarkan.titlemanager.bukkit.listeners

import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.storage.PlayerStorage
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

internal class BossBarFeatureListener(
    plugin: TitleManagerPlugin,
    coroutineScopeManager: CoroutineScopeManager,
    contexts: PlayerContextManager,
    storage: PlayerStorage,
) : TitleManagerListener(plugin, coroutineScopeManager) {
    init {
        registerEventExecutor<PlayerJoinEvent> { event ->
            val context = contexts.getContext(event.player)
            if (context.awaitingPreferences) return@registerEventExecutor
            context.optionalBossBarsVisible = storage.get(event.player).isBossBarEnabled
            plugin.bossBars.join(context)
        }
        registerEventExecutor<PlayerChangedWorldEvent> { event ->
            val context = contexts.getContext(event.player)
            if (!context.awaitingPreferences) plugin.bossBars.join(context)
        }
        registerEventExecutor<PlayerQuitEvent> { event ->
            plugin.bossBars.leave(event.player.uniqueId)
        }
    }
}
