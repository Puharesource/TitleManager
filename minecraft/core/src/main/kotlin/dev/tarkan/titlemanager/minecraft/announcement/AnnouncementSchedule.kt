package dev.tarkan.titlemanager.minecraft.announcement

import dev.tarkan.titlemanager.selection.SelectionChoice
import dev.tarkan.titlemanager.selection.SelectionEntry
import dev.tarkan.titlemanager.selection.SelectionHistory
import dev.tarkan.titlemanager.selection.SelectionStrategy
import dev.tarkan.titlemanager.selection.TitleManagerSelector
import dev.tarkan.titlemanager.time.TitleManagerDuration

/** Supply both monotonically increasing clocks from the same host update. */
class AnnouncementTime(val ticks: Long, val millis: Long) {
    fun read(duration: TitleManagerDuration) = when (duration.clock) {
        TitleManagerDuration.Clock.TICKS -> ticks
        TitleManagerDuration.Clock.ELAPSED -> millis
    }
}

/** Reusable rotation of complete messages. [T] is the host's immutable resolved message. */
class AnnouncementSchedule<T>(
    val interval: TitleManagerDuration,
    val initialDelay: TitleManagerDuration,
    entries: List<SelectionEntry<T>>,
    private val strategy: SelectionStrategy,
    private val avoidRepeats: Boolean,
    private val seed: Long?,
) {
    internal val messages = entries.toList()

    init {
        require(interval.quantity > 0) { "Announcement schedules need a positive interval" }
        require(messages.isNotEmpty()) { "Announcement schedules need messages" }
        val ids = mutableSetOf<String>()
        for (entry in messages) {
            require(entry.id.isNotBlank() && ids.add(entry.id)) { "Expected unique nonblank message IDs, found '${entry.id}'" }
        }
    }

    internal fun selector() = if (seed == null) {
        TitleManagerSelector<T>(strategy, avoidRepeats)
    } else {
        TitleManagerSelector<T>(strategy, avoidRepeats, seed)
    }

    fun start(now: AnnouncementTime) = start(now, null)

    fun start(now: AnnouncementTime, history: SelectionHistory?) = AnnouncementRun(this, now, history)

    /** Carry surviving choices across edits. A changed interval starts a fresh wait. */
    fun continueFrom(previous: AnnouncementRun<T>, now: AnnouncementTime) = start(now, previous.history()).also { it.inherit(previous) }
}

/** A single independent timeline. Check [isDue] before automatic delivery or call [next] directly. */
class AnnouncementRun<T> internal constructor(
    private val plan: AnnouncementSchedule<T>,
    now: AnnouncementTime,
    history: SelectionHistory?,
) {
    private val selector = plan.selector()
    private var wait = plan.initialDelay
    private var started = now

    var isPaused = false
        private set

    init {
        if (history != null) selector.restore(history, plan.messages)
    }

    fun history() = selector.snapshot()

    internal fun inherit(previous: AnnouncementRun<T>) {
        isPaused = previous.isPaused
        if (plan.interval == previous.plan.interval) {
            started = previous.started
            wait = previous.wait
        } else {
            wait = plan.interval
        }
    }

    fun pause(now: AnnouncementTime): Boolean {
        if (isPaused) return false
        wait = remaining(now)
        isPaused = true
        return true
    }

    fun resume(now: AnnouncementTime): Boolean {
        if (!isPaused) return false
        started = now
        isPaused = false
        return true
    }

    fun isDue(now: AnnouncementTime) = !isPaused && now.read(wait) - started.read(wait) >= wait.quantity

    fun remaining(now: AnnouncementTime): TitleManagerDuration {
        if (isPaused) return wait
        val left = (wait.quantity - (now.read(wait) - started.read(wait))).coerceAtLeast(0)
        return when (wait.clock) {
            TitleManagerDuration.Clock.TICKS -> TitleManagerDuration.ticks(left)
            TitleManagerDuration.Clock.ELAPSED -> TitleManagerDuration.milliseconds(left)
        }
    }

    /** Restart the interval now. Commit one choice if anyone is present, even if delivery is delayed. */
    fun next(now: AnnouncementTime, hasAudience: Boolean): SelectionChoice<T>? {
        started = now
        wait = plan.interval
        if (!hasAudience) return null
        return checkNotNull(selector.select(plan.messages)).also { it.commit() }
    }
}
