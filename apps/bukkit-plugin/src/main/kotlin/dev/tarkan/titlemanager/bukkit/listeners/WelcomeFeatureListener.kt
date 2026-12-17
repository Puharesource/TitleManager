package dev.tarkan.titlemanager.bukkit.listeners

import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.configuration.WelcomeCatalog
import dev.tarkan.titlemanager.bukkit.configuration.WelcomeContext
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.storage.PlayerStorage
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.entity.Player
import org.bukkit.event.EventPriority
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.scheduler.BukkitTask

internal class WelcomeFeatureListener(
    plugin: TitleManagerPlugin,
    scopes: CoroutineScopeManager,
    private val welcomes: WelcomeCatalog,
    private val storage: PlayerStorage,
    private val contexts: PlayerContextManager
) : TitleManagerListener(plugin, scopes) {
    private val pending = mutableSetOf<BukkitTask>()

    init {
        registerEventExecutor<PlayerJoinEvent> { event ->
            val player = event.player
            val context = if (player.hasPlayedBefore()) {
                welcomes.worlds[player.world.name]?.onJoin ?: welcomes.default
            } else {
                welcomes.firstJoin
            }
            greet(player, context)
        }

        registerEventExecutor<PlayerChangedWorldEvent>(priority = EventPriority.MONITOR) { event ->
            val player = event.player
            val context = welcomes.worlds[player.world.name]?.onEnter ?: return@registerEventExecutor
            greet(player, context)
        }
    }

    private fun greet(player: Player, context: WelcomeContext) {
        if (!context.enabled) return
        val message = context.entries.firstOrNull()?.value ?: return
        val world = player.world
        if (message.title != null || message.subtitle != null) {
            after(message.delay) {
                if (player.isOnline && player.world == world && storage.get(player).isWelcomeTitleEnabled) {
                    contexts.getContext(player).sendTitleAndSubtitle(
                        message.title.orEmpty(), message.subtitle.orEmpty(), message.timings.clientTiming(),
                        exactTiming = true, format = welcomes.textFormat
                    )
                }
            }
        }
        message.actionbar?.let { bar ->
            after(message.actionbarDelay) {
                if (player.isOnline && player.world == world && storage.get(player).isWelcomeActionbarEnabled) {
                    contexts.getContext(player).sendWelcomeActionbar(bar, welcomes.textFormat)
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
