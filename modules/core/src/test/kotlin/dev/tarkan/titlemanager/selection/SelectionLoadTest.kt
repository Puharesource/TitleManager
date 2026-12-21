package dev.tarkan.titlemanager.selection

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.measureTime

class SelectionLoadTest {
    @Test
    fun `large draw counters resume directly and repeated edits keep independent histories bounded`() {
        for (size in listOf(8, 1024)) {
            for (strategy in SelectionStrategy.entries) {
                val elapsed = measureTime { replayEditedPools(strategy, size) }
                println("$strategy, $size entries, 3 independent histories, 256 turns each in $elapsed")
            }
        }
    }

    private fun replayEditedPools(strategy: SelectionStrategy, size: Int) {
        val selectors = List(3) { TitleManagerSelector<Int>(strategy, seed = it.toLong()) }
        // Above JavaScript's exact integer range. Restoring by replaying the old draws is infeasible.
        val draws = if (strategy == SelectionStrategy.SEQUENTIAL) 0L else 9_007_199_254_740_993L
        repeat(8) { revision ->
            val pool = List(size) { SelectionEntry("$revision-$it", it, it + 0.5) }
            val ids = pool.mapTo(mutableSetOf()) { it.id }
            if (revision == 0) {
                val saved = SelectionHistory(strategy, null, null, emptySet(), draws)
                for (selector in selectors) selector.restore(saved, pool)
            }
            repeat(32) { turn ->
                for (selector in selectors) {
                    var checks = 0
                    val choice = checkNotNull(
                        selector.select(pool) {
                            checks++
                            true
                        },
                    )
                    assertTrue(checks <= size)
                    choice.commit()
                    if (revision == 0 && turn == 0) {
                        val expected = if (strategy == SelectionStrategy.SEQUENTIAL) 0L else draws + 1
                        assertEquals(expected, selector.snapshot().seededDraws)
                    }
                }
            }
            for (selector in selectors) {
                val history = selector.snapshot()
                assertTrue(history.previousId in ids)
                assertTrue(ids.containsAll(history.visitedIds))
                val visits = if (strategy == SelectionStrategy.SHUFFLE) minOf(size, 32) else 0
                assertEquals(visits, history.visitedIds.size)
            }
        }
    }
}
