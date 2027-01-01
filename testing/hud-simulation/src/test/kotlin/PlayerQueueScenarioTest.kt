@file:OptIn(dev.tarkan.titlemanager.ExperimentalTitleManagerApi::class)

package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.TitleManagerSession
import dev.tarkan.titlemanager.minecraft.platform.Capability
import dev.tarkan.titlemanager.minecraft.platform.PlayerConnection
import dev.tarkan.titlemanager.minecraft.platform.PlayerQueue
import dev.tarkan.titlemanager.minecraft.platform.Scheduler
import dev.tarkan.titlemanager.minecraft.platform.Submission
import dev.tarkan.titlemanager.minecraft.platform.Task
import kotlin.test.Test
import kotlin.test.assertEquals

class PlayerQueueScenarioTest {
    @Test
    fun stalledOwnerDeliversOneCurrentFrameAndPreservesExplicitRequestsAndClear() {
        val trace = scenario("1.20.4") {
            val alice = join("Alice")
            val player = PlayerConnection(alice.name, "first")
            val wakeups = mutableListOf<Task>()
            val scheduler = Scheduler { recipient, _, task ->
                assertEquals(player, recipient)
                wakeups.add(task)
                AutoCloseable { wakeups.remove(task) }
            }
            val queue = PlayerQueue(player, scheduler, 3)
            val header = queue.replace(Capability<String>("example:player_list"))
            queue.submit { command("tm msg -fadein=0 -stay=100 -fadeout=0 Alice Quest<nl>Active") }
            lateinit var session: TitleManagerSession
            var tick = 0
            repeat(32) {
                header.frame { session = api.playerLists.show(alice, "Frame $tick", "") }
            }
            queue.submit { api.actionbars.send(alice, "Ready") }
            assertEquals(Submission.FULL, header.end { session.close() })
            advanceTo(40)
            tick = 40
            assertEquals(emptyList(), packets("Alice"))
            wakeups.single().run()
            wakeups.clear()
            advanceTo(42)
            val visible = client("Alice").apply { playerListOpen = true }
            assertEquals("Frame 40", visible.playerList!!.header)
            assertEquals("Ready", visible.actionbar)
            assertEquals("Quest", visible.title)
            assertEquals("Active", visible.subtitle)
            assertEquals(Submission.ACCEPTED, header.end { session.close() })
            wakeups.single().run()
            advanceTo(44)
            assertEquals("", client("Alice").apply { playerListOpen = true }.playerList?.header.orEmpty())
            queue.close()
            advanceTo(1200)
        }
        assertEquals(HudWork(), trace.work(0L..39))
        assertEquals(HudWork(renders = 5, conversions = 5, scheduled = 7, packets = 6, bytes = 132), trace.work(40L..44))
        assertEquals(HudWork(scheduled = 1), trace.work(45L..200))
        assertEquals(HudWork(), trace.work(201L..1200))
    }
}
