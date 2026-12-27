package dev.tarkan.titlemanager.selection

import kotlin.test.Test
import kotlin.test.assertEquals

class SelectionPortabilityTest {
    @Test
    fun `resume a JVM history after editing the pool and changing eligibility`() {
        for (strategy in SelectionStrategy.entries) {
            val (history, expected) = jvmReplays.getValue(strategy)
            assertEquals(history, startRotation(strategy).snapshot(), strategy.name)
            val resumed = rotation(strategy)
            resumed.restore(history, editedEntries)
            assertEquals(expected, continueRotation(resumed), strategy.name)
        }
    }

    @Test
    fun `switching strategy mid-shuffle restarts seeded draws and retains a surviving last choice`() {
        val history = jvmReplays.getValue(SelectionStrategy.SHUFFLE).first
        val switched = rotation(SelectionStrategy.WEIGHTED)
        switched.restore(history, originalEntries)
        assertEquals(SelectionHistory(SelectionStrategy.WEIGHTED, history.previousId, null, emptySet()), switched.snapshot())
        assertEquals(jvmAfterStrategyChange, continueRotation(switched))
    }
}
