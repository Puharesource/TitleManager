package dev.tarkan.titlemanager.bukkit.countdown

import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.time.Countdown
import dev.tarkan.titlemanager.time.CountdownClock
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.scheduler.BukkitTask
import java.time.Clock
import java.util.TreeSet

/** Advances only due timelines on the main thread. The portable Countdown decides when each is due. */
internal class CountdownScheduler(private val plugin: TitleManagerPlugin, wallClock: Clock) : CountdownClock by CountdownService.ServerClock(plugin, wallClock) {
    private val hasTickCounter = runCatching { plugin.serverApi.loadClass("org.bukkit.Server").getMethod("getCurrentTick") }.isSuccess
    private var previous = 0
    private var tickCount = 0L

    override val serverTicks: Long
        get() {
            if (hasTickCounter) {
                // Paper exposes a wrapping Int. Accumulate unsigned differences while timers are active.
                val current = plugin.server.currentTick
                tickCount += (current - previous).toUInt().toLong()
                previous = current
            }
            return tickCount
        }

    private fun pulse() {
        if (!hasTickCounter) tickCount++
    }

    private var sequence = 0L
    private val ticks = DueTimers()
    private val elapsedTimers = DueTimers()
    private val deadlines = DueTimers()
    private var task: BukkitTask? = null

    inner class Entry(timer: Countdown, val wake: () -> Unit) {
        val sequence = this@CountdownScheduler.sequence++
        var due = 0L
            private set
        private val queue = when {
            timer.isAbsolute -> deadlines
            timer.durationClock == TitleManagerDuration.Clock.TICKS -> ticks
            else -> elapsedTimers
        }
        private var scheduled = false

        fun schedule(next: Long?) {
            if (scheduled && due == next) return
            if (scheduled) queue.remove(this)
            scheduled = next != null
            if (next != null) {
                due = next
                if (queue === deadlines && queue.isEmpty()) lastEpoch = epochMillis
                queue.add(this)
            }
            updateTask()
        }
    }

    // One entry per running timeline. Controls, replacements and callbacks can move or remove any entry.
    private inner class DueTimers : TreeSet<Entry>(compareBy<Entry> { it.due }.thenBy { it.sequence }) {
        fun advance(now: Long) {
            while (isNotEmpty()) {
                val handle = first()
                if (handle.due > now) break
                plugin.hudObserver?.countdownWake()
                handle.wake()
                if (this === deadlines && epochMillis < now) break
            }
        }
    }

    private var lastEpoch = Long.MIN_VALUE

    private fun advanceDeadlines() {
        val now = epochMillis
        if (now < lastEpoch) {
            // Moving away from the deadline can rearm warnings and increase the displayed seconds.
            for (handle in deadlines.toList()) {
                if (!deadlines.contains(handle)) continue
                plugin.hudObserver?.countdownWake()
                handle.wake()
            }
        } else {
            deadlines.advance(now)
        }
        lastEpoch = now
    }

    private var advancing = false
    private var scheduledTick: Long? = null

    private fun updateTask() {
        if (advancing) return
        val active = ticks.isNotEmpty() || elapsedTimers.isNotEmpty() || deadlines.isNotEmpty()
        // A stall can cross any elapsed or absolute deadline. Inspect those queues on the very next tick.
        val next = if (active && hasTickCounter && elapsedTimers.isEmpty() && deadlines.isEmpty()) ticks.first().due else null
        if (active && task != null && scheduledTick == next) return
        task?.cancel()
        scheduledTick = next
        val scheduler = plugin.server.scheduler
        task = when {
            !active -> null

            next == null -> scheduler.runTaskTimer(plugin, Runnable(::advance), 1L, 1L)

            else -> {
                val delay = (next - serverTicks).coerceIn(1, Int.MAX_VALUE.toLong())
                scheduler.runTaskLater(
                    plugin,
                    Runnable {
                        task = null
                        advance()
                    },
                    delay,
                )
            }
        }
    }

    private fun advance() {
        plugin.hudObserver?.countdownPulse()
        pulse()
        advancing = true
        try {
            if (deadlines.isNotEmpty()) advanceDeadlines()
            if (elapsedTimers.isNotEmpty()) elapsedTimers.advance(elapsedMillis)
            if (ticks.isNotEmpty()) ticks.advance(serverTicks)
        } finally {
            advancing = false
            updateTask()
        }
    }
}
