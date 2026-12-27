package dev.tarkan.titlemanager.time

import dev.tarkan.titlemanager.time.units.milliseconds
import dev.tarkan.titlemanager.time.units.minutes
import dev.tarkan.titlemanager.time.units.seconds
import dev.tarkan.titlemanager.time.units.ticks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.measureTime

class CountdownTimingTest {
    private val clock = object : CountdownClock {
        override var elapsedMillis = 100L
        override var serverTicks = 200L
        override var epochMillis = 0L
    }

    @Test
    fun `a host can sleep until the next Milestone or displayed second on the original clock`() {
        val timer = Countdown.relative(61.ticks, clock)
        timer.milestones = CountdownMilestones(listOf(55.ticks, 20.ticks))
        assertEquals(null, timer.nextWakeAt(true))
        timer.start()
        assertEquals(201L, timer.nextWakeAt(true))
        assertEquals(206L, timer.nextWakeAt(false))
        clock.serverTicks = 206
        timer.pause()
        assertEquals(null, timer.nextWakeAt(true))
        clock.serverTicks = 300
        timer.resume()
        assertEquals(315L, timer.nextWakeAt(true))
        assertEquals(335L, timer.nextWakeAt(false))
        clock.serverTicks = 351
        timer.snapshot()
        assertEquals(355L, timer.nextWakeAt(false))
        timer.cancel()
        assertEquals(null, timer.nextWakeAt(false))
        val deadline = Countdown.absolute(1750, clock)
        deadline.start()
        assertEquals(750L, deadline.nextWakeAt(true))
        assertEquals(1750L, deadline.nextWakeAt(false))
    }

    @Test
    fun `changing an absolute deadline can rearm warnings and only cancellation sends Cancel`() {
        val timer = Countdown.absolute(10_000, clock)
        val events = mutableListOf<CountdownNotification>()
        timer.milestones = CountdownMilestones(listOf(5.seconds))
        timer.observe { events += it }.use {
            timer.start()
            timer.setDeadline(4_000)
            timer.setDeadline(8_000)
            timer.setDeadline(5_000)
            timer.reset()
            timer.start()
            timer.cancel()
            timer.restart()
        }
        timer.cancel()
        val warning = CountdownNotification.Milestone(5.seconds, missed = false)
        assertEquals(listOf(warning, warning, CountdownNotification.Cancel), events)
    }

    @Test
    fun `paused adjustments rearm only above a warning and completion supersedes it`() {
        val timer = Countdown.relative(8.ticks, clock)
        timer.milestones = CountdownMilestones(listOf(5.ticks))
        val events = mutableListOf<CountdownNotification>()
        timer.observe { events += it }
        timer.start()
        clock.serverTicks += 3
        timer.pause()
        timer.subtract(1.ticks)
        timer.add(1.ticks)
        timer.subtract(1.ticks)
        timer.add(2.ticks)
        timer.subtract(1.ticks)
        timer.add(2.ticks)
        timer.subtract(100.ticks)
        val warning = CountdownNotification.Milestone(5.ticks, missed = false)
        assertEquals(listOf(warning, warning, warning.copy(missed = true), CountdownNotification.Complete), events)
    }

    @Test
    fun `a lag jump reports every crossing in order and marks only obsolete warnings missed`() {
        val timer = Countdown.relative(12.seconds, clock)
        timer.milestones = CountdownMilestones(listOf(5.seconds, 10.seconds))
        val warnings = mutableListOf<Pair<TitleManagerDuration, Boolean>>()
        timer.observe { if (it is CountdownNotification.Milestone) warnings += it.threshold to it.missed }
        timer.start()
        clock.elapsedMillis += 9_000
        repeat(5) { assertEquals(3.seconds, timer.snapshot().remaining) }
        assertEquals(listOf(10.seconds to true, 5.seconds to false), warnings)
    }

    @Test
    fun `restore observes offline expiry silently and the next run completes normally`() {
        var completions = 0
        val saved = List(1024) {
            Countdown.relative(2.seconds, clock).apply { start() }.checkpoint()
        }
        clock.epochMillis += 5000
        val elapsed = measureTime {
            for (record in saved) {
                val timer = Countdown.relative(3.ticks, clock) { completions++ }
                timer.restore(record)
                assertEquals(CountdownState.COMPLETED, timer.snapshot().state)
                assertEquals(0.seconds, timer.snapshot().remaining)
                assertEquals(false, timer.hasEndedFor(1.ticks))
                timer.start()
                clock.serverTicks += 3
                assertEquals(CountdownState.COMPLETED, timer.snapshot().state)
            }
        }
        assertEquals(1024, completions)
        println("Restored and reactivated 1,024 elapsed timers in $elapsed")
    }

    @Test
    fun `a second of lag advances elapsed and tick Countdowns by different fractions`() {
        val elapsed = Countdown.relative(2.seconds, clock)
        val ticks = Countdown.relative(40.ticks, clock)
        assertEquals(CountdownState.IDLE, elapsed.snapshot().state)
        elapsed.start()
        ticks.start()

        clock.elapsedMillis += 1000
        clock.serverTicks += 10
        assertEquals(CountdownState.RUNNING, elapsed.snapshot().state)
        assertEquals(1.seconds, elapsed.snapshot().remaining)
        assertEquals(0.5, elapsed.snapshot().progress)
        assertEquals(10.ticks, ticks.snapshot().elapsed)
        assertEquals(30.ticks, ticks.snapshot().remaining)
        assertEquals(0.75, ticks.snapshot().progress)
    }

    @Test
    fun `a long jump completes once and the next activation starts over`() {
        var completions = 0
        val timer = Countdown.relative(2.seconds, clock) { completions++ }
        timer.start()
        clock.elapsedMillis = Long.MAX_VALUE
        assertEquals(CountdownState.COMPLETED, timer.snapshot().state)
        assertEquals(2.seconds, timer.snapshot().elapsed)
        assertEquals(0.seconds, timer.snapshot().remaining)
        assertEquals(0.0, timer.snapshot().progress)
        assertEquals(1, completions)

        timer.start()
        assertEquals(2.seconds, timer.snapshot().remaining)
    }

    @Test
    fun `pausing freezes time until resume and neither state permits another start`() {
        val timer = Countdown.relative(30.ticks, clock)
        timer.start()
        clock.serverTicks += 9
        assertFailsWith<IllegalStateException> { timer.start() }
        timer.pause()
        assertFailsWith<IllegalStateException> { timer.start() }
        clock.serverTicks += 60
        assertEquals(CountdownState.PAUSED, timer.snapshot().state)
        assertEquals(21.ticks, timer.snapshot().remaining)
        timer.resume()
        clock.serverTicks += 20
        assertEquals(1.ticks, timer.snapshot().remaining)
    }

    @Test
    fun `adding five minutes halfway through changes the denominator and preserves elapsed time`() {
        val timer = Countdown.relative(10.minutes, clock)
        timer.start()
        clock.elapsedMillis += 300_000
        timer.add(5.minutes)
        val extended = timer.snapshot()
        assertEquals(5.minutes, extended.elapsed)
        assertEquals(15.minutes, extended.total)
        assertEquals(10.minutes, extended.remaining)
        assertEquals(0.6666667, extended.progress, 0.000001)

        assertFailsWith<IllegalArgumentException> { timer.add(1.ticks) }
        assertFailsWith<IllegalArgumentException> { timer.add(Long.MAX_VALUE.milliseconds) }
        assertEquals(extended, timer.snapshot())
    }

    @Test
    fun `subtraction while paused can exhaust exactly the remaining time or more`() {
        for (amount in listOf(3.ticks, 100.ticks)) {
            var completions = 0
            val timer = Countdown.relative(10.ticks, clock) { completions++ }
            timer.start()
            clock.serverTicks += 4
            timer.pause()
            timer.subtract(3.ticks)
            assertEquals(7.ticks, timer.snapshot().total)
            assertEquals(3.ticks, timer.snapshot().remaining)
            timer.subtract(amount)
            assertEquals(1, completions)
            assertEquals(CountdownState.COMPLETED, timer.snapshot().state)
            assertEquals(4.ticks, timer.snapshot().total)
            assertEquals(4.ticks, timer.snapshot().elapsed)
            assertEquals(0.ticks, timer.snapshot().remaining)
            assertFailsWith<IllegalStateException> { timer.subtract(1.ticks) }
            assertEquals(1, completions)
        }
    }

    @Test
    fun `cancellation stays inspectable and reset and restart restore the original duration`() {
        var completions = 0
        val timer = Countdown.relative(10.seconds, clock) { completions++ }
        timer.start()
        timer.add(5.seconds)
        clock.elapsedMillis += 1000
        timer.cancel()
        clock.elapsedMillis += 60_000
        assertEquals(CountdownState.CANCELLED, timer.snapshot().state)
        assertEquals(14.seconds, timer.snapshot().remaining)
        assertEquals(0, completions)

        timer.start()
        timer.pause()
        timer.subtract(2.seconds)
        timer.restart()
        assertEquals(CountdownState.RUNNING, timer.snapshot().state)
        assertEquals(10.seconds, timer.snapshot().remaining)
        clock.elapsedMillis += 1000
        timer.reset()
        clock.elapsedMillis += 60_000
        assertEquals(CountdownState.IDLE, timer.snapshot().state)
        assertEquals(10.seconds, timer.snapshot().remaining)
        assertEquals(0.seconds, timer.snapshot().elapsed)
        assertEquals(0, completions)
    }

    @Test
    fun `simultaneous deadlines share wall time even with different progress origins`() {
        val completed = mutableListOf<String>()
        val early = Countdown.absolute(12_000, clock, startsAtMillis = 0) { completed += "early" }
        val late = Countdown.absolute(12_000, clock) { completed += "late" }
        clock.epochMillis = 4_000
        early.start()
        late.start()
        clock.epochMillis = 6_000
        assertEquals(6.seconds, early.snapshot().remaining)
        assertEquals(6.seconds, late.snapshot().remaining)
        assertEquals(6.seconds, early.snapshot().elapsed)
        assertEquals(2.seconds, late.snapshot().elapsed)
        assertEquals(0.5, early.snapshot().progress)
        assertEquals(0.75, late.snapshot().progress)

        clock.epochMillis = 12_000
        assertEquals(CountdownState.COMPLETED, early.snapshot().state)
        assertEquals(CountdownState.COMPLETED, late.snapshot().state)
        clock.epochMillis = 9_000
        assertEquals(0.seconds, early.snapshot().remaining)
        assertEquals(0.seconds, late.snapshot().remaining)
        assertEquals(listOf("early", "late"), completed)
    }

    @Test
    fun `moving the deadline retains the activation origin and can finish immediately`() {
        var completions = 0
        val timer = Countdown.absolute(12_000, clock) { completions++ }
        clock.epochMillis = 2_000
        timer.start()
        clock.epochMillis = 5_000
        timer.setDeadline(14_000)
        assertEquals(9.seconds, timer.snapshot().remaining)
        assertEquals(0.75, timer.snapshot().progress)
        timer.setDeadline(4_000)
        assertEquals(1, completions)
        assertEquals(CountdownState.COMPLETED, timer.snapshot().state)
        timer.restart()
        assertEquals(7.seconds, timer.snapshot().remaining)
        assertEquals(1.0, timer.snapshot().progress)
    }

    @Test
    fun `controls for the wrong clock explain the problem and leave time unchanged`() {
        val timer = Countdown.absolute(12_000, clock)
        timer.start()
        val before = timer.snapshot()
        for (operation in listOf(timer::pause, timer::resume, { timer.add(1.seconds) }, { timer.subtract(1.seconds) })) {
            val failure = assertFailsWith<IllegalStateException> { operation() }
            assertTrue(failure.message.orEmpty().contains("relative"))
        }
        assertEquals(before, timer.snapshot())
        val relative = Countdown.relative(10.seconds, clock)
        relative.start()
        val failure = assertFailsWith<IllegalStateException> { relative.setDeadline(1_000) }
        assertTrue(failure.message.orEmpty().contains("absolute"))
        assertEquals(10.seconds, relative.snapshot().remaining)
    }

    @Test
    fun `wall clock jumps before the progress origin keep the actual deadline`() {
        val timer = Countdown.absolute(8_000, clock, startsAtMillis = 4_000)
        clock.epochMillis = 6_000
        timer.start()
        clock.epochMillis = 3_000
        val beforeOrigin = timer.snapshot()
        assertEquals(5.seconds, beforeOrigin.remaining)
        assertEquals(4.seconds, beforeOrigin.total)
        assertEquals(0.seconds, beforeOrigin.elapsed)
        assertEquals(1.0, beforeOrigin.progress)
        clock.epochMillis = 7_000
        assertEquals(0.25, timer.snapshot().progress)
    }

    @Test
    fun `absolute spans which overflow are rejected without changing the existing deadline`() {
        clock.epochMillis = -1000
        val timer = Countdown.absolute(2000, clock)
        timer.start()
        assertFailsWith<IllegalArgumentException> { timer.setDeadline(Long.MAX_VALUE) }
        assertEquals(3.seconds, timer.snapshot().remaining)
        timer.setDeadline(Long.MIN_VALUE)
        assertEquals(CountdownState.COMPLETED, timer.snapshot().state)
    }

    @Test
    fun `simultaneous deadlines share immutable readings across repeated display polls`() {
        val deadline = 9_007_199_254_740_993L
        var completions = 0
        val timers = List(1024) { Countdown.absolute(deadline, clock) { completions++ } }
        val thresholds = CountdownMilestones((1..100).map { it.seconds })
        var warnings = 0
        var missed = 0
        for (timer in timers) {
            timer.milestones = thresholds
            timer.observe { event ->
                if (event is CountdownNotification.Milestone) {
                    if (event.missed) missed++ else warnings++
                }
            }
            timer.start()
        }
        val elapsed = measureTime {
            clock.epochMillis = deadline - 1
            for (timer in timers) {
                val last = timer.snapshot()
                assertEquals(1.milliseconds, last.remaining)
                repeat(5) { assertSame(last, timer.snapshot()) }
            }
            assertEquals(0, completions)
            clock.epochMillis = deadline
            timers.forEach { it.snapshot() }
            assertEquals(1024, completions)
            assertEquals(1024, warnings)
            assertEquals(101376, missed)
        }
        println("1,024 simultaneous deadlines with 100 Milestones and repeated observations in $elapsed")
    }
}
