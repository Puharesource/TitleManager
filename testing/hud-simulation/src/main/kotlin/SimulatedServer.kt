package dev.tarkan.titlemanager.simulation

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Delay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.bukkit.boss.BarColor
import org.bukkit.boss.BarFlag
import org.bukkit.boss.BarStyle
import org.bukkit.boss.BossBar
import org.mockbukkit.mockbukkit.ServerMock
import org.mockbukkit.mockbukkit.scoreboard.ScoreboardManagerMock
import org.mockbukkit.mockbukkit.world.WorldMock
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlin.coroutines.CoroutineContext
import kotlin.math.roundToLong

@OptIn(ExperimentalCoroutinesApi::class)
abstract class SimulatedServer : ServerMock() {
    internal var recordTrace = true
    internal val work = WorkRecorder(this)
    internal var workTick = 0L
        private set
    private val playerIds = mutableMapOf<String, UUID>()

    internal fun playerId(name: String): UUID = playerIds[name]
        ?: UUID.nameUUIDFromBytes("OfflinePlayer:$name".toByteArray()).also { setPlayerId(name, it) }

    internal fun setPlayerId(name: String, id: UUID) {
        require(playerIds.none { (other, value) -> other != name && value == id }) {
            "Another simulated player already uses that UUID."
        }
        playerIds[name] = id
    }

    internal val integrations = SimulatedIntegrations(this)
    private val boards = object : ScoreboardManagerMock() {
        override fun getNewScoreboard() = DeliveryScoreboard(bukkitVersion.substringBefore('-'))
    }

    override fun createBossBar(title: String?, color: BarColor, style: BarStyle, vararg flags: BarFlag): BossBar = DeliveryBossBar(bukkitVersion.substringBefore("-"), title.orEmpty(), color, style, flags)

    override fun getScoreboardManager(): ScoreboardManagerMock = boards

    var adapter: String? = null
    internal var welcome = WelcomePreview()
    var dataDirectory: File? = null
    val timeSource: Clock = ServerClock(ZoneId.of("UTC"))

    private inner class ServerClock(private val zoneId: ZoneId) : Clock() {
        override fun instant(): Instant = Instant.ofEpochMilli(epochMillis + clock.currentTime)
        override fun getZone(): ZoneId = zoneId
        override fun withZone(zone: ZoneId): Clock = ServerClock(zone)
    }

    private var epochMillis = 0L
    var ticksPerSecond = 20
        private set
    var lagMillis = 0L
        private set
    internal val tickDurations = linkedMapOf(0L to 50L)
    private val tickMillis get() = (1000.0 / ticksPerSecond).roundToLong() + lagMillis

    fun serverTime(value: Instant) {
        epochMillis = value.toEpochMilli() - clock.currentTime
    }

    override fun getTPS() = DoubleArray(3) { ticksPerSecond.toDouble() }

    fun timing(tps: Int, lag: Long) {
        require(tps in 1..20) { "TPS must be between 1 and 20." }
        require(lag in 0..60000) { "Lag must be between 0 and 60000 ms." }
        ticksPerSecond = tps
        lagMillis = lag
        tickDurations[scheduler.currentTick] = tickMillis
    }

    var biomeReads = 0
        private set

    // Derive world time lazily so ticking never generates synthetic time-skip events.
    override fun addSimpleWorld(name: String): WorldMock = object : WorldMock() {
        override fun getBiome(x: Int, y: Int, z: Int) = super.getBiome(x, y, z).also { biomeReads++ }

        private var offset = -scheduler.currentTick
        override fun getFullTime() = scheduler.currentTick + offset
        override fun setFullTime(value: Long) {
            offset = value - scheduler.currentTick
        }
    }.also {
        it.name = name
        addWorld(it)
    }

    private var failure: Throwable? = null
    internal val jobErrors = CoroutineExceptionHandler { _, error ->
        if (failure == null) {
            failure = error
        } else if (failure !== error) {
            failure?.addSuppressed(error)
        }
    }

    private fun checkJobs(action: String) {
        failure?.let { throw AssertionError("$action: ${it.message}", it) }
    }

    private val clock = TestCoroutineScheduler()
    val elapsedTimeSource get() = clock.timeSource
    internal val elapsedMillis get() = clock.currentTime
    private val worker = StandardTestDispatcher(clock)
    private var resumeAt = 0L
    internal var pauseWorkersDuringLag = false

    // Delay continuations due during a process-wide stall until the server
    // resumes. Ordinary slow ticks still allow background work to progress.
    @OptIn(InternalCoroutinesApi::class)
    val dispatcher: CoroutineDispatcher
        get() = if (!pauseWorkersDuringLag) {
            worker
        } else {
            object : CoroutineDispatcher(), Delay by worker {
                override fun dispatch(context: CoroutineContext, block: Runnable) {
                    val remaining = resumeAt - clock.currentTime
                    if (remaining > 0) {
                        worker.invokeOnTimeout(remaining, block, context)
                    } else {
                        worker.dispatch(context, block)
                    }
                }
            }
        }
    private var runningAsync = false
    internal var mainThreadMeter: MainThreadMeter? = null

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
        val action = "advanceTo($tick)"
        drain()
        checkJobs(action)
        while (scheduler.currentTick < tick) {
            // A timer reached during this advance belongs to the new tick, even before Bukkit runs.
            workTick = scheduler.currentTick + 1
            if (pauseWorkersDuringLag && lagMillis > 0) resumeAt = clock.currentTime + tickMillis
            drain(tickMillis)
            checkJobs(action)
            mainThreadMeter?.startTick()
            scheduler.performOneTick()
            mainThreadMeter?.endTick()
            drain()
            checkJobs(action)
        }
    }
}
