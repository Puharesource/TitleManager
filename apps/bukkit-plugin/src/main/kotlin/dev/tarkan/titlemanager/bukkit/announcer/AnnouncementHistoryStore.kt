package dev.tarkan.titlemanager.bukkit.announcer

import dev.tarkan.titlemanager.bukkit.storage.SaveDiagnostics
import dev.tarkan.titlemanager.bukkit.storage.SqliteWriter
import dev.tarkan.titlemanager.bukkit.storage.importOnce
import dev.tarkan.titlemanager.selection.SelectionHistory
import dev.tarkan.titlemanager.selection.SelectionStrategy
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.sql.Connection
import java.util.logging.Logger

/** Only confirmed choices cross a restart. No message content, deliveries or clocks. */
internal class AnnouncementHistoryStore(folder: File, logger: Logger, schedules: Set<String>, saves: SaveDiagnostics = SaveDiagnostics()) : AutoCloseable {
    @Serializable
    private class Saved(
        val strategy: SelectionStrategy,
        val previousId: String?,
        val sequenceAfterId: String?,
        val visitedIds: Set<String>,
        val seededDraws: Long,
    ) {
        constructor(history: SelectionHistory) : this(
            history.strategy,
            history.previousId,
            history.sequenceAfterId,
            history.visitedIds,
            history.seededDraws,
        )

        fun history() = SelectionHistory(strategy, previousId, sequenceAfterId, visitedIds, seededDraws)
    }

    private val histories = mutableMapOf<String, SelectionHistory>()
    private val writer = SqliteWriter<String, SelectionHistory?>(
        folder,
        initialize = {
            createStatement().use {
                it.executeUpdate("CREATE TABLE IF NOT EXISTS announcements (schedule TEXT PRIMARY KEY, history TEXT NOT NULL)")
            }
            importOnce(folder.resolve("announcement-history.json")) { backup ->
                val legacy = Json.decodeFromString<Map<String, Saved>>(backup.readText())
                saveRows(legacy.filterKeys { it in schedules }.mapValues { it.value.history() }, importing = true)
            }
            createStatement().use { sql ->
                sql.executeQuery("SELECT schedule, history FROM announcements").use { rows ->
                    while (rows.next()) {
                        val id = rows.getString(1)
                        if (id in schedules) histories[id] = Json.decodeFromString<Saved>(rows.getString(2)).history()
                    }
                }
            }
        },
        onFailure = { logger.warning("Cannot save Announcement history: ${it.message}") },
        saves = saves.announcements,
        write = { changes ->
            saveRows(changes, importing = false)
            if (null in changes.values) {
                prepareStatement("DELETE FROM announcements WHERE schedule = ?").use { delete ->
                    for ((id, history) in changes) {
                        if (history != null) continue
                        delete.setString(1, id)
                        delete.executeUpdate()
                    }
                }
            }
        },
    )

    private fun Connection.saveRows(rows: Map<String, SelectionHistory?>, importing: Boolean) {
        val action = if (importing) "DO NOTHING" else "DO UPDATE SET history = excluded.history"
        prepareStatement("INSERT INTO announcements VALUES (?, ?) ON CONFLICT (schedule) $action").use { statement ->
            for ((id, history) in rows) {
                if (history == null) continue
                require(history.seededDraws >= 0) { "Invalid Announcement history for '$id': negative draw count" }
                statement.setString(1, id)
                statement.setString(2, Json.encodeToString(Saved(history)))
                if (statement.executeUpdate() == 0) {
                    check(importing)
                    prepareStatement("SELECT 1 FROM announcements WHERE schedule = ?").use {
                        it.setString(1, id)
                        it.executeQuery().use { result -> check(result.next()) { "Incomplete Announcement import for $id" } }
                    }
                }
            }
        }
    }

    fun load(id: String) = histories[id]

    fun retain(schedules: Set<String>) {
        for (id in histories.keys - schedules) remove(id)
    }

    private fun remove(id: String) {
        if (histories.remove(id) != null) writer.save(id, null)
    }

    fun save(id: String, history: SelectionHistory) {
        if (history.previousId == null && history.sequenceAfterId == null && history.visitedIds.isEmpty() && history.seededDraws == 0L) {
            remove(id)
            return
        }
        if (histories.put(id, history) == history) return
        writer.save(id, history)
    }

    override fun close() = writer.close()
}
