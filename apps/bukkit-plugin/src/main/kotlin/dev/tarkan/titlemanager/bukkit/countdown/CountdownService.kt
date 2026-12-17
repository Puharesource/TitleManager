package dev.tarkan.titlemanager.bukkit.countdown

import dev.tarkan.titlemanager.bukkit.configuration.CountdownConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.CountdownScope
import dev.tarkan.titlemanager.bukkit.configuration.validCountdownId
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.time.Countdown
import dev.tarkan.titlemanager.time.CountdownClock
import dev.tarkan.titlemanager.time.CountdownSnapshot
import dev.tarkan.titlemanager.time.DisconnectPolicy
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.event.EventHandler
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.scheduler.BukkitTask
import java.time.Clock
import java.util.UUID

class CountdownService(
    private val plugin: TitleManagerPlugin,
    private val configuration: CountdownConfiguration,
    wallClock: Clock,
    previous: CountdownService? = null
) : Listener, AutoCloseable {
    private class ServerClock(plugin: TitleManagerPlugin, private val wallClock: Clock) : CountdownClock {
        private val enabled = plugin.elapsedTimeSource.markNow()
        override val elapsedMillis get() = enabled.elapsedNow().inWholeMilliseconds
        override var serverTicks = 0L
        override val epochMillis get() = wallClock.millis()
    }

    private val clock: ServerClock = previous?.clock ?: ServerClock(plugin, wallClock)
    private val store = CountdownStore(plugin.dataFolder.toPath(), plugin.logger)
    private data class AdHocKey(val id: String, val playerId: UUID?)
    private val adHoc: MutableMap<AdHocKey, Countdown> = previous?.adHoc ?: mutableMapOf()
    private val globals = mutableMapOf<String, Countdown>()
    private val server = plugin.server
    private val personalDefinitions = configuration.definitions.filterValues { it.scope == CountdownScope.PLAYER }
    private val automatic = personalDefinitions.filterValues { it.automatic }
    private val players: MutableMap<UUID, MutableMap<String, Countdown>> = previous?.players ?: mutableMapOf()

    init {
        adHoc.keys.removeAll { it.id in configuration.definitions }
        if (previous == null) {
            store.load(configuration, clock) { id, player, timer ->
                if (player == null) globals[id] = timer
                else players.getOrPut(player) { mutableMapOf() }[id] = timer
            }
        }
        for ((id, definition) in configuration.definitions) {
            if (definition.scope != CountdownScope.GLOBAL || id in globals) continue
            globals[id] = previous?.globals?.get(id)?.apply { reconfigure(definition.timing) }
                ?: definition.timing.create(clock).also { if (definition.automatic) it.start() }
        }
        // Reload transfers the timers and their clock. Online players have not rejoined.
        players.values.removeAll { timelines ->
            timelines.keys.retainAll(personalDefinitions.keys)
            for ((id, timer) in timelines) timer.reconfigure(personalDefinitions.getValue(id).timing)
            timelines.isEmpty()
        }
        for (player in plugin.server.onlinePlayers) activate(player.uniqueId, joined = false)
    }

    @EventHandler
    fun join(event: PlayerJoinEvent) = activate(event.player.uniqueId, joined = true)

    private fun activate(playerId: UUID, joined: Boolean) {
        if (joined) players[playerId]?.values?.forEach { it.reconnect() }
        if (automatic.isEmpty()) return
        val timelines = players.getOrPut(playerId) { mutableMapOf() }
        for ((id, definition) in automatic) {
            val existing = timelines[id]
            if (!joined && existing != null) continue
            val timer = existing ?: definition.timing.create(clock).also { timelines[id] = it }
            if (!timer.snapshot().active) timer.start()
        }
    }

    @EventHandler
    fun quit(event: PlayerQuitEvent) {
        val timelines = players[event.player.uniqueId] ?: return
        for ((id, timer) in timelines) {
            val policy = personalDefinitions.getValue(id).onDisconnect
            // A replacement relative definition cannot freeze a previous absolute deadline.
            if (timer.isAbsolute && policy == DisconnectPolicy.PAUSE) continue
            timer.disconnect(policy)
        }
    }

    // One clock sample per visible timeline and tick, even across many viewers and fields.
    private val readings = mutableMapOf<Countdown, CountdownSnapshot>()
    private val needsTicks = configuration.definitions.isNotEmpty()
    private var task: BukkitTask? = null

    init {
        if (needsTicks || adHoc.isNotEmpty()) startTicking()
    }

    private fun startTicking() {
        if (task != null) return
        task = server.scheduler.runTaskTimer(plugin, Runnable {
            clock.serverTicks++
            readings.clear()
            if (adHoc.isEmpty()) return@Runnable
            adHoc.values.removeAll { it.hasEndedFor(configuration.retention) }
            if (!needsTicks && adHoc.isEmpty()) {
                task?.cancel()
                task = null
            }
        }, 1L, 1L)
    }

    fun startAdHoc(id: String, duration: TitleManagerDuration, playerId: UUID? = null): Countdown {
        require(validCountdownId(id) && id !in configuration.definitions) { "Expected an unused Countdown name" }
        require(duration.quantity > 0) { "Countdown duration must be positive" }
        require(playerId == null || server.getPlayer(playerId) != null) { "Expected an online player" }
        val key = AdHocKey(id, playerId)
        check(adHoc[key]?.snapshot()?.active != true) { "Countdown is already active" }
        startTicking()
        return Countdown.relative(duration, clock).also {
            it.start()
            adHoc[key] = it
        }
    }

    internal fun definition(id: String) = configuration.definitions[id]

    /** Server-thread display reading. Observing a manual Countdown never activates it. */
    fun snapshot(id: String, playerId: UUID): CountdownSnapshot? {
        val timer = globals[id] ?: players[playerId]?.get(id)
            ?: adHoc[AdHocKey(id, playerId)] ?: adHoc[AdHocKey(id, null)] ?: return null
        return readings.getOrPut(timer) { timer.snapshot() }
    }

    fun global(id: String): Countdown? = globals[id] ?: adHoc[AdHocKey(id, null)]

    /** Create manual timers on demand. An offline UUID can only address an existing timeline. */
    fun personal(id: String, playerId: UUID): Countdown? {
        players[playerId]?.get(id)?.let { return it }
        val definition = personalDefinitions[id] ?: return adHoc[AdHocKey(id, playerId)]
        if (server.getPlayer(playerId) == null) return null
        val timer = definition.timing.create(clock)
        players.getOrPut(playerId) { mutableMapOf() }[id] = timer
        return timer
    }

    fun save() = store.save(configuration, globals, players)

    override fun close() {
        HandlerList.unregisterAll(this)
        task?.cancel()
    }
}
