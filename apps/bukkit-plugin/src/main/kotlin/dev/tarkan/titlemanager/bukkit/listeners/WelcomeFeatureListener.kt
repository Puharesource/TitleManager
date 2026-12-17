package dev.tarkan.titlemanager.bukkit.listeners

import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.configuration.DisplayMessage
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.configuration.WelcomeCatalog
import dev.tarkan.titlemanager.bukkit.configuration.WelcomeContext
import dev.tarkan.titlemanager.bukkit.context.BossBarActivations.Audience
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.storage.PlayerStorage
import dev.tarkan.titlemanager.selection.TitleManagerSelector
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.entity.Player
import org.bukkit.event.EventPriority
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.scheduler.BukkitTask
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

internal class WelcomeFeatureListener(
    plugin: TitleManagerPlugin,
    scopes: CoroutineScopeManager,
    private val welcomes: WelcomeCatalog,
    private val storage: PlayerStorage,
    private val contexts: PlayerContextManager,
    defaultFormat: TextFormat
) : TitleManagerListener(plugin, scopes) {
    private val format = welcomes.textFormat ?: defaultFormat
    private val pending = mutableMapOf<UUID, BukkitTask>()
    private val warned = welcomes.warnings.toMutableSet()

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

        registerEventExecutor<PlayerQuitEvent> { event ->
            pending.remove(event.player.uniqueId)?.cancel()
        }

        registerEventExecutor<PlayerChangedWorldEvent>(priority = EventPriority.MONITOR) { event ->
            val player = event.player
            pending.remove(player.uniqueId)?.cancel()
            val context = welcomes.worlds[player.world.name]?.onEnter ?: return@registerEventExecutor
            greet(player, context)
        }
    }

    private fun greet(player: Player, context: WelcomeContext) {
        if (!context.enabled) return
        val start = plugin.elapsedTimeSource.markNow()
        val uuid = player.uniqueId
        val seed = plugin.welcomeSeed(uuid, context.path)
        val selector = if (seed == null) TitleManagerSelector<DisplayMessage>(context.selection, context.avoidRepeats)
            else TitleManagerSelector<DisplayMessage>(context.selection, context.avoidRepeats, seed)
        storage.welcomeHistory(uuid, context.path)?.let { selector.restore(it, context.entries) }
        val preferences = storage.get(uuid)
        val canReceiveActionbar = preferences.isWelcomeActionbarEnabled && !contexts.getContext(player).actionbarSuspended
        fun DisplayMessage.eligibleTitle() = preferences.isWelcomeTitleEnabled &&
            (!title.isNullOrBlank() || !subtitle.isNullOrBlank())
        fun DisplayMessage.eligibleActionbar() = actionbar?.takeIf { canReceiveActionbar }
        fun DisplayMessage.eligibleBossBar() = bossBar?.takeIf {
            plugin.bossBars.canWelcome(player, it, preferences.isBossBarEnabled)
        }
        val forced = plugin.welcomeVariant
        val choice = selector.select(context.entries) { entry ->
            if (forced != null && entry.id != forced) return@select false
            if (!context.isEnabled(entry)) return@select false
            val message = entry.value
            message.eligibleTitle() || message.eligibleActionbar() != null || message.eligibleBossBar() != null
        } ?: run {
            if (forced != null) plugin.unavailableWelcomeVariant(forced, context.path)
            return
        }
        // Preferences can narrow a larger pool to a pair. Warn once per configuration.
        choice.warning?.let(context::warning)?.let { if (warned.add(it)) plugin.logger.warning(it) }
        val message = choice.value
        // Animation jobs can deliver on separate threads. Count the first actual send only.
        val confirm = AtomicReference<(() -> Unit)?> {
            choice.commit()
            storage.recordWelcome(uuid, context.path, selector.snapshot())
        }
        fun delivered() {
            confirm.getAndSet(null)?.invoke()
        }
        val world = player.world
        val parts = mutableListOf<Pair<TitleManagerDuration, () -> Unit>>()
        fun after(delay: TitleManagerDuration, send: () -> Unit) {
            parts += delay to send
        }
        // Schedule only eligible parts. A later opt-out can still suppress a pending send.
        if (message.eligibleTitle()) {
            after(message.delay) {
                if (player.isOnline && player.world == world && storage.get(player).isWelcomeTitleEnabled) {
                    contexts.getContext(player).sendTitleAndSubtitle(
                        message.title.orEmpty(), message.subtitle.orEmpty(), message.timings.clientTiming(),
                        exactTiming = true, format = format, delivered = ::delivered
                    )
                }
            }
        }
        message.eligibleActionbar()?.let { bar ->
            after(message.actionbarDelay) {
                if (player.isOnline && player.world == world && storage.get(player).isWelcomeActionbarEnabled) {
                    contexts.getContext(player).sendWelcomeActionbar(bar, welcomes.actionbarTextFormat ?: format, ::delivered)
                }
            }
        }
        message.eligibleBossBar()?.let { bar ->
            after(message.bossBarDelay) {
                if (player.isOnline && player.world == world &&
                    plugin.bossBars.canWelcome(player, bar, storage.get(player).isBossBarEnabled)
                ) {
                    plugin.bossBars.announce(Audience.Personal(uuid), bar, format)?.onWelcomeVisible(::delivered)
                }
            }
        }
        // Run all due parts on the same server tick, in display order.
        var ticks = 0L
        lateinit var task: BukkitTask
        task = plugin.server.scheduler.runTaskTimer(plugin, Runnable {
            ticks++
            val elapsed = start.elapsedNow().inWholeMilliseconds
            parts.removeAll { (delay, send) ->
                val now = if (delay.clock == TitleManagerDuration.Clock.TICKS) ticks else elapsed
                if (now < delay.quantity) return@removeAll false
                send()
                true
            }
            if (parts.isEmpty()) {
                task.cancel()
                pending.remove(uuid, task)
            }
        }, 1L, 1L)
        pending.put(uuid, task)?.cancel()
    }

    override fun close() {
        pending.values.forEach(BukkitTask::cancel)
        pending.clear()
        super.close()
    }
}
