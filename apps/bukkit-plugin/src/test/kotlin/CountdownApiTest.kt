import dev.tarkan.titlemanager.bukkit.api.CountdownAdjustEvent
import dev.tarkan.titlemanager.bukkit.api.CountdownCancelEvent
import dev.tarkan.titlemanager.bukkit.api.CountdownCompleteEvent
import dev.tarkan.titlemanager.bukkit.api.CountdownEvent
import dev.tarkan.titlemanager.bukkit.api.CountdownMilestoneEvent
import dev.tarkan.titlemanager.bukkit.api.CountdownPauseEvent
import dev.tarkan.titlemanager.bukkit.api.CountdownResetEvent
import dev.tarkan.titlemanager.bukkit.api.CountdownResumeEvent
import dev.tarkan.titlemanager.bukkit.api.CountdownStartEvent
import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.time.CountdownState
import dev.tarkan.titlemanager.time.units.ticks
import org.bukkit.event.Cancellable
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class CountdownApiTest {
    private val server = MockBukkit.mock()
    private val plugin = MockBukkit.load(TitleManagerPlugin::class.java)
    private val owner = MockBukkit.createMockPlugin("Quest")
    private val api = TitleManagerServices.requireFor(owner)

    @AfterTest
    fun shutdown() = MockBukkit.unmock()

    @Test
    fun `a plugin controls and reads one tick timeline`() {
        val timer = api.countdowns.serverWide(id = "gate", duration = 10.ticks)
        assertEquals(CountdownState.IDLE, timer.state)
        timer.start()
        assertFailsWith<IllegalStateException> { timer.start() }
        server.scheduler.performTicks(3)
        timer.pause()
        timer.add(2.ticks)
        server.scheduler.performTicks(3)
        assertEquals(CountdownState.PAUSED, timer.state)
        assertEquals(9.ticks, timer.remaining)
        assertEquals(3.ticks, timer.elapsed)
        assertEquals(0.75, timer.progress)
        timer.resume()
        timer.subtract(10.ticks)
        assertEquals(CountdownState.COMPLETED, timer.state)
        timer.restart()
        assertEquals(10.ticks, timer.remaining)
        timer.cancel()
        assertEquals(CountdownState.CANCELLED, timer.state)
        timer.reset()
        assertEquals(CountdownState.IDLE, timer.state)
    }

    @Test
    fun `replacement and disable retire only matching owners and personal timelines survive reload`() {
        val other = MockBukkit.createMockPlugin("Shop")
        val alice = server.addPlayer("Alice").uniqueId
        val bob = server.addPlayer("Bob").uniqueId
        val previous = api.countdowns.serverWide("gate", 8.ticks)
        val quest = api.countdowns.serverWide("gate", 20.ticks)
        val shop = TitleManagerServices.requireFor(other).countdowns.serverWide("gate", 10.ticks)
        val first = api.countdowns.personal(alice, "gate", 30.ticks)
        val second = api.countdowns.personal(bob, "gate", 40.ticks)
        assertSame(other, shop.owner)
        assertNull(quest.playerUniqueId)
        assertEquals(alice, first.playerUniqueId)
        assertTrue(previous.isClosed)
        assertFailsWith<IllegalStateException> { previous.start() }
        previous.close()
        listOf(quest, shop, first, second).forEach { it.start() }
        server.scheduler.performTicks(2)
        plugin.reload()
        server.scheduler.performTicks(2)
        assertEquals(16.ticks, quest.remaining)
        assertEquals(26.ticks, first.remaining)
        assertEquals(36.ticks, second.remaining)
        server.pluginManager.disablePlugin(owner)
        assertTrue(quest.isClosed && first.isClosed && second.isClosed)
        assertFailsWith<IllegalStateException> { quest.pause() }
        assertFailsWith<IllegalStateException> { api.countdowns.serverWide("gate", 8.ticks) }
        assertEquals(6.ticks, shop.remaining)
        server.pluginManager.disablePlugin(plugin)
        assertTrue(shop.isClosed)
    }

    @Test
    fun `another plugin sees committed transitions and cannot veto them`() {
        val viewer = MockBukkit.createMockPlugin("Shop")
        val events = mutableListOf<CountdownEvent>()
        val listener = object : Listener {}
        for (type in listOf(
            CountdownStartEvent::class.java,
            CountdownPauseEvent::class.java,
            CountdownResumeEvent::class.java,
            CountdownAdjustEvent::class.java,
            CountdownCompleteEvent::class.java,
            CountdownCancelEvent::class.java,
            CountdownResetEvent::class.java,
        )) {
            server.pluginManager.registerEvent(type, listener, EventPriority.NORMAL, { _, event ->
                events += event as CountdownEvent
            }, viewer)
        }
        val timer = TitleManagerServices.requireFor(owner).countdowns.serverWide("gate", 4.ticks)
        timer.start()
        timer.pause()
        assertFailsWith<IllegalStateException> { timer.pause() }
        timer.add(2.ticks)
        timer.resume()
        timer.cancel()
        timer.restart()
        server.scheduler.performTicks(4)
        assertEquals(
            listOf(
                "CountdownStartEvent",
                "CountdownPauseEvent",
                "CountdownAdjustEvent",
                "CountdownResumeEvent",
                "CountdownCancelEvent",
                "CountdownResetEvent",
                "CountdownStartEvent",
                "CountdownCompleteEvent",
            ),
            events.map { it.javaClass.simpleName },
        )
        assertTrue(events.all { it.owner === owner && it.id == "gate" && it.playerUniqueId == null })
        assertTrue(events.none { Cancellable::class.java.isInstance(it) })
        assertEquals(6.ticks, events[2].snapshot.remaining)
        assertEquals(CountdownState.CANCELLED, events[4].snapshot.state)
        assertEquals(CountdownState.IDLE, events[5].snapshot.state)
        assertEquals(CountdownState.COMPLETED, events.last().snapshot.state)
    }

    @Test
    fun `failed observers cannot stop other callbacks and retiring handles drops subscriptions`() {
        val viewer = MockBukkit.createMockPlugin("Shop")
        val calls = mutableListOf<String>()
        val stale = api.countdowns.serverWide("gate", 1.ticks)
        stale.onComplete { calls += "stale" }
        stale.start()
        val timer = api.countdowns.serverWide("gate", 2.ticks)
        timer.observe { error("Broken observer") }
        timer.onComplete { calls += "Quest" }
        timer.start()
        val other = TitleManagerServices.requireFor(viewer).countdowns.serverWide("gate", 2.ticks)
        other.onComplete {
            calls += "Shop"
            other.close()
        }
        other.start()
        server.scheduler.performTicks(2)
        assertEquals(listOf("Quest", "Shop"), calls)
        timer.start()
        server.pluginManager.disablePlugin(owner)
        server.scheduler.performTicks(2)
        assertEquals(listOf("Quest", "Shop"), calls)
    }

    @Test
    fun `Bukkit observes automatic configured and ad hoc Countdowns once through reload`() {
        val events = mutableListOf<CountdownEvent>()
        for (type in listOf(CountdownStartEvent::class.java, CountdownMilestoneEvent::class.java, CountdownCompleteEvent::class.java)) {
            server.pluginManager.registerEvent(type, object : Listener {}, EventPriority.NORMAL, { _, event ->
                events += event as CountdownEvent
            }, owner)
        }
        plugin.dataFolder.resolve("countdowns.yml").writeText(
            """
            countdowns:
              race: {duration: 3t, start: automatic}
              home:
                scope: player
                start: automatic
                duration: 5t
                milestones: {1t: {title: Home}}
            """.trimIndent(),
        )
        plugin.reload()
        val alice = server.addPlayer("Alice").apply { isOp = true }
        assertTrue(server.execute("titlemanager", alice, "cd", "start", "gate", "2t").hasSucceeded())
        plugin.reload()
        server.scheduler.performTicks(6)
        assertTrue(events.all { it.owner === plugin })
        assertEquals(listOf("race", "home", "gate"), events.filterIsInstance<CountdownStartEvent>().map { it.id })
        assertEquals(alice.uniqueId, events.filterIsInstance<CountdownMilestoneEvent>().single().playerUniqueId)
        assertEquals(listOf("gate", "race", "home"), events.filterIsInstance<CountdownCompleteEvent>().map { it.id })
    }

    @Test
    fun `a completion listener can start another ad hoc Countdown while the next timer finishes`() {
        val alice = server.addPlayer("Alice").apply { isOp = true }
        fun start(id: String) = server.execute("titlemanager", alice, "cd", "start", id, "1t")
        val completed = mutableListOf<String>()
        server.pluginManager.registerEvent(
            CountdownCompleteEvent::class.java,
            object : Listener {},
            EventPriority.NORMAL,
            { _, event ->
                val id = (event as CountdownCompleteEvent).id
                completed += id
                if (id == "first") start("third")
            },
            owner,
        )
        start("first")
        start("second")
        server.scheduler.performTicks(2)
        assertEquals(listOf("first", "second", "third"), completed)
    }
}
