package dev.tarkan.titlemanager.time

/** Supply monotonically increasing elapsed milliseconds and ticks, plus Unix time for absolute deadlines. */
interface CountdownClock {
    val elapsedMillis: Long
    val serverTicks: Long
    val epochMillis: Long
}

enum class CountdownState { IDLE, RUNNING, PAUSED, COMPLETED, CANCELLED }

/**
 * One immutable reading. [progress] is the fraction remaining, clamped to 1 before an
 * absolute progress origin. Until that origin, [remaining] can exceed [total].
 */
data class CountdownSnapshot(
    val state: CountdownState,
    val total: TitleManagerDuration,
    val remaining: TitleManagerDuration
) {
    val elapsed = total - minOf(total, remaining)
    val active get() = state == CountdownState.RUNNING || state == CountdownState.PAUSED
    val progress = when {
        remaining.quantity == 0L -> 0.0
        remaining >= total -> 1.0
        else -> remaining.quantity.toDouble() / total.quantity
    }
}

/**
 * One timeline driven by the caller on a single thread. Call [snapshot] to advance time.
 * The first observation or operation that reaches zero calls onComplete synchronously,
 * after publishing the completed state. [cancel] preserves the last reading without completing.
 *
 * [start] rejects a running or paused Countdown. [reset] restores the original settings
 * and returns to idle. [restart] resets and immediately starts a new run.
 * Invalid controls throw [IllegalStateException]. Mixed clocks and out-of-range durations
 * throw [IllegalArgumentException].
 */
class Countdown private constructor(
    private val duration: TitleManagerDuration,
    private val onComplete: () -> Unit,
    private val initialDeadline: Long? = null,
    private val startsAt: Long? = null,
    private val now: () -> Long
) {
    companion object {
        /** Follow the duration's clock. Pauses exclude time until [resume]. */
        fun relative(duration: TitleManagerDuration, clock: CountdownClock, onComplete: () -> Unit = {}) =
            Countdown(duration, onComplete) {
                when (duration.clock) {
                    TitleManagerDuration.Clock.ELAPSED -> clock.elapsedMillis
                    TitleManagerDuration.Clock.TICKS -> clock.serverTicks
                }
            }

        /** Use Unix milliseconds for both instants. Progress defaults to the time of [start]. */
        fun absolute(
            deadlineMillis: Long,
            clock: CountdownClock,
            startsAtMillis: Long? = null,
            onComplete: () -> Unit = {}
        ) = Countdown(TitleManagerDuration.milliseconds(0), onComplete, deadlineMillis, startsAtMillis) {
            clock.epochMillis
        }
    }

    private val initial = CountdownSnapshot(CountdownState.IDLE, duration, duration)
    private var reading = initial
    private var sampledAt = 0L
    private var origin = 0L
    private var deadline = initialDeadline

    fun start() {
        check(!snapshot().active) { "Countdown is already active. Use restart to start over." }
        sampledAt = now()
        origin = startsAt ?: sampledAt
        deadline = initialDeadline
        val next = if (initialDeadline == null) {
            initial.copy(state = CountdownState.RUNNING)
        } else {
            absoluteReading(initialDeadline, sampledAt)
        }
        update(next)
    }

    fun cancel() {
        check(snapshot().active) { "Countdown is not active" }
        reading = reading.copy(state = CountdownState.CANCELLED)
    }

    fun reset() {
        snapshot()
        reading = initial
    }

    fun restart() {
        reset()
        start()
    }

    /** Move the current absolute deadline while keeping the original progress origin. */
    fun setDeadline(deadlineMillis: Long) {
        check(initialDeadline != null) { "Changing the deadline requires an absolute Countdown" }
        val current = now()
        check(snapshotAt(current).active) { "Countdown is not active" }
        val next = absoluteReading(deadlineMillis, current)
        deadline = deadlineMillis
        update(next)
    }

    private fun checkRelative() {
        check(initialDeadline == null) { "This operation requires a relative Countdown" }
    }

    /** Extend an active relative Countdown without changing elapsed time. */
    fun add(amount: TitleManagerDuration) {
        checkRelative()
        check(snapshot().active) { "Countdown is not active" }
        reading = reading.copy(total = reading.total + amount, remaining = reading.remaining + amount)
    }

    /** Remove at most the remaining duration. Reaching zero completes even a paused Countdown. */
    fun subtract(amount: TitleManagerDuration) {
        checkRelative()
        check(snapshot().active) { "Countdown is not active" }
        val removed = minOf(amount, reading.remaining)
        update(reading.copy(total = reading.total - removed, remaining = reading.remaining - removed))
    }

    fun pause() {
        checkRelative()
        check(snapshot().state == CountdownState.RUNNING) { "Countdown is not running" }
        reading = reading.copy(state = CountdownState.PAUSED)
    }

    fun resume() {
        checkRelative()
        check(reading.state == CountdownState.PAUSED) { "Countdown is not paused" }
        sampledAt = now()
        reading = reading.copy(state = CountdownState.RUNNING)
    }

    private fun update(next: CountdownSnapshot) {
        if (next.remaining.quantity == 0L) {
            reading = next.copy(state = CountdownState.COMPLETED)
            onComplete()
        } else {
            reading = next
        }
    }

    private fun absoluteReading(deadline: Long, current: Long): CountdownSnapshot {
        fun untilDeadline(from: Long): TitleManagerDuration {
            val span = if (from >= deadline) 0L else deadline - from
            require(span >= 0L) { "Deadline exceeds the signed 64-bit duration range" }
            return TitleManagerDuration.milliseconds(span)
        }
        val total = untilDeadline(origin)
        val remaining = untilDeadline(current)
        return CountdownSnapshot(CountdownState.RUNNING, total, remaining)
    }

    /** Sample in constant time, reusing the same snapshot until time or the Countdown changes. */
    fun snapshot(): CountdownSnapshot = if (reading.state == CountdownState.RUNNING) snapshotAt(now()) else reading

    private fun snapshotAt(current: Long): CountdownSnapshot {
        if (reading.state != CountdownState.RUNNING || sampledAt == current) return reading
        val end = deadline
        val next = if (end != null) {
            absoluteReading(end, current)
        } else {
            val delta = current - sampledAt
            val advanced = when (duration.clock) {
                TitleManagerDuration.Clock.ELAPSED -> TitleManagerDuration.milliseconds(delta)
                TitleManagerDuration.Clock.TICKS -> TitleManagerDuration.ticks(delta)
            }
            reading.copy(remaining = reading.remaining - minOf(advanced, reading.remaining))
        }
        sampledAt = current
        update(next)
        return reading
    }
}
