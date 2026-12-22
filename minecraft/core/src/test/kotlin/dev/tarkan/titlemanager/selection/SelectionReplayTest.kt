package dev.tarkan.titlemanager.selection

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SelectionReplayTest {
    private data class Greeting(val title: String, val subtitle: String)

    private val entries = listOf(
        SelectionEntry("welcome", Greeting("Hello", "Come in")),
        SelectionEntry("return", Greeting("Hello", "Come in"), weight = 2.5),
        SelectionEntry("event", Greeting("Event", "Starting soon"), weight = 0.5),
    )

    @Test
    fun `interleaved consumers and empty attempts do not change either seeded replay`() {
        for (strategy in SelectionStrategy.entries) {
            fun selector(seed: Long) = TitleManagerSelector<Greeting>(
                strategy = strategy,
                avoidRepeats = true,
                seed = seed,
            )

            val first = selector(42)
            val second = selector(73)
            val firstReplay = selector(42)
            val secondReplay = selector(73)
            val expectedFirst = List(24) { first.draw(it) }
            val expectedSecond = List(48) { second.draw(it) }
            if (strategy != SelectionStrategy.SEQUENTIAL) {
                assertNotEquals(expectedFirst, expectedSecond.take(24), strategy.name)
            }

            repeat(24) { step ->
                assertEquals(expectedSecond[2 * step], secondReplay.draw(2 * step))
                assertNull(firstReplay.select(entries) { false })
                assertEquals(expectedFirst[step], firstReplay.draw(step))
                assertEquals(expectedSecond[2 * step + 1], secondReplay.draw(2 * step + 1))
            }
        }
    }

    @Test
    fun `restoring a seeded history resumes the uninterrupted sequence`() {
        for (strategy in SelectionStrategy.entries) {
            val original = TitleManagerSelector<Greeting>(strategy, seed = 42)
            repeat(8) { original.draw(it) }
            val saved = original.snapshot()

            val resumed = TitleManagerSelector<Greeting>(strategy, seed = 42)
            resumed.restore(saved, entries)
            for (step in 8 until 32) {
                assertEquals(original.draw(step), resumed.draw(step), strategy.name)
            }
        }
    }

    private fun TitleManagerSelector<Greeting>.draw(step: Int): String {
        val choice = assertNotNull(select(entries) { step % 3 != 0 || it.id != "return" })
        assertEquals(entries.single { it.id == choice.id }.value, choice.value)
        if (step % 5 == 0) choice.discard() else choice.commit()
        return choice.id
    }
}
