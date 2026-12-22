package dev.tarkan.titlemanager.selection

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class TitleManagerSelectorTest {
    private val entries = listOf(
        SelectionEntry("a", "Hello"),
        SelectionEntry("b", "Hello"),
        SelectionEntry("c", "Welcome"),
    )

    @Test
    fun `sequential skips unavailable entries and wraps by identifier even with identical content`() {
        val selector = TitleManagerSelector<String>(SelectionStrategy.SEQUENTIAL)
        assertEquals("a", selector.choose().id)
        assertNull(selector.select(entries) { false })
        assertEquals("c", selector.choose { it.id != "b" }.id)
        assertEquals("a", selector.choose().id)
        val second = selector.choose { it.id != "a" }
        assertEquals("b", second.id)
        assertEquals("Hello", second.value)
    }

    @Test
    fun `random gives each eligible identifier one equal share and removes the last before drawing`() {
        val selector = TitleManagerSelector<String>(
            SelectionStrategy.RANDOM,
            avoidRepeats = true,
            random = Draws(0.1, 0.6, 0.4),
        )
        assertEquals("a", selector.choose().id)
        assertEquals("c", selector.choose().id)
        assertEquals("b", selector.choose { it.id != "a" }.id)
        assertEquals("a", selector.choose().id)
    }

    private class Draws(vararg values: Double) : Random() {
        private val draws = values.iterator()
        override fun nextInt(until: Int): Int = (nextDouble() * until).toInt()
        override fun nextDouble(): Double = draws.nextDouble()
        override fun nextBits(bitCount: Int): Int = error("Expected a bounded index or a fraction")
    }

    @Test
    fun `shuffle visits each entry once and avoids a repeat across cycles`() {
        val selector = TitleManagerSelector<String>(
            SelectionStrategy.SHUFFLE,
            avoidRepeats = true,
            random = Draws(0.4, 0.9, 0.0, 0.0),
        )
        assertEquals(listOf("b", "c", "a", "b", "a", "c"), List(6) { selector.choose().id })
    }

    @Test
    fun `shuffle keeps a temporarily unavailable entry until no remaining entry is eligible`() {
        val selector = TitleManagerSelector<String>(SelectionStrategy.SHUFFLE, random = Draws(0.0, 0.0, 0.0, 0.95))
        assertEquals("a", selector.choose().id)
        assertEquals("c", selector.choose { it.id != "b" }.id)
        assertNull(selector.select(entries) { false })
        assertEquals("b", selector.choose().id)

        assertEquals("a", selector.choose().id)
        assertEquals("c", selector.choose { it.id != "b" }.id)
        assertEquals("a", selector.choose { it.id != "b" }.id)
        assertEquals("c", selector.choose().id)
        assertEquals("b", selector.choose().id)
    }

    @Test
    fun `weighted uses relative decimal weights after excluding the previous identifier`() {
        val selector = TitleManagerSelector<String>(
            SelectionStrategy.WEIGHTED,
            avoidRepeats = true,
            random = Draws(0.25, 0.95, 0.92, 0.30),
        )
        val weighted = listOf(
            SelectionEntry("a", "Hello"),
            SelectionEntry("b", "Hello", weight = 2.5),
            SelectionEntry("c", "Welcome", weight = 0.1),
        )
        val draws = List(4) { assertNotNull(selector.select(weighted)).also { it.commit() }.id }
        assertEquals(listOf("a", "b", "c", "b"), draws)
    }

    @Test
    fun `weights must be positive finite decimals`() {
        for (invalid in listOf(0.0, -0.1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            assertFailsWith<IllegalArgumentException> { SelectionEntry("a", "Hello", invalid) }
        }
    }

    @Test
    fun `equal finite weights keep equal shares at both extremes of the decimal range`() {
        for (weight in listOf(Double.MAX_VALUE, Double.MIN_VALUE)) {
            val selector = TitleManagerSelector<String>(SelectionStrategy.WEIGHTED, random = Draws(0.4, 0.5))
            val pair = entries.take(2).map { it.copy(weight = weight) }
            assertEquals("a", assertNotNull(selector.select(pair)).also { it.commit() }.id)
            assertEquals("b", selector.select(pair)?.id)
        }
    }

    @Test
    fun `unequal weights warn that two eligible entries must alternate when avoiding repeats`() {
        val pair = listOf(SelectionEntry("a", "Hello", 90.0), SelectionEntry("b", "Hello", 10.0))
        val strict = TitleManagerSelector<String>(
            SelectionStrategy.WEIGHTED,
            avoidRepeats = true,
            random = Draws(0.8),
        )
        val draws = List(4) {
            val choice = assertNotNull(strict.select(pair))
            assertEquals(SelectionWarning.INEFFECTIVE_WEIGHTS, choice.warning)
            choice.commit()
            choice.id
        }
        assertEquals(listOf("a", "b", "a", "b"), draws)

        val ordinary = TitleManagerSelector<String>(SelectionStrategy.WEIGHTED, random = Draws(0.899, 0.901))
        val first = assertNotNull(ordinary.select(pair))
        assertNull(first.warning)
        assertEquals("a", first.id)
        first.commit()
        assertEquals("b", ordinary.select(pair)?.id)
    }

    @Test
    fun `empty pools take no turn or randomness and the only eligible entry can repeat`() {
        for (strategy in SelectionStrategy.entries) {
            val selector = TitleManagerSelector<String>(strategy, avoidRepeats = true, random = Draws(0.9))
            assertNull(selector.select(emptyList()))
            assertNull(selector.select(entries) { false })
            repeat(2) { assertEquals("b", selector.choose { it.id == "b" }.id) }
            assertNull(selector.select(entries) { false })
            assertEquals("c", selector.choose().id, strategy.name)
        }
    }

    @Test
    fun `reject ambiguous identifiers before a draw`() {
        val selector = TitleManagerSelector<String>(SelectionStrategy.RANDOM, random = Draws())
        assertFailsWith<IllegalArgumentException> {
            selector.select(listOf(SelectionEntry("a", "One"), SelectionEntry("a", "Two")))
        }
    }

    @Test
    fun `uniform draws divide the range equally among eligible entries`() {
        val selector = TitleManagerSelector<String>(
            SelectionStrategy.RANDOM,
            random = Draws(0.0, 0.499, 0.5, 0.999),
        )
        assertEquals(listOf("a", "a", "c", "c"), List(4) { selector.choose { it.id != "b" }.id })
    }

    @Test
    fun `selection checks eligibility at most once per entry in a large sparse pool`() {
        val pool = List(4096) { SelectionEntry(it.toString(), it) }
        for (strategy in SelectionStrategy.entries) {
            val selector = TitleManagerSelector<Int>(strategy)
            val checked = BooleanArray(pool.size)
            val choice = selector.select(pool) {
                assertFalse(checked[it.value])
                checked[it.value] = true
                it.value == 4095
            }
            assertEquals(4095, choice?.value)
        }
    }

    @Test
    fun `immediate schedule confirmation advances once even if confirmed again after the next turn`() {
        val schedule = TitleManagerSelector<String>(SelectionStrategy.SEQUENTIAL)
        val first = schedule.choose()
        assertEquals("a", first.id)
        assertEquals("b", schedule.choose().id)
        first.commit()
        assertEquals("c", schedule.choose().id)
    }

    @Test
    fun `a cancelled delayed Welcome leaves the next variant pending until first delivery`() {
        val welcome = TitleManagerSelector<String>(SelectionStrategy.SEQUENTIAL)
        val cancelled = assertNotNull(welcome.select(entries))
        cancelled.discard()
        cancelled.commit()
        val delayed = assertNotNull(welcome.select(entries))
        assertEquals("a", delayed.id)
        assertNull(welcome.snapshot().previousId)
        delayed.commit()
        assertEquals("b", welcome.choose().id)
    }

    @Test
    fun `restored schedules follow the surviving identifier in the new order independently`() {
        val schedule = TitleManagerSelector<String>(SelectionStrategy.SEQUENTIAL)
        assertEquals("a", schedule.choose().id)
        val saved = schedule.snapshot()
        assertEquals("b", schedule.choose().id)
        val edited = listOf(entries[1], entries[0].copy(value = "Updated"), entries[2])
        val restored = TitleManagerSelector<String>(SelectionStrategy.SEQUENTIAL)
        restored.restore(saved, edited)
        assertEquals("c", assertNotNull(restored.select(edited)).also { it.commit() }.id)
        assertEquals("c", schedule.choose().id)
        restored.restore(saved, entries.drop(1))
        assertEquals("a", restored.choose().id)
    }

    @Test
    fun `shuffle restores only surviving visits and includes new and returning entries`() {
        val original = TitleManagerSelector<String>(SelectionStrategy.SHUFFLE, random = Draws(0.0, 0.0))
        assertEquals("a", original.choose().id)
        assertEquals("b", original.choose().id)
        val saved = original.snapshot()
        assertEquals("c", original.choose().id)

        val edited = entries.drop(1) + SelectionEntry("d", "New")
        val restored = TitleManagerSelector<String>(SelectionStrategy.SHUFFLE, random = Draws(0.0, 0.0, 0.0))
        restored.restore(saved, edited)
        assertNotNull(restored.select(edited)).discard()
        assertNull(restored.select(edited) { false })
        assertEquals("c", assertNotNull(restored.select(edited)).also { it.commit() }.id)
        val expanded = listOf(entries.first()) + edited
        assertEquals("a", assertNotNull(restored.select(expanded)).also { it.commit() }.id)
        assertEquals("d", restored.select(expanded)?.id)
    }

    @Test
    fun `strategy changes reset progress but preserve the last delivery for repeat avoidance`() {
        val shuffle = TitleManagerSelector<String>(SelectionStrategy.SHUFFLE, random = Draws(0.0, 0.0))
        assertEquals("a", shuffle.choose().id)
        assertEquals("b", shuffle.choose().id)
        val sequence = TitleManagerSelector<String>(SelectionStrategy.SEQUENTIAL)
        sequence.restore(shuffle.snapshot(), entries)
        val restarted = sequence.snapshot()
        assertEquals("a", sequence.choose().id)
        val freshCycle = TitleManagerSelector<String>(SelectionStrategy.SHUFFLE, random = Draws(0.0))
        freshCycle.restore(restarted, entries)
        assertEquals("a", freshCycle.choose().id)

        val strict = TitleManagerSelector<String>(SelectionStrategy.SHUFFLE, avoidRepeats = true, random = Draws(0.5))
        strict.restore(restarted, entries)
        assertEquals("c", strict.choose().id)

        val random = TitleManagerSelector<String>(SelectionStrategy.RANDOM, random = Draws(0.0))
        assertEquals("a", random.choose().id)
        val strictSequence = TitleManagerSelector<String>(SelectionStrategy.SEQUENTIAL, avoidRepeats = true)
        strictSequence.restore(random.snapshot(), entries)
        assertEquals("b", strictSequence.choose().id)
        assertEquals("b", strictSequence.choose { it.id == "b" }.id)
    }

    @Test
    fun `discarding a provisional new shuffle cycle preserves the current cycle and last delivery`() {
        val selector = TitleManagerSelector<String>(SelectionStrategy.SHUFFLE, random = Draws(0.0, 0.0))
        assertEquals("a", selector.choose().id)
        assertEquals("b", selector.choose().id)
        val before = selector.snapshot()
        assertNotNull(selector.select(entries) { it.id == "a" }).discard()
        assertEquals(before, selector.snapshot())
        assertEquals("c", selector.choose().id)
    }

    private fun TitleManagerSelector<String>.choose(eligible: (SelectionEntry<String>) -> Boolean = { true }) = assertNotNull(select(entries, eligible)).also { it.commit() }
}
