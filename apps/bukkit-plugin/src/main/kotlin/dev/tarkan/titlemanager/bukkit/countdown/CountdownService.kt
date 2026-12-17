package dev.tarkan.titlemanager.bukkit.countdown

import dev.tarkan.titlemanager.bukkit.configuration.CountdownConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.CountdownScope
import dev.tarkan.titlemanager.bukkit.configuration.CountdownTiming
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.time.Countdown
import dev.tarkan.titlemanager.time.CountdownClock
import dev.tarkan.titlemanager.time.DisconnectPolicy
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.event.EventHandler
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import java.time.Clock
import java.util.UUID

class CountdownService(
    plugin: TitleManagerPlugin,
    configuration: CountdownConfiguration,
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
    private val globals = configuration.definitions
        .filterValues { it.scope == CountdownScope.GLOBAL }
        .mapValues { (_, definition) ->
            definition.timing.create(clock).also { if (definition.automatic) it.start() }
        }

    private val server = plugin.server
    private val personalDefinitions = configuration.definitions.filterValues { it.scope == CountdownScope.PLAYER }
    private val automatic = personalDefinitions.filterValues { it.automatic }
    private val players: MutableMap<UUID, MutableMap<String, Countdown>> = previous?.players ?: mutableMapOf()

    init {
        // Reload transfers the timers and their clock. Online players have not rejoined.
        players.values.removeAll { timelines ->
            timelines.keys.retainAll(personalDefinitions.keys)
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

    // One counter for all tick durations. Reading a timeline never scans the others.
    private val needsTicks = configuration.definitions.values.any {
        (it.timing as? CountdownTiming.Relative)?.duration?.clock == TitleManagerDuration.Clock.TICKS
    } || players.values.any { timelines ->
        // Reload can change the configured clock while an existing run still needs ticks.
        timelines.values.any { it.durationClock == TitleManagerDuration.Clock.TICKS }
    }
    private val task = if (needsTicks) {
        plugin.server.scheduler.runTaskTimer(plugin, Runnable { clock.serverTicks++ }, 1L, 1L)
    } else null

    fun global(id: String): Countdown? = globals[id]

    /** Create manual timers on demand. An offline UUID can only address an existing timeline. */
    fun personal(id: String, playerId: UUID): Countdown? {
        players[playerId]?.get(id)?.let { return it }
        val definition = personalDefinitions[id] ?: return null
        if (server.getPlayer(playerId) == null) return null
        val timer = definition.timing.create(clock)
        players.getOrPut(playerId) { mutableMapOf() }[id] = timer
        return timer
    }

    override fun close() {
        HandlerList.unregisterAll(this)
        task?.cancel()
    }
}
