package dev.tarkan.titlemanager.bukkit.context

import dev.tarkan.titlemanager.bukkit.api.BossBarSession
import dev.tarkan.titlemanager.bukkit.configuration.BossBarsConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.BossBarType
import dev.tarkan.titlemanager.bukkit.diagnostics.BossBarSupport
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitTask
import java.util.UUID

/** Server-run state. All operations run on the Bukkit main thread. */
class BossBarActivations internal constructor(private val plugin: TitleManagerPlugin) {
    private val support by lazy { BossBarSupport(plugin.server) }
    private var config: BossBarsConfiguration? = null
    private lateinit var contexts: PlayerContextManager

    internal sealed interface Audience {
        data object Persistent : Audience
        data object Server : Audience
        data class Personal(val player: UUID) : Audience
        data class Targeted(val players: Set<UUID>) : Audience

        operator fun contains(id: UUID): Boolean = when (this) {
            Persistent, Server -> true
            is Personal -> id == player
            is Targeted -> id in players
        }
    }

    internal data class Key(val id: String, val owner: Plugin, val audience: Audience)
    private val active = mutableMapOf<Key, Activation>()
    private val updating = mutableSetOf<Activation>()
    private var task: BukkitTask? = null

    internal fun configure(config: BossBarsConfiguration?, contexts: PlayerContextManager) {
        this.config = config
        this.contexts = contexts
        for ((key, activation) in active.toMap()) {
            val bar = config?.bars?.get(key.id)
            if (bar == null || !bar.enabled || bar.type != activation.type || activation.remaining?.quantity == 0L) {
                activation.close()
            }
        }
        for ((id, bar) in config?.bars.orEmpty()) {
            if (bar.enabled && bar.type == BossBarType.PERSISTENT) {
                val key = Key(id, plugin, Audience.Persistent)
                if (key !in active) active[key] = Activation(key, bar.type, null)
            }
        }
    }

    fun broadcast(id: String, owner: Plugin = plugin) = activate(Key(id, owner, Audience.Server))

    fun broadcast(id: String, players: Collection<Player>, owner: Plugin = plugin) =
        activate(Key(id, owner, Audience.Targeted(players.mapTo(mutableSetOf()) { it.uniqueId })))

    fun show(id: String, player: Player, owner: Plugin = plugin) =
        activate(Key(id, owner, Audience.Personal(player.uniqueId)))

    private fun activate(key: Key): Activation {
        if (!support.available) throw UnsupportedOperationException(support.diagnostics.render())
        val id = key.id
        val bar = requireNotNull(config?.bars?.get(id)?.takeIf { it.enabled }) { "Unknown or disabled Boss bar '$id'" }
        require(bar.type != BossBarType.PERSISTENT) { "Boss bar '$id' starts automatically" }
        val activation = Activation(key, bar.type, bar.duration)
        active.put(key, activation)?.let { previous ->
            updating.remove(previous)
            activation.adopt(previous)
        }
        val sample = activation.sample()
        for (player in plugin.server.onlinePlayers) {
            if (player.uniqueId in key.audience) activation.attach(contexts.getContext(player), sample)
        }
        activation.schedule()
        return activation
    }

    private fun updateTask() {
        if (updating.isEmpty()) {
            task?.cancel()
            task = null
        } else if (task == null) {
            task = plugin.server.scheduler.runTaskTimer(plugin, Runnable {
                updating.toList().forEach { it.tick() }
            }, 1L, 1L)
        }
    }

    internal fun join(context: PlayerContext) {
        active.values.forEach { it.attach(context) }
    }

    internal fun leave(player: UUID) {
        active.values.forEach { it.detach(player) }
    }

    internal fun shutdown() {
        active.values.toList().forEach { it.close() }
        config = null
    }

    private data class View(val session: BossBarSession, val playback: BossBarPlayback)

    inner class Activation internal constructor(
        private val key: Key,
        internal val type: BossBarType,
        private val duration: TitleManagerDuration?
    ) : AutoCloseable {
        private var ticks = 0L
        private var lastRefresh = 0L
        private val started = plugin.elapsedTimeSource.markNow()
        private val views = mutableMapOf<UUID, View>()
        val isActive get() = active[key] === this
        val remaining get() = when (duration?.clock) {
            null -> null
            TitleManagerDuration.Clock.TICKS -> TitleManagerDuration.ticks((duration.quantity - ticks).coerceAtLeast(0))
            TitleManagerDuration.Clock.ELAPSED -> TitleManagerDuration.milliseconds(
                (duration.quantity - started.elapsedNow().inWholeMilliseconds).coerceAtLeast(0)
            )
        }

        internal fun sample() = BossBarSample(started.elapsedNow().inWholeMilliseconds, ticks,
            duration?.let { 100.0 * checkNotNull(remaining).quantity / it.quantity })

        internal fun schedule() {
            if (duration != null || views.values.any { it.playback.dynamic }) updating.add(this)
            else updating.remove(this)
            updateTask()
        }

        internal fun adopt(previous: Activation) {
            views.putAll(previous.views)
            previous.views.clear()
        }

        internal fun attach(context: PlayerContext, sample: BossBarSample = sample()) {
            if (context.player.uniqueId !in key.audience) return
            if (remaining?.quantity == 0L) return
            val settings = checkNotNull(config)
            val definition = settings.displays.getValue(key.id)
            val playback = BossBarPlayback(context, definition, settings.textFormat)
            val display = playback.render(sample)
            val player = context.player.uniqueId
            val session = views[player]?.session?.also { it.update(display) } ?: context.showBossBar(display)
            views[player] = View(session, playback)
            schedule()
        }

        internal fun detach(player: UUID) {
            if (views.remove(player) != null) schedule()
        }

        internal fun tick() {
            if (!isActive) return
            ticks++
            if (remaining?.quantity == 0L) return close()
            val settings = checkNotNull(config)
            if (views.isEmpty() || !settings.displays.getValue(key.id).dynamic) return
            val sample = sample()
            val interval = settings.updateIntervalMilliseconds
            if (sample.elapsed / interval == lastRefresh / interval) return
            lastRefresh = sample.elapsed
            for (view in views.values) {
                if (view.playback.dynamic) view.session.update(view.playback.render(sample))
            }
        }

        override fun close() {
            if (!active.remove(key, this)) return
            for (view in views.values) view.session.close()
            views.clear()
            updating.remove(this)
            updateTask()
        }
    }
}
