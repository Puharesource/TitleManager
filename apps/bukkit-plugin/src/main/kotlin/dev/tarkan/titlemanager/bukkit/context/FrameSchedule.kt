package dev.tarkan.titlemanager.bukkit.context

import dev.tarkan.titlemanager.bukkit.integration.ExternalRefresh
import dev.tarkan.titlemanager.time.TimedItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Immutable and shared across sessions. A missed loop takes a single remainder. */
internal class FrameSchedule(private val frames: List<TimedItem<String>>) {
    private val ends = LongArray(frames.size)
    private val period: Long

    init {
        var time = 0L
        for ((index, frame) in frames.withIndex()) {
            time += frame.timing.totalMilliseconds.toLong()
            ends[index] = time
        }
        period = time
    }

    private fun index(offset: Long): Int {
        val result = ends.binarySearch(offset)
        return if (result < 0) result.inv() else result + 1
    }

    inner class Playback(private val now: () -> Long) {
        private val start = now()
        private val delivery = Mutex()
        private fun offset() = (now() - start) % period
        fun current() = frames[index(offset())].item

        suspend fun deliver(action: suspend () -> Unit) = delivery.withLock { action() }

        fun changes() = flow {
            var first = true
            while (true) {
                val time = now()
                val position = (time - start) % period
                val deadline = time + ends[index(position)] - position
                // Preserve the combined animation's 10 ms settling time.
                if (!first) delay(10)
                first = false
                emit(ExternalRefresh.Frame(current()))
                delay(deadline - now())
                // A server handoff is already going to sample the current
                // position. Don't generate additional work while it waits.
                if (delivery.isLocked) delivery.withLock {
                    val resumed = now()
                    val at = (resumed - start) % period
                    delay(ends[index(at)] - at)
                }
            }
        }
    }
}
