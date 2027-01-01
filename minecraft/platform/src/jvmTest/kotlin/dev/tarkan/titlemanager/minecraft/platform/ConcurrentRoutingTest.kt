@file:OptIn(dev.tarkan.titlemanager.ExperimentalTitleManagerApi::class)

package dev.tarkan.titlemanager.minecraft.platform

import java.lang.ref.Reference
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ConcurrentRoutingTest {
    @Test
    fun stalledOwnerDoesNotBlockAnotherRegionOrBackgroundSubmissions() {
        val first = PlayerConnection("alex", "first")
        val second = PlayerConnection("lee", "second")
        Executors.newFixedThreadPool(2).use { pool ->
            val owners = mapOf(first to Executors.newSingleThreadExecutor(), second to Executors.newSingleThreadExecutor())
            val scheduler = Scheduler { player, _, task ->
                val job = owners.getValue(checkNotNull(player)).submit { task.run() }
                AutoCloseable { job.cancel(false) }
            }
            val blocked = PlayerQueue(first, scheduler, 4)
            val free = PlayerQueue(second, scheduler, 4)
            val started = CountDownLatch(1)
            val resume = CountDownLatch(1)
            val delivered = CountDownLatch(1)
            val followUp = CountDownLatch(1)
            try {
                blocked.submit {
                    started.countDown()
                    resume.await()
                }
                assertTrue(started.await(5, TimeUnit.SECONDS))
                val submitted = pool.submit<Submission> { blocked.submit { followUp.countDown() } }
                free.submit { if (it === second) delivered.countDown() }
                assertTrue(delivered.await(5, TimeUnit.SECONDS))
                assertEquals(Submission.ACCEPTED, submitted.get(5, TimeUnit.SECONDS))
                resume.countDown()
                assertTrue(followUp.await(5, TimeUnit.SECONDS))
            } finally {
                resume.countDown()
                owners.values.forEach { it.close() }
            }
        }
    }

    @Test
    fun dispatchedCallbacksAndStaleSessionsReleaseDisconnectedPlayers() {
        val retained = mutableListOf<Any>()
        val players = List(100) { disconnect(it, retained) }
        for (attempt in 1..5) {
            System.gc()
            if (players.all { it.refersTo(null) }) break
            Thread.sleep(25)
        }
        assertEquals(0, players.count { !it.refersTo(null) })
        Reference.reachabilityFence(retained)
    }

    private fun disconnect(index: Int, retained: MutableList<Any>): WeakReference<PlayerConnection> {
        val player = PlayerConnection("alex", index.toString())
        val queue = PlayerQueue(player, { recipient, _, task ->
            retained.add(task)
            AutoCloseable { check(recipient === player) }
        }, 1)
        val session = queue.replace(Capabilities.titles)
        retained.add(session)
        session.submit { check(it === player) }
        queue.close()
        return WeakReference(player)
    }

    @Test
    fun concurrentProducersShareOneBoundedWakeupWithoutLosingAcceptedRequests() {
        val work = ConcurrentLinkedQueue<Task>()
        val scheduler = Scheduler { _, _, task ->
            work.add(task)
            AutoCloseable { work.remove(task) }
        }
        val queue = PlayerQueue(PlayerConnection("alex", "first"), scheduler, 1024)
        val delivered = mutableListOf<Int>()
        Executors.newFixedThreadPool(8).use { pool ->
            val start = CountDownLatch(1)
            val producers = List(8) { producer ->
                pool.submit<List<Int>> {
                    start.await()
                    (0 until 256).map { producer * 256 + it }.filter { id ->
                        queue.submit { delivered.add(id) } == Submission.ACCEPTED
                    }
                }
            }
            start.countDown()
            val accepted = producers.flatMap { it.get(10, TimeUnit.SECONDS) }
            assertEquals(1024, accepted.size)
            assertEquals(1, work.size)
            work.remove().run()
            assertEquals(accepted.sorted(), delivered.sorted())
        }
    }
}
