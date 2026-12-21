package dev.tarkan.titlemanager.minecraft.hud.welcome

import dev.tarkan.titlemanager.selection.SelectionChoice
import dev.tarkan.titlemanager.selection.SelectionEntry
import dev.tarkan.titlemanager.selection.SelectionHistory
import dev.tarkan.titlemanager.selection.SelectionStrategy
import dev.tarkan.titlemanager.selection.TitleManagerSelector
import dev.tarkan.titlemanager.time.TitleManagerDuration

/** Title includes the subtitle. Parts sharing a deadline start in this order. */
enum class WelcomePart { TITLE, ACTIONBAR, BOSS_BAR }

fun interface WelcomeEligibility<T> {
    /** Return the part's delay, or null if absent, disabled or unsupported. Must be stable during selection. */
    fun delay(entry: SelectionEntry<T>, part: WelcomePart): TitleManagerDuration?
}

fun interface WelcomeDelivery<T> {
    /** Check the connection, current preferences and support before displaying this part. */
    fun start(message: T, part: WelcomePart)
}

/** Reusable ordered variants for one Welcome context. Supply immutable message definitions. */
class Welcome<T>(
    entries: List<SelectionEntry<T>>,
    private val strategy: SelectionStrategy,
    private val avoidRepeats: Boolean,
) {
    private val variants = entries.toList()

    /** Supply history for this player and context. Leave seed null except for replayable draws. */
    fun select(history: SelectionHistory?, seed: Long?, eligibility: WelcomeEligibility<T>): WelcomeVisit<T>? {
        val selector = if (seed == null) {
            TitleManagerSelector<T>(strategy, avoidRepeats)
        } else {
            TitleManagerSelector<T>(strategy, avoidRepeats, seed)
        }
        history?.let { selector.restore(it, variants) }
        val choice = selector.select(variants) { entry ->
            WelcomePart.entries.any { eligibility.delay(entry, it) != null }
        } ?: return null
        val selected = variants.first { it.id == choice.id }
        val delays = Array(WelcomePart.entries.size) { eligibility.delay(selected, WelcomePart.entries[it]) }
        return WelcomeVisit(choice, selector, delays)
    }
}

/**
 * One connection's visit. Serialize calls on its owner. Close it on departure.
 * A part may become visible after its start, for example when a higher priority bar ends.
 */
class WelcomeVisit<T> internal constructor(
    private val choice: SelectionChoice<T>,
    private val selector: TitleManagerSelector<T>,
    private val delays: Array<TitleManagerDuration?>,
) : AutoCloseable {
    val id get() = choice.id
    val warning get() = choice.warning
    private var closed = false
    private var started = false
    private var confirmed = false

    override fun close() {
        closed = true
        choice.discard()
    }

    /** Advance both clocks since arrival. Returns true if there are still parts waiting to start. */
    fun advance(ticks: Long, elapsedMillis: Long, delivery: WelcomeDelivery<T>): Boolean {
        var waiting = false
        for (part in WelcomePart.entries) {
            if (closed) return false
            val delay = delays[part.ordinal] ?: continue
            val now = if (delay.clock == TitleManagerDuration.Clock.TICKS) ticks else elapsedMillis
            if (now < delay.quantity) {
                waiting = true
            } else {
                delays[part.ordinal] = null
                started = true
                delivery.start(choice.value, part)
            }
        }
        return waiting && !closed
    }

    /** Call on successful delivery to the current connection. Save the returned history once. */
    fun delivered(): SelectionHistory? {
        if (!started || closed || confirmed) return null
        confirmed = true
        choice.commit()
        return selector.snapshot()
    }
}
