package dev.tarkan.titlemanager.time

/** Supply monotonically increasing elapsed milliseconds and ticks, plus Unix time for absolute deadlines. */
interface CountdownClock {
    val elapsedMillis: Long
    val serverTicks: Long
    val epochMillis: Long
}

sealed interface CountdownTiming {
    fun create(clock: CountdownClock): Countdown

    class Relative(val duration: TitleManagerDuration) : CountdownTiming {
        override fun create(clock: CountdownClock) = Countdown.relative(duration, clock)
    }

    class Absolute(val deadlineMillis: Long, val startsAtMillis: Long?) : CountdownTiming {
        override fun create(clock: CountdownClock) = Countdown.absolute(deadlineMillis, clock, startsAtMillis)
    }
}

enum class DisconnectPolicy { CONTINUE, PAUSE, CANCEL }

enum class CountdownState { IDLE, RUNNING, PAUSED, COMPLETED, CANCELLED }

/**
 * One immutable reading. [progress] is the fraction remaining, clamped to 1 before an
 * absolute progress origin. Until that origin, [remaining] can exceed [total].
 */
data class CountdownSnapshot(
    val state: CountdownState,
    val total: TitleManagerDuration,
    val remaining: TitleManagerDuration,
) {
    val elapsed = total - minOf(total, remaining)
    val active get() = state == CountdownState.RUNNING || state == CountdownState.PAUSED
    val progress = when {
        remaining.quantity == 0L -> 0.0
        remaining >= total -> 1.0
        else -> remaining.quantity.toDouble() / total.quantity
    }
}

sealed interface CountdownTransition {
    data object Start : CountdownTransition
    data object Reset : CountdownTransition
    data object Pause : CountdownTransition
    data object Resume : CountdownTransition
    data object Adjust : CountdownTransition
}

sealed interface CountdownNotification : CountdownTransition {
    data object Complete : CountdownNotification
    data object Cancel : CountdownNotification

    /** A later threshold or completion supersedes a missed warning in this update. */
    data class Milestone(val threshold: TitleManagerDuration, val missed: Boolean) : CountdownNotification
}

/** One sorted threshold list can serve every personal instance of a definition. */
class CountdownMilestones(thresholds: Collection<TitleManagerDuration>) {
    private val ordered = thresholds.distinct().sorted()

    private fun below(remaining: TitleManagerDuration): Int {
        if (ordered.firstOrNull()?.clock != remaining.clock) return -1
        val index = ordered.binarySearch(remaining)
        return (if (index < 0) index.inv() else index) - 1
    }

    internal fun nextThreshold(remaining: TitleManagerDuration) = ordered.getOrNull(below(remaining))?.quantity

    internal fun crossings(before: TitleManagerDuration, after: TitleManagerDuration, publish: (CountdownNotification) -> Unit) {
        // A reload can change the configured clock while an existing run retains its own.
        if (after >= before) return
        // Walk only thresholds in [after, before), newest last.
        var i = below(before)
        while (i >= 0 && ordered[i] >= after) {
            val missed = after.quantity == 0L || (i > 0 && ordered[i - 1] >= after)
            publish(CountdownNotification.Milestone(ordered[i], missed))
            i--
        }
    }
}

/** Store the wall-clock sample and balance together so elapsed deadlines cannot overflow. */
data class CountdownCheckpoint(
    val reading: CountdownSnapshot,
    val savedAtMillis: Long,
    val pausedByDisconnect: Boolean,
    val deadlineMillis: Long?,
    val originMillis: Long?,
)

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
    private var timing: CountdownTiming,
    private val clock: CountdownClock,
    private val onComplete: () -> Unit,
) {
    companion object {
        /** Follow the duration's clock. Pauses exclude time until [resume]. */
        fun relative(duration: TitleManagerDuration, clock: CountdownClock, onComplete: () -> Unit = {}) = Countdown(CountdownTiming.Relative(duration), clock, onComplete)

        /** Use Unix milliseconds for both instants. Progress defaults to the time of [start]. */
        fun absolute(
            deadlineMillis: Long,
            clock: CountdownClock,
            startsAtMillis: Long? = null,
            onComplete: () -> Unit = {},
        ) = Countdown(CountdownTiming.Absolute(deadlineMillis, startsAtMillis), clock, onComplete)
    }

    var milestones: CountdownMilestones? = null
    private var observers = emptyList<(CountdownTransition, CountdownSnapshot) -> Unit>()

    /** Observe future crossings and endings synchronously until the returned subscription closes. */
    fun observe(listener: (CountdownNotification) -> Unit): AutoCloseable = observeTransitions { event, _ ->
        if (event is CountdownNotification) listener(event)
    }

    /** Observe accepted controls, crossings and endings with the reading at the transition. */
    fun observeTransitions(listener: (CountdownTransition, CountdownSnapshot) -> Unit): AutoCloseable {
        observers += listener
        return AutoCloseable { observers -= listener }
    }

    private fun publish(transition: CountdownTransition) {
        val snapshot = reading
        observers.forEach { it(transition, snapshot) }
    }

    val isAbsolute get() = deadline != null
    val durationClock get() = reading.total.clock

    private fun now() = when {
        isAbsolute -> clock.epochMillis
        durationClock == TitleManagerDuration.Clock.TICKS -> clock.serverTicks
        else -> clock.elapsedMillis
    }

    private fun initial(): CountdownSnapshot {
        val duration = (timing as? CountdownTiming.Relative)?.duration ?: TitleManagerDuration.milliseconds(0)
        return CountdownSnapshot(CountdownState.IDLE, duration, duration)
    }

    private var reading = initial()
    private var pausedByDisconnect = false
    private var sampledAt = 0L
    private var endedAtTick = 0L
    private var endedAtMillis = 0L
    private var origin = 0L
    private var deadline = (timing as? CountdownTiming.Absolute)?.deadlineMillis

    fun checkpoint() = CountdownCheckpoint(
        snapshot(),
        clock.epochMillis,
        pausedByDisconnect,
        deadline,
        origin.takeIf { isAbsolute },
    )

    /** Restore silently. Only running elapsed durations spend time while offline. */
    fun restore(saved: CountdownCheckpoint) {
        check(reading.state == CountdownState.IDLE)
        val prior = saved.reading
        if (prior.state == CountdownState.IDLE) return
        val restoredDeadline = saved.deadlineMillis
        if (restoredDeadline == null) {
            require(prior.remaining <= prior.total)
        } else {
            require(prior.total.clock == TitleManagerDuration.Clock.ELAPSED && prior.state != CountdownState.PAUSED)
            origin = requireNotNull(saved.originMillis)
        }
        deadline = restoredDeadline
        reading = prior
        pausedByDisconnect = saved.pausedByDisconnect
        sampledAt = now()
        if (!prior.active) return end(prior)
        if (prior.state == CountdownState.PAUSED) return
        val current = when {
            restoredDeadline != null -> absoluteReading(restoredDeadline, sampledAt)

            durationClock == TitleManagerDuration.Clock.TICKS -> prior

            else -> {
                val offline = (clock.epochMillis - saved.savedAtMillis).coerceIn(0, prior.remaining.quantity)
                prior.copy(remaining = prior.remaining - TitleManagerDuration.milliseconds(offline))
            }
        }
        if (current.remaining.quantity == 0L) {
            end(current.copy(state = CountdownState.COMPLETED))
        } else {
            reading = current
        }
    }

    /** Keep the current run or final reading until the next reset or activation. */
    fun reconfigure(timing: CountdownTiming) {
        this.timing = timing
        if (reading.state == CountdownState.IDLE) initialize()
    }

    fun start() {
        check(!snapshot().active) { "Countdown is already active. Use restart to start over." }
        activate()
    }

    /** Distinguish successive runs even when a restart happens between two display readings. */
    var runNumber = 0L
        private set

    private fun activate() {
        runNumber++
        initialize()
        sampledAt = now()
        origin = (timing as? CountdownTiming.Absolute)?.startsAtMillis ?: sampledAt
        val next = deadline?.let { absoluteReading(it, sampledAt) } ?: reading.copy(state = CountdownState.RUNNING)
        update(next, CountdownTransition.Start)
    }

    fun cancel() {
        check(cancelIfActive()) { "Countdown is not active" }
    }

    private fun cancelIfActive(): Boolean {
        if (!snapshot().active) return false
        end(reading.copy(state = CountdownState.CANCELLED))
        publish(CountdownNotification.Cancel)
        return true
    }

    fun reset() {
        snapshot()
        initialize()
        publish(CountdownTransition.Reset)
    }

    private fun initialize() {
        reading = initial()
        deadline = (timing as? CountdownTiming.Absolute)?.deadlineMillis
        pausedByDisconnect = false
    }

    fun restart() {
        reset()
        activate()
    }

    /** Move the current absolute deadline while keeping the original progress origin. */
    fun setDeadline(deadlineMillis: Long) {
        check(isAbsolute) { "Changing the deadline requires an absolute Countdown" }
        val current = now()
        check(snapshotAt(current).active) { "Countdown is not active" }
        val next = absoluteReading(deadlineMillis, current)
        deadline = deadlineMillis
        update(next, CountdownTransition.Adjust)
    }

    private fun checkRelative() {
        check(!isAbsolute) { "This operation requires a relative Countdown" }
    }

    /** Extend an active relative Countdown without changing elapsed time. */
    fun add(amount: TitleManagerDuration) {
        checkRelative()
        check(snapshot().active) { "Countdown is not active" }
        reading = reading.copy(total = reading.total + amount, remaining = reading.remaining + amount)
        publish(CountdownTransition.Adjust)
    }

    /** Remove at most the remaining duration. Reaching zero completes even a paused Countdown. */
    fun subtract(amount: TitleManagerDuration) {
        checkRelative()
        check(snapshot().active) { "Countdown is not active" }
        val removed = minOf(amount, reading.remaining)
        update(reading.copy(total = reading.total - removed, remaining = reading.remaining - removed), CountdownTransition.Adjust)
    }

    fun pause() {
        check(pauseIfRunning(byDisconnect = false)) { "Countdown is not running" }
    }

    private fun pauseIfRunning(byDisconnect: Boolean): Boolean {
        checkRelative()
        if (snapshot().state != CountdownState.RUNNING) return false
        reading = reading.copy(state = CountdownState.PAUSED)
        pausedByDisconnect = byDisconnect
        publish(CountdownTransition.Pause)
        return true
    }

    /** Apply a personal Countdown's policy at one clock reading, even at the instant of expiry. */
    fun disconnect(policy: DisconnectPolicy) {
        when (policy) {
            DisconnectPolicy.CONTINUE -> Unit
            DisconnectPolicy.PAUSE -> pauseIfRunning(byDisconnect = true)
            DisconnectPolicy.CANCEL -> cancelIfActive()
        }
    }

    /** A manual pause survives reconnect, including a manual pause made while offline. */
    fun reconnect() {
        if (pausedByDisconnect && reading.state == CountdownState.PAUSED) resume()
        pausedByDisconnect = false
    }

    fun resume() {
        checkRelative()
        check(reading.state == CountdownState.PAUSED) { "Countdown is not paused" }
        sampledAt = now()
        reading = reading.copy(state = CountdownState.RUNNING)
        publish(CountdownTransition.Resume)
    }

    private fun end(result: CountdownSnapshot) {
        reading = result
        endedAtTick = clock.serverTicks
        endedAtMillis = clock.elapsedMillis
    }

    /** Retention starts when the end is observed, including cancellation between server ticks. */
    fun hasEndedFor(retention: TitleManagerDuration): Boolean {
        val state = snapshot().state
        if (state != CountdownState.COMPLETED && state != CountdownState.CANCELLED) return false
        val age = when (retention.clock) {
            TitleManagerDuration.Clock.TICKS -> clock.serverTicks - endedAtTick
            TitleManagerDuration.Clock.ELAPSED -> clock.elapsedMillis - endedAtMillis
        }
        return age >= retention.quantity
    }

    private fun update(next: CountdownSnapshot, transition: CountdownTransition? = null) {
        val previous = reading
        if (next.remaining.quantity == 0L) {
            end(next.copy(state = CountdownState.COMPLETED))
        } else {
            reading = next
        }
        if (transition != null) publish(transition)
        if (previous.active && observers.isNotEmpty()) {
            milestones?.crossings(previous.remaining, next.remaining, ::publish)
        }
        if (next.remaining.quantity == 0L) {
            publish(CountdownNotification.Complete)
            onComplete()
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

    /**
     * Next Milestone, completion or optional change of the rounded-up remaining seconds.
     * Returns a reading of the same host clock (ticks, elapsed milliseconds or Unix milliseconds),
     * or null while stopped. Call after [snapshot], controls and subscription changes.
     * This query does not advance the timeline or publish transitions.
     */
    fun nextWakeAt(includeSeconds: Boolean): Long? {
        if (reading.state != CountdownState.RUNNING) return null
        val remaining = reading.remaining
        var delay = remaining.quantity - (milestones?.nextThreshold(remaining) ?: 0L)
        if (includeSeconds) {
            val perSecond = if (durationClock == TitleManagerDuration.Clock.TICKS) 20 else 1000
            delay = minOf(delay, (remaining.quantity - 1) % perSecond + 1)
        }
        return if (sampledAt > Long.MAX_VALUE - delay) Long.MAX_VALUE else sampledAt + delay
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
            val advanced = when (durationClock) {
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
