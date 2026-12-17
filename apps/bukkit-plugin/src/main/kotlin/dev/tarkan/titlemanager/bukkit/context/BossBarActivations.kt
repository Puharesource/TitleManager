package dev.tarkan.titlemanager.bukkit.context

import dev.tarkan.titlemanager.bukkit.api.BossBarDisplay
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
        data object Server : Audience
        data class Personal(val player: UUID) : Audience
        data class Targeted(val players: Set<UUID>) : Audience

        operator fun contains(id: UUID): Boolean = when (this) {
            Server -> true
            is Personal -> id == player
            is Targeted -> id in players
        }
    }

    internal data class Key(val id: String, val owner: Plugin, val audience: Audience)
    private val active = mutableMapOf<Key, Activation>()
    private val timed = mutableSetOf<Activation>()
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
        val activation = Activation(key, bar.duration)
        active.put(key, activation)?.let { previous ->
            timed.remove(previous)
            activation.adopt(previous)
        }
        for (player in plugin.server.onlinePlayers) {
            if (player.uniqueId in key.audience) activation.attach(contexts.getContext(player))
        }
        if (bar.duration != null) {
            timed.add(activation)
            if (task == null) task = plugin.server.scheduler.runTaskTimer(plugin, Runnable {
                timed.toList().forEach { it.tick() }
            }, 1L, 1L)
        }
        return activation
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

    private data class View(val session: BossBarSession, val display: BossBarDisplay)

    inner class Activation internal constructor(
        private val key: Key,
        private val duration: TitleManagerDuration?
    ) : AutoCloseable {
        internal val type = if (duration == null) BossBarType.CONTROLLED else BossBarType.TIMED
        private var ticks = 0L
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

        private fun progress(left: TitleManagerDuration) = 100.0 * left.quantity / checkNotNull(duration).quantity

        private val countsDown get() = config?.bars?.get(key.id)?.progress == "remaining"

        internal fun adopt(previous: Activation) {
            views.putAll(previous.views)
            previous.views.clear()
        }

        internal fun attach(context: PlayerContext) {
            if (context.player.uniqueId !in key.audience) return
            if (remaining?.quantity == 0L) return
            val settings = checkNotNull(config)
            val definition = settings.displays.getValue(key.id)
            val resolved = context.resolveBossBar(definition, settings.textFormat)
            val display = if (countsDown) resolved.copy(progress = progress(checkNotNull(remaining))) else resolved
            val player = context.player.uniqueId
            val session = views[player]?.session?.also { it.update(display) } ?: context.showBossBar(display)
            views[player] = View(session, display)
        }

        internal fun detach(player: UUID) {
            views.remove(player)
        }

        internal fun tick() {
            if (!isActive) return
            ticks++
            val left = remaining ?: return
            if (left.quantity == 0L) return close()
            if (!countsDown || views.isEmpty()) return
            val progress = progress(left)
            for (view in views.values) view.session.update(view.display.copy(progress = progress))
        }

        override fun close() {
            if (!active.remove(key, this)) return
            for (view in views.values) view.session.close()
            views.clear()
            timed.remove(this)
            if (timed.isEmpty()) {
                task?.cancel()
                task = null
            }
        }
    }
}
