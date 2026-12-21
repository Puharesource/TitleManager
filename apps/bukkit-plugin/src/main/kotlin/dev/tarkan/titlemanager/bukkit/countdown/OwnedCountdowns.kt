package dev.tarkan.titlemanager.bukkit.countdown

import dev.tarkan.titlemanager.bukkit.api.CountdownEvent
import dev.tarkan.titlemanager.bukkit.api.CountdownMilestoneEvent
import dev.tarkan.titlemanager.bukkit.api.TitleManagerCountdown
import dev.tarkan.titlemanager.bukkit.configuration.validCountdownId
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.time.Countdown
import dev.tarkan.titlemanager.time.CountdownMilestones
import dev.tarkan.titlemanager.time.CountdownState
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitTask
import java.time.Clock
import java.util.IdentityHashMap
import java.util.UUID
import java.util.function.Consumer
import java.util.logging.Level

/** Plugin lifetime, independent of configured timers and their persistence and reload cycles. */
internal class OwnedCountdowns(private val plugin: TitleManagerPlugin, wallClock: Clock) {
    private data class Key(val id: String, val playerId: UUID?)

    private val clock = CountdownService.ServerClock(plugin, wallClock)
    private val owners = IdentityHashMap<Plugin, MutableMap<Key, Handle>>()
    private val running = mutableSetOf<Handle>()
    private var ticking: Array<Handle>? = null
    private var task: BukkitTask? = null

    fun create(owner: Plugin, id: String, duration: TitleManagerDuration, playerId: UUID?): TitleManagerCountdown {
        checkMainThread()
        require(owner.isEnabled && owner.server === plugin.server) { "Expected an enabled plugin on this server" }
        require(validCountdownId(id)) { "Invalid Countdown name '$id'" }
        require(duration.quantity > 0) { "Countdown duration must be positive" }
        val key = Key(id, playerId)
        owners[owner]?.get(key)?.close()
        val handle = Handle(owner, key, duration)
        owners.getOrPut(owner) { mutableMapOf() }[key] = handle
        return handle
    }

    private fun track(handle: Handle, active: Boolean) {
        val changed = if (active) running.add(handle) else running.remove(handle)
        if (!changed) return
        ticking = null
        if (running.isEmpty()) {
            task?.cancel()
            task = null
        } else if (task == null) {
            task = plugin.server.scheduler.runTaskTimer(
                plugin,
                Runnable {
                    clock.serverTicks++
                    // Callbacks can replace or close handles. Copy once per membership change.
                    val batch = ticking ?: running.toTypedArray().also { ticking = it }
                    for (timer in batch) if (!timer.isClosed) timer.snapshot()
                },
                1L,
                1L,
            )
        }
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

    private class Callback(val threshold: TitleManagerDuration?, val listener: Consumer<CountdownEvent>)

    private inner class Handle(
        override val owner: Plugin,
        private val key: Key,
        duration: TitleManagerDuration,
    ) : TitleManagerCountdown {
        override val id get() = key.id
        override val playerUniqueId get() = key.playerId
        override var isClosed = false
            private set
        private val timer = Countdown.relative(duration, clock)
            get() {
                checkMainThread()
                check(!isClosed) { "Countdown '$id' is closed" }
                return field
            }

        private var callbacks = emptyList<Callback>()

        init {
            timer.observeTransitions { change, reading ->
                if (isClosed) return@observeTransitions
                track(this, reading.state == CountdownState.RUNNING)
                val event = change.bukkitEvent(owner, id, playerUniqueId, reading)
                plugin.server.pluginManager.callEvent(event)
                for (callback in callbacks) {
                    if (isClosed) break
                    try {
                        callback.listener.accept(event)
                    } catch (failure: Exception) {
                        plugin.logger.log(Level.WARNING, "Countdown '$id' callback from ${owner.name} failed", failure)
                    }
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
                if (callback.threshold != null) source.milestones = CountdownMilestones(callbacks.mapNotNull { it.threshold })
            }
            refresh()
            return AutoCloseable {
                checkMainThread()
                if (!isClosed) {
                    callbacks -= callback
                    refresh()
                }
            }
        }

        override fun snapshot() = timer.snapshot()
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
            val timers = owners.getValue(owner)
            timers.remove(key)
            if (timers.isEmpty()) owners.remove(owner)
            track(this, false)
        }
    }
}
