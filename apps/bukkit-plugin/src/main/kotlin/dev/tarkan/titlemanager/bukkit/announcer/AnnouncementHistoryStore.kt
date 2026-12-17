package dev.tarkan.titlemanager.bukkit.announcer

import dev.tarkan.titlemanager.selection.SelectionHistory
import dev.tarkan.titlemanager.selection.SelectionStrategy
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.logging.Logger
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Only confirmed choices cross a restart. No message content, deliveries or clocks. */
internal class AnnouncementHistoryStore(folder: Path, private val logger: Logger) {
    private val file = folder.resolve("announcement-history.json")

    @Serializable
    private class Saved(
        val strategy: SelectionStrategy,
        val previousId: String?,
        val sequenceAfterId: String?,
        val visitedIds: Set<String>,
        val seededDraws: Long
    ) {
        constructor(history: SelectionHistory) : this(
            history.strategy, history.previousId, history.sequenceAfterId, history.visitedIds, history.seededDraws
        )

        fun history() = SelectionHistory(strategy, previousId, sequenceAfterId, visitedIds, seededDraws)
    }

    fun load(): Map<String, SelectionHistory> {
        if (!Files.exists(file)) return emptyMap()
        return try {
            Json.decodeFromString<Map<String, Saved>>(file.readText()).mapValues { it.value.history() }
        } catch (error: Exception) {
            logger.warning("Cannot read ${file.fileName}: ${error.message}")
            emptyMap()
        }
    }

    fun save(histories: Map<String, SelectionHistory>) {
        try {
            if (histories.isEmpty()) {
                Files.deleteIfExists(file)
                return
            }
            val temp = Files.createTempFile(file.parent, "announcement-history-", ".tmp")
            try {
                temp.writeText(Json.encodeToString(histories.mapValues { Saved(it.value) }))
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } finally {
                Files.deleteIfExists(temp)
            }
        } catch (error: Exception) {
            logger.warning("Cannot save ${file.fileName}: ${error.message}")
        }
    }
}
