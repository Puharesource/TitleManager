package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.engine.text.richText
import dev.tarkan.titlemanager.minecraft.hud.title.Title
import dev.tarkan.titlemanager.time.CountdownState
import dev.tarkan.titlemanager.time.CountdownTiming
import dev.tarkan.titlemanager.time.DisconnectPolicy
import dev.tarkan.titlemanager.time.DurationFormatter
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.entity.Player
import org.mockbukkit.mockbukkit.MockBukkit
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class InstalledCountdownTest {
    private fun Trace.wakes(kind: HudOperation.Kind) = operations.filter { it.kind == kind }.map { it.tick }

    @Test
    fun `a second and twenty ticks finish on different server ticks at ten TPS`() {
        val trace = scenario("1.20.4") {
            timing(tps = 10)
            val owner = MockBukkit.createMockPlugin("Arena")
            val timers = TitleManagerServices.requireFor(owner).countdowns
            val elapsed = timers.serverWide("race", TitleManagerDuration.seconds(1))
            val ticks = timers.serverWide("gate", TitleManagerDuration.ticks(20))
            val finished = mutableListOf<String>()
            for (timer in listOf(elapsed, ticks)) {
                timer.onComplete { finished += it.id }
                timer.start()
            }
            advanceTo(5)
            reload(mapOf("advanced.yml" to "usingConfig: false"))
            advanceTo(9)
            assertEquals(emptyList(), finished)
            advanceTo(10)
            assertEquals(listOf("race"), finished)
            assertEquals(TitleManagerDuration.ticks(10), ticks.remaining)
            advanceTo(19)
            assertEquals(CountdownState.RUNNING, ticks.state)
            advanceTo(20)
            assertEquals(listOf("race", "gate"), finished)
            advanceTo(50)
        }
        assertEquals((1L..10L).toList() + 20L, trace.wakes(HudOperation.Kind.COUNTDOWN_PULSE))
        assertEquals(listOf(10L, 20L), trace.wakes(HudOperation.Kind.COUNTDOWN))
    }

    @Test
    fun `a wall clock jump crosses each warning once while an elapsed run keeps its original deadline`() {
        scenario("1.20.4") {
            val owner = MockBukkit.createMockPlugin("Arena")
            val timers = TitleManagerServices.requireFor(owner).countdowns
            val elapsed = timers.serverWide("round", TitleManagerDuration.seconds(10))
            val deadline = timers.serverWide("restart", CountdownTiming.Absolute(10_000, 0))
            val events = mutableListOf<String>()
            for (timer in listOf(deadline, elapsed)) {
                for (second in listOf(8L, 3L)) {
                    timer.onMilestone(TitleManagerDuration.seconds(second)) { events += "${it.id} $second ${it.missed}" }
                }
                timer.onComplete { events += it.id }
                timer.start()
            }
            assertFailsWith<IllegalStateException> { deadline.pause() }
            serverTime(Instant.ofEpochMilli(3_000))
            timing(lagMillis = 7950)
            advanceTo(1)
            timing(lagMillis = 0)
            advanceTo(50)
            assertEquals(
                listOf("restart 8 true", "restart 3 true", "restart", "round 8 true", "round 3 false", "round"),
                events,
            )
        }
    }

    @Test
    fun `personal policies follow the player across connections and release with their owner`() {
        scenario("1.20.4") {
            val owner = MockBukkit.createMockPlugin("Quest")
            val timers = TitleManagerServices.requireFor(owner).countdowns
            val alice = join("Alice")
            val duration = TitleManagerDuration.ticks(20)
            val first = timers.personal(alice, "gate", duration, DisconnectPolicy.PAUSE)
            val online = timers.personal(alice, "online", duration, DisconnectPolicy.CANCEL)
            val persistent = timers.personal(alice, "travel", duration, DisconnectPolicy.CONTINUE)
            val cancelled = mutableListOf<String>()
            online.onCancel { cancelled += it.id }
            listOf(first, online, persistent).forEach { it.start() }
            advanceTo(4)
            val second = timers.personal(join("Bob"), "gate", duration, DisconnectPolicy.PAUSE)
            second.start()
            advanceTo(7)
            disconnect("Alice")
            advanceTo(12)
            assertEquals(CountdownState.PAUSED, first.state)
            assertEquals(TitleManagerDuration.ticks(13), first.remaining)
            assertEquals(listOf("online"), cancelled)
            assertEquals(TitleManagerDuration.ticks(8), persistent.remaining)
            val returned = join("Alice")
            assertEquals(first.playerUniqueId, returned.uniqueId)
            advanceTo(14)
            assertEquals(TitleManagerDuration.ticks(11), first.remaining)
            assertEquals(TitleManagerDuration.ticks(10), second.remaining)
            first.pause()
            disconnect("Alice")
            join("Alice")
            advanceTo(15)
            assertEquals(CountdownState.PAUSED, first.state)
            owner.server.pluginManager.disablePlugin(owner)
            assertTrue(listOf(first, online, persistent, second).all { it.isClosed })
            assertFailsWith<IllegalStateException> { timers.serverWide("gate", duration) }
        }
    }

    @Test
    fun `two HUD viewers share one seconds feed and a late join does not restart it`() {
        val trace = scenario("1.20.4") {
            val owner = MockBukkit.createMockPlugin("Arena")
            val manager = TitleManagerServices.requireFor(owner)
            val timer = manager.countdowns.serverWide("race", TitleManagerDuration.ticks(60))
            timer.start()
            fun watch(player: Player) = timer.observeSeconds { reading ->
                val label = DurationFormatter.SECONDS.formatRemaining(reading.remaining)
                manager.titles.show(player, Title(richText(label), richText(""), 0, 60, 0))
            }
            val first = watch(join("Alice"))
            advanceTo(12)
            assertEquals("3", client("Alice").title)
            val second = watch(join("Bob"))
            advanceTo(18)
            assertEquals("3", client("Bob").title)
            advanceTo(24)
            assertEquals("2", client("Alice").title)
            assertEquals("2", client("Bob").title)
            first.close()
            advanceTo(42)
            assertEquals("1", client("Bob").title)
            advanceTo(63)
            assertEquals("0", client("Bob").title)
            second.close()
            advanceTo(200)
        }
        assertEquals(listOf(20L, 40L, 60L), trace.wakes(HudOperation.Kind.COUNTDOWN))
        assertEquals(listOf(20L, 40L, 60L), trace.wakes(HudOperation.Kind.COUNTDOWN_PULSE))
        val expected = serverScenario("1.20.4") {
            val alice = join("Alice")
            alice.sendTitle("3", "", 0, 60, 0)
            advanceTo(12)
            val bob = join("Bob")
            bob.sendTitle("3", "", 0, 60, 0)
            advanceTo(20)
            alice.sendTitle("2", "", 0, 60, 0)
            bob.sendTitle("2", "", 0, 60, 0)
            advanceTo(40)
            bob.sendTitle("1", "", 0, 60, 0)
            advanceTo(60)
            bob.sendTitle("0", "", 0, 60, 0)
            advanceTo(200)
        }
        trace.assertMatches(expected.copy(adapter = trace.adapter))
        assertEquals(expected.work(), trace.work())
        assertEquals(HudWork(), trace.work(64L..200))
    }

    @Test
    fun `a completion callback can restart without showing an obsolete ending or leaving a stopped task`() {
        val trace = scenario("1.20.4") {
            val owner = MockBukkit.createMockPlugin("Arena")
            val timers = TitleManagerServices.requireFor(owner).countdowns
            val timer = timers.serverWide("round", TitleManagerDuration.ticks(20))
            val visible = mutableListOf<CountdownState>()
            timer.observeSeconds { visible += it.state }
            timer.onComplete { timer.start() }
            timer.start()
            advanceTo(20)
            assertEquals(listOf(CountdownState.IDLE, CountdownState.RUNNING), visible)
            timer.pause()
            advanceTo(40)
            timer.resume()
            timer.cancel()
            timer.reset()
            assertEquals(listOf(CountdownState.PAUSED, CountdownState.RUNNING, CountdownState.CANCELLED, CountdownState.IDLE), visible.takeLast(4))
            advanceTo(90)
        }
        assertEquals(listOf(20L), trace.wakes(HudOperation.Kind.COUNTDOWN_PULSE))
    }

    @Test
    fun `a backwards wall clock correction refreshes the deadline label and rearms a warning`() {
        scenario("1.20.4") {
            val owner = MockBukkit.createMockPlugin("Arena")
            val timers = TitleManagerServices.requireFor(owner).countdowns
            serverTime(Instant.ofEpochMilli(7_000))
            val deadline = timers.serverWide("restart", CountdownTiming.Absolute(10_000, null))
            val labels = mutableListOf<String>()
            var warnings = 0
            deadline.start()
            deadline.observeSeconds { labels += DurationFormatter.SECONDS.formatRemaining(it.remaining) }
            deadline.onMilestone(TitleManagerDuration.seconds(2)) { warnings++ }
            advanceTo(20)
            serverTime(Instant.ofEpochMilli(6_000))
            advanceTo(21)
            assertEquals(listOf("3", "2", "4"), labels)
            advanceTo(60)
            assertEquals(2, warnings)
        }
    }

    @Test
    fun `a legacy host counts ticks once for all running timers and stops when the owner leaves`() {
        val trace = scenario("1.8.8") {
            val owner = MockBukkit.createMockPlugin("Arena")
            val timers = TitleManagerServices.requireFor(owner).countdowns
            repeat(100) { timers.serverWide("round$it", TitleManagerDuration.ticks(100)).start() }
            val short = timers.serverWide("gate", TitleManagerDuration.ticks(8))
            short.start()
            advanceTo(9)
            assertEquals(CountdownState.COMPLETED, short.state)
            owner.server.pluginManager.disablePlugin(owner)
            advanceTo(150)
        }
        assertEquals((1L..9L).toList(), trace.wakes(HudOperation.Kind.COUNTDOWN_PULSE))
        assertEquals(listOf(8L), trace.wakes(HudOperation.Kind.COUNTDOWN))
    }
}
