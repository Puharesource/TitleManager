@file:OptIn(dev.tarkan.titlemanager.ExperimentalTitleManagerApi::class)

package dev.tarkan.titlemanager.minecraft.platform

import dev.tarkan.titlemanager.engine.text.richText
import dev.tarkan.titlemanager.minecraft.hud.title.ActiveTitle
import dev.tarkan.titlemanager.minecraft.hud.title.Title
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RoutingTest {
    private val host = RegionHost()
    private val alex = PlayerConnection("alex", "first")
    private val queue = host.connect(alex, "east")

    @Test
    fun earlyReleaseAndFailedCleanupStillRetireEveryRegistrationOnce() {
        val owner = DisplayOwner()
        val released = mutableListOf<String>()
        val first = owner.own(AutoCloseable { released += "first" })
        owner.own(AutoCloseable { released += "second" })
        owner.own(AutoCloseable { error("failed") })
        owner.own(AutoCloseable { released += "last" })
        first.close()
        first.close()
        assertFailsWith<IllegalStateException> { owner.close() }
        owner.close()
        assertEquals(listOf("first", "last", "second"), released)
    }

    @Test
    fun retiringOneOwnerCancelsItsWorkAndLeavesTheReplacementAndQueueUsable() {
        val quest = DisplayOwner()
        val combat = DisplayOwner()
        val old = queue.replace(Capabilities.titles)
        quest.own(old)
        old.submit { host.platform.titles.show(it, Title(richText("Quest")), 0) }
        quest.own(host.schedule(null, 10) { error("Retired owner's timer") })
        val current = queue.replace(Capabilities.titles)
        combat.own(current)
        current.submit { host.platform.titles.show(it, Title(richText("Combat")), 0) }
        quest.close()
        quest.close()
        assertEquals(1, host.jobs.size)
        host.run(alex)
        assertEquals(listOf("east alex Combat"), host.writes)
        assertFailsWith<IllegalStateException> { quest.own(host.schedule(null, 10) {}) }
        assertEquals(0, host.jobs.size)
        combat.close()
        assertEquals(Submission.STALE, current.submit { error("Closed session") })
        assertEquals(Submission.ACCEPTED, queue.submit { host.platform.titles.clear(it) })
    }

    @Test
    fun deferredFollowUpYieldsUntilTheHostChoosesItsNextOwner() {
        val titles = host.platform.titles
        queue.submit { player ->
            titles.show(player, Title(richText("Quest")), 0)
            queue.submit { titles.clear(it) }
        }
        host.run(alex)
        assertEquals(listOf("east alex Quest"), host.writes)
        host.region[alex] = "west"
        host.run(alex)
        assertEquals(listOf("east alex Quest", "west alex clear"), host.writes)
    }

    @Test
    fun failedInlineDeliveryDoesNotStrandAnAcceptedFollowUp() {
        val inline = Scheduler { _, _, task ->
            task.run()
            AutoCloseable {}
        }
        val direct = PlayerQueue(alex, inline, 1)
        var delivered = false
        val failure = assertFailsWith<IllegalStateException> {
            direct.submit {
                assertEquals(Submission.ACCEPTED, direct.submit { delivered = true })
                error("failed delivery")
            }
        }
        assertEquals("failed delivery", failure.message)
        assertEquals(true, delivered)
    }

    @Test
    fun reentrantInlineRequestsReturnToTheHostBetweenTurns() {
        var insideOwner = false
        var turns = 0
        val inline = Scheduler { player, _, task ->
            assertEquals(alex, player)
            check(!insideOwner) { "Nested scheduler callback" }
            insideOwner = true
            turns++
            task.run()
            insideOwner = false
            AutoCloseable {}
        }
        val direct = PlayerQueue(alex, inline, 1)
        var delivered = 0
        val chain = object : PlayerTask {
            override fun run(player: PlayerConnection) {
                check(insideOwner)
                if (++delivered < 4096) assertEquals(Submission.ACCEPTED, direct.submit(this))
            }
        }
        direct.submit(chain)
        assertEquals(4096, delivered)
        assertEquals(4096, turns)
    }

    @Test
    fun schedulerFailurePropagatesAndRetiresTheQueue() {
        val rejected = PlayerQueue(alex, { _, _, _ -> error("retired") }, 4)
        assertFailsWith<IllegalStateException> { rejected.submit { error("unexpected delivery") } }
        assertEquals(Submission.STALE, rejected.submit { error("unreachable") })
    }

    @Test
    fun inlineSchedulingCannotLoseTheNextRequest() {
        val inline = Scheduler { _, _, task ->
            task.run()
            AutoCloseable {}
        }
        val direct = PlayerQueue(alex, inline, 1)
        val received = mutableListOf<String>()
        direct.submit { received.add("first") }
        direct.submit { received.add("second") }
        assertEquals(listOf("first", "second"), received)
    }

    @Test
    fun onlyTheHostChoosesWhereWorldGlobalAndBackgroundWorkRuns() {
        val contexts = mutableListOf<String>()
        host.platform.request(Capabilities.worldExecution, null) { worlds ->
            worlds.execute("spawn") { contexts.add(checkNotNull(host.context)) }
        }
        host.platform.request(Capabilities.scheduling, null) { global ->
            global.schedule(null, 0) { contexts.add(checkNotNull(host.context)) }
        }
        host.platform.request(Capabilities.backgroundExecution, null) { worker ->
            worker.execute { contexts.add(checkNotNull(host.context)) }
        }
        host.run(null)
        assertEquals(listOf("world/spawn", "background", "global"), contexts)
    }

    @Test
    fun stallSamplesOnlyCurrentFrameAndRetainsEveryAcceptedTransitionInOrder() {
        var tick = 0
        val received = mutableListOf<String>()
        val display = queue.replace(Capabilities.titles)
        queue.submit { received.add("announcement") }
        repeat(4096) { index ->
            assertEquals(Submission.ACCEPTED, display.frame { received.add("frame $tick from $index") })
        }
        queue.submit { received.add("command") }
        display.submit { received.add("refresh") }
        assertEquals(Submission.FULL, display.end { received.add("lost") })
        assertEquals(Submission.FULL, queue.submit { received.add("lost") })
        assertEquals(1, host.jobs.size)
        tick = 64
        host.run(alex)
        assertEquals(Submission.ACCEPTED, display.end { received.add("clear") })
        host.run(alex)
        assertEquals(listOf("announcement", "frame 64 from 4095", "command", "refresh", "clear"), received)
        assertEquals(0, host.jobs.size)
    }

    @Test
    fun replacingOneSlotInvalidatesPendingWritesAndLateClosures() {
        val titles = host.platform.titles
        val old = queue.replace(Capabilities.titles)
        old.submit { titles.show(it, Title(richText("Late")), 1) }
        old.end { titles.clear(it) }
        val fresh = queue.replace(Capabilities.titles)
        fresh.submit { titles.show(it, Title(richText("Combat")), 2) }
        old.close()
        host.run(alex)
        assertEquals(Submission.STALE, old.end { titles.clear(it) })
        assertEquals(Submission.STALE, old.submit { titles.clear(it) })
        assertEquals(Submission.ACCEPTED, fresh.end { titles.clear(it) })
        assertEquals(Submission.STALE, fresh.submit { titles.clear(it) })
        host.run(alex)
        assertEquals(listOf("east alex Combat", "east alex clear"), host.writes)
    }

    @Test
    fun disconnectCancelsTheWakeupAndEvenAnAlreadyDispatchedCallbackCannotWrite() {
        val titles = host.platform.titles
        queue.submit { titles.show(it, Title(richText("Old")), 0) }
        val dispatched = host.jobs.getValue(alex)
        queue.close()
        queue.close()
        host.region.remove(alex)
        assertEquals(0, host.jobs.size)

        val returning = PlayerConnection(alex.playerId, "second")
        host.connect(returning, "north").submit { titles.show(it, Title(richText("New")), 0) }
        host.run(returning)
        dispatched.run()
        assertEquals(Submission.STALE, queue.submit { titles.clear(it) })
        assertEquals(listOf("north alex New"), host.writes)
    }

    @Test
    fun queuedTitleFollowsThePlayerToTheNewOwner() {
        val titles = host.platform.titles
        assertFailsWith<IllegalStateException> { titles.clear(alex) }
        queue.submit { titles.show(it, Title(richText("Welcome")), 0) }
        host.region[alex] = "west"
        host.run(alex)
        assertEquals(listOf("west alex Welcome"), host.writes)
    }
}

private class RegionHost :
    Scheduler,
    TitleDelivery {
    val region = mutableMapOf<PlayerConnection, String>()
    val writes = mutableListOf<String>()
    var context: String? = null
        private set
    val jobs = mutableMapOf<PlayerConnection?, Task>()
    val platform = MinecraftPlatform.builder()
        .provide(Capabilities.titles, this)
        .provide(Capabilities.scheduling, this)
        .provide(Capabilities.worldExecution, WorldExecutor { world, task -> execute("world/$world", task) })
        .provide(Capabilities.backgroundExecution, BackgroundExecutor { task -> execute("background", task) })
        .build()

    fun connect(player: PlayerConnection, owner: String): PlayerQueue {
        region[player] = owner
        return PlayerQueue(player, this, 4)
    }

    override fun schedule(player: PlayerConnection?, delayTicks: Long, task: Task): AutoCloseable {
        check(player !in jobs)
        jobs[player] = task
        return AutoCloseable { jobs.remove(player) }
    }

    fun run(player: PlayerConnection?) {
        execute(if (player == null) "global" else region.getValue(player), jobs.remove(player)!!)
    }

    private fun execute(owner: String, task: Task): AutoCloseable {
        val previous = context
        context = owner
        try {
            task.run()
        } finally {
            context = previous
        }
        return AutoCloseable {}
    }

    override fun show(player: PlayerConnection, title: ActiveTitle) = write(player, title.title.text.plainText())

    override fun clear(player: PlayerConnection) = write(player, "clear")

    private fun write(player: PlayerConnection, text: String) {
        check(context == region.getValue(player)) { "Player access from wrong context: $context" }
        writes.add("$context ${player.playerId} $text")
    }
}
