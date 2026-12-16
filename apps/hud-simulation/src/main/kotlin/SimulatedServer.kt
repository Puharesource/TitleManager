package dev.tarkan.titlemanager.simulation

import org.bukkit.plugin.Plugin
import org.mockbukkit.mockbukkit.ServerMock
import org.mockbukkit.mockbukkit.scheduler.BukkitSchedulerMock
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

abstract class SimulatedServer : ServerMock() {
    var adapter: String? = null
    private val scheduled = CountDownLatch(1)
    private val clock = object : BukkitSchedulerMock() {
        override fun getMainThreadExecutor(plugin: Plugin): Executor {
            val executor = super.getMainThreadExecutor(plugin)
            return Executor { task ->
                executor.execute(task)
                scheduled.countDown()
            }
        }
    }

    override fun getScheduler(): BukkitSchedulerMock = clock

    fun awaitDeliveryTick() {
        check(scheduled.await(5, TimeUnit.SECONDS)) { "No main-thread update scheduled on $bukkitVersion" }
        clock.performOneTick()
    }
}
