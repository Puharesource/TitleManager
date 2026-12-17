package dev.tarkan.titlemanager.bukkit.listeners

import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.configuration.BossBarsConfiguration
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import org.bukkit.event.player.PlayerJoinEvent

internal class BossBarFeatureListener(
    plugin: TitleManagerPlugin,
    coroutineScopeManager: CoroutineScopeManager,
    contexts: PlayerContextManager,
    config: BossBarsConfiguration
) : TitleManagerListener(plugin, coroutineScopeManager) {
    init {
        registerEventExecutor<PlayerJoinEvent> { event ->
            contexts.getContext(event.player).setConfigBossBars(config)
        }
    }
}
