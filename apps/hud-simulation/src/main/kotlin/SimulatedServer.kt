package dev.tarkan.titlemanager.simulation

import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.mockbukkit.mockbukkit.ServerMock
import org.bukkit.boss.BarColor
import org.bukkit.boss.BarFlag
import org.bukkit.boss.BarStyle
import org.bukkit.boss.BossBar
import java.io.File
import org.mockbukkit.mockbukkit.scoreboard.ScoreboardManagerMock
import org.mockbukkit.mockbukkit.world.WorldMock
import kotlin.math.roundToLong
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
abstract class SimulatedServer : ServerMock() {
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

    override fun createBossBar(title: String?, color: BarColor, style: BarStyle, vararg flags: BarFlag): BossBar =
        DeliveryBossBar(bukkitVersion.substringBefore("-"), title.orEmpty(), color, style, flags)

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
        override fun setFullTime(value: Long) { offset = value - scheduler.currentTick }
    }.also {
        it.name = name
        addWorld(it)
    }

    private var failure: Throwable? = null
    internal val jobErrors = CoroutineExceptionHandler { _, error ->
        if (failure == null) failure = error else if (failure !== error) failure?.addSuppressed(error)
    }

    private fun checkJobs(action: String) {
        failure?.let { throw AssertionError("$action: ${it.message}", it) }
    }

    private val clock = TestCoroutineScheduler()
    val elapsedTimeSource get() = clock.timeSource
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
        val action = "advanceTo($tick)"
        drain()
        checkJobs(action)
        while (scheduler.currentTick < tick) {
            drain(tickMillis)
            checkJobs(action)
            scheduler.performOneTick()
            drain()
            checkJobs(action)
        }
    }
}
