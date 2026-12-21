package dev.tarkan.titlemanager.animation

import dev.tarkan.titlemanager.time.TimedItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow

/** Monotonic time in the same units as animation delays. */
fun interface PlaybackClock {
    fun elapsedMilliseconds(): Long
}

/** Immutable deadlines shared by all players using the same positive-duration frames. */
class FrameSchedule<T>(private val frames: List<TimedItem<T>>) {
    private val ends = LongArray(frames.size)
    private val period: Long

    init {
        require(frames.isNotEmpty())
        var time = 0L
        for ((index, frame) in frames.withIndex()) {
            val duration = frame.timing.totalMilliseconds.toLong()
            require(duration > 0L)
            time += duration
            ends[index] = time
        }
        period = time
    }

    private fun index(offset: Long): Int {
        // Find the first frame ending strictly after this offset. The JVM
        // LongArray.binarySearch extension is unavailable in common code.
        var low = 0
        var high = ends.lastIndex
        while (low < high) {
            val middle = low + (high - low) / 2
            if (ends[middle] <= offset) low = middle + 1 else high = middle
        }
        return low
    }

    fun current(elapsed: Long) = frames[index(elapsed % period)]

    fun nextDeadline(elapsed: Long): Long {
        val offset = elapsed % period
        return elapsed - offset + ends[index(offset)]
    }

    fun play(clock: PlaybackClock, repeat: Boolean, start: Long? = null) = playMapped(clock, repeat, start) { frame, _ -> frame }

    internal fun <R> playMapped(
        clock: PlaybackClock,
        repeat: Boolean,
        start: Long? = null,
        resolve: suspend (TimedItem<T>, current: () -> TimedItem<T>?) -> TimedItem<R>?,
    ) = flow {
        val origin = start ?: clock.elapsedMilliseconds()
        fun sample(): TimedItem<T>? {
            val elapsed = clock.elapsedMilliseconds() - origin
            return if (!repeat && elapsed >= period) null else current(elapsed)
        }
        val current = ::sample
        while (true) {
            val frame = sample() ?: break
            emit(resolve(frame, current) ?: break)
            // A suspended collector may already have sampled a later frame.
            val time = clock.elapsedMilliseconds() - origin
            if (!repeat && time >= period) break
            delay(nextDeadline(time) - time)
        }
    }
}
