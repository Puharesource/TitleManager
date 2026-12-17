package dev.tarkan.titlemanager.bukkit.listeners

import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.configuration.BossBarsConfiguration
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

internal class BossBarFeatureListener(
    plugin: TitleManagerPlugin,
    coroutineScopeManager: CoroutineScopeManager,
    contexts: PlayerContextManager,
    config: BossBarsConfiguration
) : TitleManagerListener(plugin, coroutineScopeManager) {
    init {
        registerEventExecutor<PlayerJoinEvent> { event ->
            val context = contexts.getContext(event.player)
            context.setConfigBossBars(config)
            plugin.bossBars.join(context)
        }
        registerEventExecutor<PlayerQuitEvent> { event ->
            plugin.bossBars.leave(event.player.uniqueId)
        }
    }
}
