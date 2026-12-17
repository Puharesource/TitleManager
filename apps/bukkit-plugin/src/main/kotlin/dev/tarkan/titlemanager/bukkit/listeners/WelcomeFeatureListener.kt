package dev.tarkan.titlemanager.bukkit.listeners

import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.configuration.WelcomeCatalog
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.storage.PlayerStorage
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.scheduler.BukkitTask

internal class WelcomeFeatureListener(
    plugin: TitleManagerPlugin,
    scopes: CoroutineScopeManager,
    welcomes: WelcomeCatalog,
    storage: PlayerStorage,
    contexts: PlayerContextManager
) : TitleManagerListener(plugin, scopes) {
    private val pending = mutableSetOf<BukkitTask>()

    init {
        registerEventExecutor<PlayerJoinEvent> { event ->
            val player = event.player
            val context = if (player.hasPlayedBefore()) welcomes.default else welcomes.firstJoin
            if (!context.enabled) return@registerEventExecutor
            val message = context.entries.firstOrNull()?.value ?: return@registerEventExecutor
            if (message.title == null && message.subtitle == null) return@registerEventExecutor
            val world = player.world
            after(message.delay) {
                if (player.isOnline && player.world == world && storage.get(player).isWelcomeTitleEnabled) {
                    contexts.getContext(player).sendTitleAndSubtitle(
                        message.title.orEmpty(), message.subtitle.orEmpty(), message.timings.clientTiming(),
                        exactTiming = true, format = welcomes.textFormat
                    )
                }
            }
        }
    }

    private fun after(delay: TitleManagerDuration, send: () -> Unit) {
        if (delay.quantity == 0L) return send()
        val start = plugin.elapsedTimeSource.markNow()
        var ticks = 0L
        lateinit var task: BukkitTask
        task = plugin.server.scheduler.runTaskTimer(plugin, Runnable {
            val elapsed = when (delay.clock) {
                TitleManagerDuration.Clock.TICKS -> ++ticks
                TitleManagerDuration.Clock.ELAPSED -> start.elapsedNow().inWholeMilliseconds
            }
            if (elapsed >= delay.quantity) {
                task.cancel()
                pending.remove(task)
                send()
            }
        }, 1L, 1L)
        pending += task
    }

    override fun close() {
        pending.forEach(BukkitTask::cancel)
        pending.clear()
        super.close()
    }
}
