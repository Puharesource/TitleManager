package dev.tarkan.titlemanager.simulation

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.mockbukkit.mockbukkit.ServerMock
import java.io.File
import org.mockbukkit.mockbukkit.scoreboard.ScoreboardManagerMock
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
abstract class SimulatedServer : ServerMock() {
    private val boards = object : ScoreboardManagerMock() {
        override fun getNewScoreboard() = DeliveryScoreboard(bukkitVersion.substringBefore('-'))
    }

    override fun getScoreboardManager(): ScoreboardManagerMock = boards

    var adapter: String? = null
    var dataDirectory: File? = null
    val timeSource: Clock = ServerClock(ZoneId.of("UTC"))

    private inner class ServerClock(private val zoneId: ZoneId) : Clock() {
        override fun instant(): Instant = Instant.ofEpochMilli(clock.currentTime)
        override fun getZone(): ZoneId = zoneId
        override fun withZone(zone: ZoneId): Clock = ServerClock(zone)
    }

    private val clock = TestCoroutineScheduler()
    val dispatcher = StandardTestDispatcher(clock)
    private var runningAsync = false

    // Plugin work and Bukkit work run serially, but async calls must still
    // take the plugin's normal handoff to the Bukkit main thread.
    override fun isPrimaryThread() = !runningAsync && super.isPrimaryThread()

    private fun drain(milliseconds: Long = 0) {
        runningAsync = true
        try {
            if (milliseconds > 0) clock.advanceTimeBy(milliseconds)
            clock.runCurrent()
        } finally {
            runningAsync = false
        }
    }

    fun advanceTo(tick: Long) {
        require(tick >= scheduler.currentTick)
        drain()
        while (scheduler.currentTick < tick) {
            drain(50)
            scheduler.performOneTick()
            drain()
        }
    }
}
