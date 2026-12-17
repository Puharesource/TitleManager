package dev.tarkan.titlemanager.selection

import kotlin.random.Random

enum class SelectionStrategy { SEQUENTIAL, RANDOM, SHUFFLE, WEIGHTED }

/** A complete [value] with a unique, stable [id] and a positive, finite relative [weight]. */
data class SelectionEntry<T>(val id: String, val value: T, val weight: Double = 1.0) {
    init {
        require(weight.isFinite() && weight > 0) { "Weight for '$id' must be positive and finite" }
    }
}

enum class SelectionWarning(val message: String) {
    INEFFECTIVE_WEIGHTS("Avoiding repeats forces the two eligible entries to alternate regardless of their weights.")
}

/** Call [commit] to count this choice in the selector's history. Check [warning] for conflicting rules. */
class SelectionChoice<T> internal constructor(
    val id: String,
    val value: T,
    val warning: SelectionWarning?,
    private val confirm: () -> Unit
) {
    fun commit() = confirm()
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
    private val visited = mutableSetOf<String>()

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
        val ids = HashSet<String>(entries.size)
        for (entry in entries) {
            require(ids.add(entry.id)) { "Duplicate selection identifier '${entry.id}'" }
        }

        var warning: SelectionWarning? = null
        var newCycle = false
        val selected = when (strategy) {
            SelectionStrategy.SEQUENTIAL -> {
                val next = entries.indexOfFirst { it.id == previousId } + 1
                entries.asSequence().drop(next).firstOrNull(eligible)
                    ?: entries.asSequence().take(next).firstOrNull(eligible)
                    ?: return null
            }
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
            if (newCycle) visited.clear()
            if (strategy == SelectionStrategy.SHUFFLE) visited.add(selected.id)
        }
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
