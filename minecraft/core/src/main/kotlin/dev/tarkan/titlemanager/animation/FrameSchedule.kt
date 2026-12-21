package dev.tarkan.titlemanager.animation

import dev.tarkan.titlemanager.engine.animation.FrameTimes
import dev.tarkan.titlemanager.time.TimedItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow

/** Monotonic time in the same units as animation delays. */
fun interface PlaybackClock {
    fun elapsedMilliseconds(): Long
}

/** Immutable deadlines shared by all players using the same positive-duration frames. */
class FrameSchedule<T>(private val frames: List<TimedItem<T>>) {
    private val times = FrameTimes(
        LongArray(frames.size) { index ->
            frames[index].timing.totalMilliseconds.toLong().also { require(it > 0) }
        },
    )

    fun current(elapsed: Long) = frames[times.indexAt(elapsed, true)]

    fun nextDeadline(elapsed: Long): Long = elapsed + checkNotNull(times.remainingMillis(elapsed, true))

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
            return if (!repeat && elapsed >= times.periodMillis) null else current(elapsed)
        }
        val current = ::sample
        while (true) {
            val frame = sample() ?: break
            emit(resolve(frame, current) ?: break)
            // A suspended collector may already have sampled a later frame.
            val time = clock.elapsedMilliseconds() - origin
            if (!repeat && time >= times.periodMillis) break
            delay(nextDeadline(time) - time)
        }
    }
}
