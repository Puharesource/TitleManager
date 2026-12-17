package dev.tarkan.titlemanager.bukkit.countdown

import dev.tarkan.titlemanager.bukkit.configuration.CountdownConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.CountdownScope
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.time.Countdown
import dev.tarkan.titlemanager.time.CountdownClock
import dev.tarkan.titlemanager.time.TitleManagerDuration
import java.time.Clock

class CountdownService(plugin: TitleManagerPlugin, configuration: CountdownConfiguration, wallClock: Clock) : AutoCloseable {
    private val clock = object : CountdownClock {
        private val enabled = plugin.elapsedTimeSource.markNow()
        override val elapsedMillis get() = enabled.elapsedNow().inWholeMilliseconds
        override var serverTicks = 0L
        override val epochMillis get() = wallClock.millis()
    }

    private val globals = configuration.definitions
        .filterValues { it.scope == CountdownScope.GLOBAL }
        .mapValues { (_, definition) ->
            definition.timing.create(clock).also { if (definition.automatic) it.start() }
        }

    // One counter for all tick durations. Reading a timeline never scans the others.
    private val task = if (globals.values.any { it.snapshot().total.clock == TitleManagerDuration.Clock.TICKS }) {
        plugin.server.scheduler.runTaskTimer(plugin, Runnable { clock.serverTicks++ }, 1L, 1L)
    } else null

    fun global(id: String): Countdown? = globals[id]

    override fun close() {
        task?.cancel()
    }
}
