package dev.tarkan.titlemanager.selection

import kotlin.random.Random

enum class SelectionStrategy { SEQUENTIAL, RANDOM, SHUFFLE, WEIGHTED }

/** A complete [value] with a unique, stable [id] and a positive, finite relative [weight]. */
data class SelectionEntry<T>(val id: String, val value: T, val weight: Double = 1.0) {
    init {
        require(weight.isFinite() && weight > 0) { "Weight for '$id' must be positive and finite" }
    }
}

/**
 * Save these fields per player and Welcome context or per Announcement schedule.
 * [previousId] controls repeat avoidance. Sequential selection resumes after [sequenceAfterId]
 * in the current order. Shuffle skips [visitedIds] until the next cycle.
 * Entry values, pending choices and random generator state belong outside this record.
 */
data class SelectionHistory(
    val strategy: SelectionStrategy,
    val previousId: String?,
    val sequenceAfterId: String?,
    val visitedIds: Set<String>
)

enum class SelectionWarning(val message: String) {
    INEFFECTIVE_WEIGHTS("Avoiding repeats forces the two eligible entries to alternate regardless of their weights.")
}

/** Call [commit] to count this choice in the selector's history. Check [warning] for conflicting rules. */
class SelectionChoice<T> internal constructor(
    val id: String,
    val value: T,
    val warning: SelectionWarning?,
    private var confirm: (() -> Unit)?
) {
    /** Count the choice once, immediately for a schedule or on first delivery for a Welcome. */
    fun commit() {
        confirm?.invoke()
        confirm = null
    }

    /** Cancel delivery. Only the first call to [commit] or [discard] takes effect. */
    fun discard() {
        confirm = null
    }
}

/**
 * Chooses one entry at a time. Use one selector per independent history.
 * Sequential selection follows list order and wraps. Random selection gives equal chances,
 * shuffle draws without replacement per cycle, and weighted selection uses relative weights.
 * [avoidRepeats] excludes the last committed identifier before drawing when another entry is eligible.
 */
class TitleManagerSelector<T>(
    private val strategy: SelectionStrategy,
    private val avoidRepeats: Boolean = false,
    private val random: Random = Random.Default
) {
    private var previousId: String? = null
    private var sequenceAfterId: String? = null
    private val visited = mutableSetOf<String>()

    /** Return a detached copy of confirmed progress. */
    fun snapshot() = SelectionHistory(strategy, previousId, sequenceAfterId, visited.toSet())

    /**
     * Replace this selector's history using the complete edited list, including unavailable entries.
     * Deleted identifiers are forgotten and additions start unvisited. Changing strategy resets the
     * sequence and shuffle cycle while retaining the last surviving choice for repeat avoidance.
     * Resolve pending choices before restoring a history.
     */
    fun restore(history: SelectionHistory, entries: List<SelectionEntry<T>>) {
        val ids = identifiers(entries)
        previousId = history.previousId?.takeIf { it in ids }
        sequenceAfterId = history.sequenceAfterId?.takeIf {
            strategy == SelectionStrategy.SEQUENTIAL && history.strategy == strategy && it in ids
        }
        visited.clear()
        if (strategy == SelectionStrategy.SHUFFLE && history.strategy == strategy) {
            history.visitedIds.filterTo(visited) { it in ids }
        }
    }

    private fun identifiers(entries: List<SelectionEntry<T>>): Set<String> {
        val ids = HashSet<String>(entries.size)
        for (entry in entries) {
            require(ids.add(entry.id)) { "Duplicate selection identifier '${entry.id}'" }
        }
        return ids
    }

    /**
     * Pass the complete ordered list with unique identifiers. Use [eligible] to mark temporarily
     * unavailable entries so they may return during this shuffle cycle. A new cycle starts when
     * none of the remaining entries are eligible. If no entry at all is eligible, returns null
     * without consuming randomness or changing history.
     */
    fun select(
        entries: List<SelectionEntry<T>>,
        eligible: (SelectionEntry<T>) -> Boolean = { true }
    ): SelectionChoice<T>? {
        val shuffleIds = identifiers(entries).takeIf { strategy == SelectionStrategy.SHUFFLE }

        var warning: SelectionWarning? = null
        var newCycle = false
        val selected = when (strategy) {
            SelectionStrategy.SEQUENTIAL -> sequential(entries, eligible) ?: return null
            SelectionStrategy.RANDOM, SelectionStrategy.SHUFFLE, SelectionStrategy.WEIGHTED -> {
                val pool = entries.filterTo(mutableListOf(), eligible)
                if (pool.isEmpty()) return null
                if (strategy == SelectionStrategy.WEIGHTED && avoidRepeats &&
                    pool.size == 2 && pool[0].weight != pool[1].weight
                ) {
                    warning = SelectionWarning.INEFFECTIVE_WEIGHTS
                }
                if (strategy == SelectionStrategy.SHUFFLE) {
                    newCycle = pool.none { it.id !in visited }
                    if (!newCycle) pool.removeAll { it.id in visited }
                }
                if (avoidRepeats && pool.size > 1) pool.removeAll { it.id == previousId }
                when {
                    pool.size == 1 -> pool.first()
                    strategy == SelectionStrategy.WEIGHTED -> weighted(pool)
                    else -> pool.random(random)
                }
            }
        }
        return SelectionChoice(selected.id, selected.value, warning) {
            previousId = selected.id
            if (strategy == SelectionStrategy.SEQUENTIAL) sequenceAfterId = selected.id
            if (shuffleIds != null) {
                if (newCycle) visited.clear() else visited.retainAll(shuffleIds)
                visited.add(selected.id)
            }
        }
    }

    private fun sequential(
        entries: List<SelectionEntry<T>>,
        eligible: (SelectionEntry<T>) -> Boolean
    ): SelectionEntry<T>? {
        val next = entries.indexOfFirst { it.id == sequenceAfterId } + 1
        val order = entries.asSequence().drop(next) + entries.asSequence().take(next)
        var repeat: SelectionEntry<T>? = null
        for (entry in order) {
            if (!eligible(entry)) continue
            if (!avoidRepeats || entry.id != previousId) return entry
            repeat = entry
        }
        return repeat
    }

    private fun weighted(pool: List<SelectionEntry<T>>): SelectionEntry<T> {
        // Scale before summing so even two maximum weights keep a finite total.
        val scale = pool.maxOf { it.weight }
        var draw = random.nextDouble() * pool.sumOf { it.weight / scale }
        for (entry in pool) {
            val share = entry.weight / scale
            if (draw < share) return entry
            draw -= share
        }
        return pool.last()
    }
}
