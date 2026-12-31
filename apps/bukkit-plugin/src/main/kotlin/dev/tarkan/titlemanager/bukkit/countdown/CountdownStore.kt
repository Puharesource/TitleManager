package dev.tarkan.titlemanager.bukkit.countdown

import dev.tarkan.titlemanager.bukkit.configuration.CountdownConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.CountdownScope
import dev.tarkan.titlemanager.bukkit.configuration.validCountdownId
import dev.tarkan.titlemanager.bukkit.storage.SaveDiagnostics
import dev.tarkan.titlemanager.bukkit.storage.SqliteWriter
import dev.tarkan.titlemanager.bukkit.storage.importOnce
import dev.tarkan.titlemanager.time.Countdown
import dev.tarkan.titlemanager.time.CountdownCheckpoint
import dev.tarkan.titlemanager.time.CountdownClock
import dev.tarkan.titlemanager.time.CountdownSnapshot
import dev.tarkan.titlemanager.time.CountdownState
import dev.tarkan.titlemanager.time.DisconnectPolicy
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.file.Path
import java.sql.Connection
import java.util.UUID
import java.util.logging.Logger

/** Runtime data stays outside the configuration files scanned by validation and the Viewer. */
internal class CountdownStore(folder: Path, private val logger: Logger, saves: SaveDiagnostics = SaveDiagnostics()) : AutoCloseable {
    private data class Key(val id: String, val player: String?)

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
        val originMillis: Long?,
    ) {
        fun validate() {
            require(validCountdownId(id))
            if (player != null) require(UUID.fromString(player).toString() == player)
            require(total >= 0 && remaining >= 0)
            if (deadlineMillis == null) {
                require(remaining <= total)
            } else {
                require(originMillis != null && clock == TitleManagerDuration.Clock.ELAPSED && state != CountdownState.PAUSED)
            }
        }

        fun checkpoint(policy: DisconnectPolicy): CountdownCheckpoint {
            fun duration(value: Long) = when (clock) {
                TitleManagerDuration.Clock.ELAPSED -> TitleManagerDuration.milliseconds(value)
                TitleManagerDuration.Clock.TICKS -> TitleManagerDuration.ticks(value)
            }
            // A crash cannot publish a quit. Freeze at the committed balance before spending offline time.
            val pause = policy == DisconnectPolicy.PAUSE && state == CountdownState.RUNNING && deadlineMillis == null
            val restored = when {
                pause -> CountdownState.PAUSED
                policy == DisconnectPolicy.CANCEL && (state == CountdownState.RUNNING || state == CountdownState.PAUSED) -> CountdownState.CANCELLED
                else -> state
            }
            return CountdownCheckpoint(
                CountdownSnapshot(restored, duration(total), duration(remaining)),
                savedAtMillis,
                pause || pausedByDisconnect,
                deadlineMillis,
                originMillis,
            )
        }
    }

    private val restored = mutableListOf<Run>()
    private val writer = SqliteWriter<Key, Run?>(
        folder.toFile(),
        initialize = {
            createStatement().use {
                it.executeUpdate("CREATE TABLE IF NOT EXISTS countdowns (id TEXT, player TEXT, run TEXT NOT NULL, PRIMARY KEY (id, player))")
            }
            importOnce(folder.resolve("countdown-state.json").toFile()) { backup ->
                val runs = Json.decodeFromString<List<Run>>(backup.readText())
                saveRuns(runs, importing = true)
            }
            createStatement().use { sql ->
                sql.executeQuery("SELECT run FROM countdowns").use { rows ->
                    while (rows.next()) restored += Json.decodeFromString<Run>(rows.getString(1))
                }
            }
        },
        onFailure = { logger.warning("Cannot save Countdowns: ${it.message}") },
        saves = saves.countdowns,
        write = { changes ->
            saveRuns(changes.values.filterNotNull(), importing = false)
            if (null in changes.values) {
                prepareStatement("DELETE FROM countdowns WHERE id = ? AND player = ?").use { delete ->
                    for ((key, run) in changes) {
                        if (run != null) continue
                        delete.setString(1, key.id)
                        delete.setString(2, key.player.orEmpty())
                        delete.executeUpdate()
                    }
                }
            }
        },
    )

    private fun Connection.saveRuns(runs: Collection<Run>, importing: Boolean) {
        val action = if (importing) "DO NOTHING" else "DO UPDATE SET run = excluded.run"
        prepareStatement("INSERT INTO countdowns VALUES (?, ?, ?) ON CONFLICT (id, player) $action").use { statement ->
            for (run in runs) {
                if (importing) run.validate()
                statement.setString(1, run.id)
                statement.setString(2, run.player.orEmpty())
                statement.setString(3, Json.encodeToString(run))
                if (statement.executeUpdate() == 0) {
                    check(importing)
                    prepareStatement("SELECT 1 FROM countdowns WHERE id = ? AND player = ?").use { lookup ->
                        lookup.setString(1, run.id)
                        lookup.setString(2, run.player.orEmpty())
                        lookup.executeQuery().use { check(it.next()) { "Incomplete Countdown import for ${run.id}" } }
                    }
                }
            }
        }
    }

    fun load(configuration: CountdownConfiguration, clock: CountdownClock, accept: (String, UUID?, Countdown) -> Unit) {
        for (run in restored) {
            val definition = configuration.definitions[run.id] ?: continue
            if (!definition.persistent || (definition.scope == CountdownScope.PLAYER) != (run.player != null)) continue
            try {
                val timer = definition.timing.create(clock)
                timer.restore(run.checkpoint(definition.onDisconnect))
                accept(run.id, run.player?.let(UUID::fromString), timer)
            } catch (error: IllegalArgumentException) {
                logger.warning("Skipping ${run.id} in SQLite: ${error.message}")
            }
        }
        restored.clear()
    }

    fun checkpoint(id: String, player: UUID?, timer: Countdown) {
        val saved = timer.checkpoint()
        val reading = saved.reading
        val run = Run(
            id, player?.toString(), reading.state, reading.total.clock,
            reading.total.quantity, reading.remaining.quantity, saved.savedAtMillis,
            saved.pausedByDisconnect, saved.deadlineMillis, saved.originMillis,
        )
        writer.save(Key(run.id, run.player), run)
    }

    fun remove(id: String, player: UUID?) = writer.save(Key(id, player?.toString()), null)

    override fun close() = writer.close()
}
