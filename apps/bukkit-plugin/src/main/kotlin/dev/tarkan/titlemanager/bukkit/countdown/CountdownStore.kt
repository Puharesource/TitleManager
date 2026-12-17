package dev.tarkan.titlemanager.bukkit.countdown

import dev.tarkan.titlemanager.bukkit.configuration.CountdownConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.CountdownScope
import dev.tarkan.titlemanager.time.Countdown
import dev.tarkan.titlemanager.time.CountdownCheckpoint
import dev.tarkan.titlemanager.time.CountdownClock
import dev.tarkan.titlemanager.time.CountdownSnapshot
import dev.tarkan.titlemanager.time.CountdownState
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.logging.Logger
import kotlin.io.path.readText
import kotlin.io.path.writeText

/** Runtime data stays outside the configuration files scanned by validation and the Viewer. */
internal class CountdownStore(folder: Path, private val logger: Logger) {
    private val file = folder.resolve("countdown-state.json")

    @Serializable
    private data class Run(
        val id: String,
        val player: String?,
        val state: CountdownState,
        val clock: TitleManagerDuration.Clock,
        val total: Long,
        val remaining: Long,
        val savedAtMillis: Long,
        val pausedByDisconnect: Boolean,
        val deadlineMillis: Long?,
        val originMillis: Long?
    ) {
        fun checkpoint(): CountdownCheckpoint {
            fun duration(value: Long) = when (clock) {
                TitleManagerDuration.Clock.ELAPSED -> TitleManagerDuration.milliseconds(value)
                TitleManagerDuration.Clock.TICKS -> TitleManagerDuration.ticks(value)
            }
            return CountdownCheckpoint(
                CountdownSnapshot(state, duration(total), duration(remaining)),
                savedAtMillis, pausedByDisconnect, deadlineMillis, originMillis
            )
        }
    }

    fun load(configuration: CountdownConfiguration, clock: CountdownClock, accept: (String, UUID?, Countdown) -> Unit) {
        if (!Files.exists(file)) return
        val runs = try {
            Json.decodeFromString<List<Run>>(file.readText())
        } catch (error: Exception) {
            logger.warning("Cannot read ${file.fileName}: ${error.message}")
            return
        }
        for (run in runs) {
            val definition = configuration.definitions[run.id] ?: continue
            if (!definition.persistent || (definition.scope == CountdownScope.PLAYER) != (run.player != null)) continue
            try {
                val timer = definition.timing.create(clock)
                timer.restore(run.checkpoint())
                accept(run.id, run.player?.let(UUID::fromString), timer)
            } catch (error: IllegalArgumentException) {
                logger.warning("Skipping ${run.id} in ${file.fileName}: ${error.message}")
            }
        }
    }

    fun save(
        configuration: CountdownConfiguration,
        globals: Map<String, Countdown>,
        players: Map<UUID, Map<String, Countdown>>
    ) {
        val runs = mutableListOf<Run>()
        fun collect(player: UUID?, timers: Map<String, Countdown>) {
            for ((id, timer) in timers) {
                if (configuration.definitions[id]?.persistent != true) continue
                val saved = timer.checkpoint()
                val reading = saved.reading
                runs += Run(
                    id, player?.toString(), reading.state, reading.total.clock,
                    reading.total.quantity, reading.remaining.quantity, saved.savedAtMillis,
                    saved.pausedByDisconnect, saved.deadlineMillis, saved.originMillis
                )
            }
        }
        collect(null, globals)
        for ((player, timers) in players) collect(player, timers)
        try {
            if (runs.isEmpty()) {
                Files.deleteIfExists(file)
                return
            }
            val temp = Files.createTempFile(file.parent, "countdown-", ".tmp")
            try {
                temp.writeText(Json.encodeToString(runs))
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } finally {
                Files.deleteIfExists(temp)
            }
        } catch (error: Exception) {
            logger.warning("Cannot save ${file.fileName}: ${error.message}")
        }
    }
}
