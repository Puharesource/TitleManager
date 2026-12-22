package dev.tarkan.titlemanager.bukkit.countdown

import dev.tarkan.titlemanager.bukkit.api.CountdownEvent
import dev.tarkan.titlemanager.bukkit.api.CountdownMilestoneEvent
import dev.tarkan.titlemanager.bukkit.api.TitleManagerCountdown
import dev.tarkan.titlemanager.bukkit.configuration.validCountdownId
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.time.CountdownMilestones
import dev.tarkan.titlemanager.time.CountdownSnapshot
import dev.tarkan.titlemanager.time.CountdownState
import dev.tarkan.titlemanager.time.CountdownTiming
import dev.tarkan.titlemanager.time.DisconnectPolicy
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.plugin.Plugin
import java.time.Clock
import java.util.IdentityHashMap
import java.util.UUID
import java.util.function.Consumer
import java.util.logging.Level

/** Plugin lifetime, independent of configured timers and their persistence and reload cycles. */
internal class OwnedCountdowns(private val plugin: TitleManagerPlugin, wallClock: Clock) {
    private data class Key(val id: String, val playerId: UUID?)

    // Connection events reach this registry even when no plugin has created a timer.
    private val scheduler by lazy { CountdownScheduler(plugin, wallClock) }
    private val owners = IdentityHashMap<Plugin, MutableMap<Key, Handle>>()
    private val personal = mutableMapOf<UUID, MutableSet<Handle>>()

    fun create(owner: Plugin, id: String, timing: CountdownTiming, playerId: UUID?, onDisconnect: DisconnectPolicy): TitleManagerCountdown {
        checkMainThread()
        require(owner.isEnabled && owner.server === plugin.server) { "Expected an enabled plugin on this server" }
        require(validCountdownId(id)) { "Invalid Countdown name '$id'" }
        require(timing !is CountdownTiming.Relative || timing.duration.quantity > 0) { "Countdown duration must be positive" }
        require(onDisconnect == DisconnectPolicy.CONTINUE || playerId != null) { "Only personal Countdowns can disconnect" }
        require(onDisconnect != DisconnectPolicy.PAUSE || timing is CountdownTiming.Relative) { "An absolute Countdown cannot pause" }
        val key = Key(id, playerId)
        owners[owner]?.get(key)?.close()
        val handle = Handle(owner, key, timing, onDisconnect)
        if (playerId != null && onDisconnect != DisconnectPolicy.CONTINUE) {
            personal.getOrPut(playerId) { mutableSetOf() }.add(handle)
        }
        owners.getOrPut(owner) { mutableMapOf() }[key] = handle
        return handle
    }

    private fun current(owner: Plugin, countdown: TitleManagerCountdown) = owners[owner]?.get(Key(countdown.id, countdown.playerUniqueId))?.takeIf { it === countdown }

    fun owns(owner: Plugin, countdown: TitleManagerCountdown) = current(owner, countdown) != null

    /** Silent closure, including replacement, still ends displays attached to this exact handle. */
    fun onClose(countdown: TitleManagerCountdown, display: AutoCloseable): AutoCloseable {
        val handle = requireNotNull(current(countdown.owner, countdown)) { "Expected a current Countdown" }
        return handle.onClose(display)
    }

    fun connectionChanged(playerId: UUID, online: Boolean) {
        // Listeners may close or replace another timer during a transition.
        val timers = personal[playerId]?.toList() ?: return
        for (timer in timers) if (!timer.isClosed) timer.connectionChanged(online)
    }

    private fun checkMainThread() {
        check(plugin.server.isPrimaryThread) { "Use Countdowns on the Bukkit main thread" }
    }

    fun release(owner: Plugin) {
        owners[owner]?.values?.toList()?.forEach { it.close() }
    }

    fun shutdown() {
        owners.keys.toList().forEach(::release)
    }

    private class Callback(val threshold: TitleManagerDuration?, val listener: Consumer<CountdownEvent>) {
        var active = true
    }

    private inner class Handle(
        override val owner: Plugin,
        private val key: Key,
        timing: CountdownTiming,
        private val onDisconnect: DisconnectPolicy,
    ) : TitleManagerCountdown {
        override val id get() = key.id
        override val playerUniqueId get() = key.playerId
        override var isClosed = false
            private set
        private val timer = timing.create(scheduler)
            get() {
                checkMainThread()
                check(!isClosed) { "Countdown '$id' is closed" }
                return field
            }

        private val entry = scheduler.Entry(timer) { snapshot() }
        private var callbacks = emptyList<Callback>()
        private var viewers = emptyList<Consumer<CountdownSnapshot>>()
        private var displays = emptyList<AutoCloseable>()

        fun onClose(display: AutoCloseable): AutoCloseable {
            displays += display
            return AutoCloseable { displays -= display }
        }

        private var revision = 0L
        private var lastState: CountdownState? = null
        private var lastSeconds = -1L

        private fun schedule() {
            entry.schedule(if (isClosed) null else timer.nextWakeAt(viewers.isNotEmpty()))
        }

        init {
            timer.observeTransitions { change, reading ->
                if (isClosed) return@observeTransitions
                schedule()
                val transition = ++revision
                val event = change.bukkitEvent(owner, id, playerUniqueId, reading)
                // A Bukkit listener may restart the timer and bind new displays during this event.
                val eligible = callbacks
                plugin.server.pluginManager.callEvent(event)
                for (callback in eligible) {
                    if (isClosed) break
                    if (callback.active) deliver(callback.listener, event)
                }
                // A callback can start a new run before the previous transition returns.
                if (revision == transition) display(reading)
            }
        }

        private fun <T> deliver(listener: Consumer<T>, value: T) {
            try {
                listener.accept(value)
            } catch (failure: Exception) {
                plugin.logger.log(Level.WARNING, "Countdown '$id' callback from ${owner.name} failed", failure)
            }
        }

        private fun display(reading: CountdownSnapshot) {
            if (viewers.isEmpty()) return
            val perSecond = if (reading.remaining.clock == TitleManagerDuration.Clock.TICKS) 20 else 1000
            val amount = reading.remaining.quantity
            val seconds = if (amount == 0L) 0L else (amount - 1) / perSecond + 1
            if (lastState == reading.state && lastSeconds == seconds) return
            lastSeconds = seconds
            lastState = reading.state
            val current = revision
            for (viewer in viewers) {
                if (isClosed || current != revision) break
                deliver(viewer, reading)
            }
        }

        override fun observeSeconds(listener: Consumer<CountdownSnapshot>): AutoCloseable {
            val reading = snapshot()
            val first = viewers.isEmpty()
            val viewer = Consumer<CountdownSnapshot>(listener::accept)
            viewers += viewer
            if (first) {
                lastState = null
                schedule()
                display(reading)
            } else {
                deliver(listener, reading)
            }
            return AutoCloseable {
                checkMainThread()
                if (!isClosed) {
                    viewers -= viewer
                    schedule()
                }
            }
        }

        override fun observe(listener: Consumer<CountdownEvent>) = subscribe(Callback(null, listener))

        override fun onMilestone(threshold: TitleManagerDuration, listener: Consumer<CountdownMilestoneEvent>): AutoCloseable {
            require(threshold.quantity > 0 && threshold.clock == timer.durationClock) {
                "Use a positive Milestone on the Countdown clock"
            }
            return subscribe(
                Callback(threshold) {
                    if (it is CountdownMilestoneEvent && it.threshold == threshold) listener.accept(it)
                },
            )
        }

        private fun subscribe(callback: Callback): AutoCloseable {
            val source = timer
            callbacks += callback
            fun refresh() {
                if (callback.threshold == null) return
                source.milestones = CountdownMilestones(callbacks.mapNotNull { it.threshold })
                schedule()
            }
            refresh()
            return AutoCloseable {
                checkMainThread()
                if (!isClosed) {
                    callback.active = false
                    callbacks -= callback
                    refresh()
                }
            }
        }

        fun connectionChanged(online: Boolean) {
            if (online) timer.reconnect() else timer.disconnect(onDisconnect)
        }

        override fun snapshot() = timer.snapshot().also {
            schedule()
            display(it)
        }
        override fun start() = timer.start()
        override fun restart() = timer.restart()
        override fun pause() = timer.pause()
        override fun resume() = timer.resume()
        override fun add(amount: TitleManagerDuration) = timer.add(amount)
        override fun subtract(amount: TitleManagerDuration) = timer.subtract(amount)
        override fun cancel() = timer.cancel()
        override fun reset() = timer.reset()

        override fun close() {
            checkMainThread()
            if (isClosed) return
            isClosed = true
            callbacks = emptyList()
            viewers = emptyList()
            val timers = owners.getValue(owner)
            timers.remove(key)
            if (timers.isEmpty()) owners.remove(owner)
            key.playerId?.let { player ->
                val indexed = personal[player]
                if (indexed != null && indexed.remove(this) && indexed.isEmpty()) personal.remove(player)
            }
            schedule()
            val closing = displays
            displays = emptyList()
            closing.forEach { it.close() }
        }
    }
}
