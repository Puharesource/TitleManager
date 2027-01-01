package dev.tarkan.titlemanager.bukkit.storage

import dev.tarkan.titlemanager.bukkit.storage.schema.PlayerInfo
import dev.tarkan.titlemanager.minecraft.storage.PlayerData
import dev.tarkan.titlemanager.minecraft.storage.PlayerStore
import dev.tarkan.titlemanager.selection.SelectionHistory
import dev.tarkan.titlemanager.selection.SelectionStrategy
import kotlinx.serialization.json.Json
import java.io.File
import java.sql.PreparedStatement
import java.util.UUID
import java.util.logging.Logger

internal class SqlitePlayerStore(dataFolder: File, private val logger: Logger, private val saves: SaveDiagnostics) : PlayerStore<PlayerInfo, SelectionHistory> {
    private val connection = openDatabase(dataFolder) { initializePlayers(dataFolder) }
    private val statements = mutableListOf<PreparedStatement>()

    // One worker owns the connection, so each fixed query needs just one statement.
    private fun statement(sql: String) = lazy(LazyThreadSafetyMode.NONE) {
        connection.prepareStatement(sql).also(statements::add)
    }

    override fun load(player: String): PlayerData<PlayerInfo, SelectionHistory> {
        val uuid = UUID.fromString(player)
        val info = getPlayerInfo(uuid) ?: PlayerInfo(uuid)
        return PlayerData(info, loadWelcomeHistory(uuid))
    }

    private val welcomeChange by statement(
        "INSERT OR REPLACE INTO welcome_history " +
            "(uuid, context, strategy, previous_id, sequence_after_id, visited, draws) VALUES (?, ?, ?, ?, ?, ?, ?)",
    )

    override fun saveWelcome(player: String, context: String, history: SelectionHistory) = saves.welcomes.persist {
        welcomeChange.let { statement ->
            statement.setString(1, player)
            statement.setString(2, context)
            statement.setString(3, history.strategy.name)
            statement.setString(4, history.previousId)
            statement.setString(5, history.sequenceAfterId)
            statement.setString(6, Json.encodeToString(history.visitedIds))
            statement.setLong(7, history.seededDraws)
            check(statement.executeUpdate() == 1) { "Welcome history was not saved" }
        }
    }

    private val welcomeQuery by statement("SELECT * FROM welcome_history WHERE uuid = ?")

    private fun loadWelcomeHistory(uuid: UUID): Map<String, SelectionHistory> {
        val history = mutableMapOf<String, SelectionHistory>()
        welcomeQuery.let { statement ->
            statement.setString(1, uuid.toString())
            statement.executeQuery().use { rows ->
                while (rows.next()) {
                    val context = rows.getString("context")
                    try {
                        history[context] = SelectionHistory(
                            SelectionStrategy.valueOf(rows.getString("strategy")),
                            rows.getString("previous_id"),
                            rows.getString("sequence_after_id"),
                            Json.decodeFromString<Set<String>>(rows.getString("visited")),
                            rows.getLong("draws"),
                        )
                    } catch (error: IllegalArgumentException) {
                        logger.warning("Skipping invalid Welcome history for $uuid at $context: ${error.message}")
                    }
                }
            }
        }
        return history
    }

    override fun close() {
        connection.use {
            statements.forEach { it.close() }
        }
    }

    private val preferenceQuery by statement("SELECT * FROM playerinfo WHERE uuid = ?;")

    private fun getPlayerInfo(uuid: UUID): PlayerInfo? {
        return preferenceQuery.let { statement ->
            statement.setString(1, uuid.toString())

            statement.executeQuery().use ResultSet@{ resultSet ->
                if (!resultSet.next()) {
                    return@ResultSet null
                }

                return@ResultSet PlayerInfo(
                    uuid = uuid,
                    isSidebarEnabled = resultSet.getBoolean("is_sidebar_enabled"),
                    isPlayerListEnabled = resultSet.getBoolean("is_player_list_enabled"),
                    isWelcomeTitleEnabled = resultSet.getBoolean("is_welcome_title_enabled"),
                    isWelcomeActionbarEnabled = resultSet.getBoolean("is_welcome_actionbar_enabled"),
                    isBackgroundActionbarEnabled = resultSet.getBoolean("is_background_actionbar_enabled"),
                    isBossBarEnabled = resultSet.getBoolean("is_boss_bar_enabled"),
                )
            }
        }
    }

    private val preferenceChange by statement(
        """
        INSERT OR REPLACE INTO playerinfo (
            is_sidebar_enabled, is_player_list_enabled, is_welcome_title_enabled,
            is_welcome_actionbar_enabled, is_background_actionbar_enabled, is_boss_bar_enabled, uuid
        ) VALUES (?, ?, ?, ?, ?, ?, ?)
        """.trimIndent(),
    )

    override fun savePreferences(player: String, preferences: PlayerInfo) = saves.preferences.persist {
        require(player == preferences.uuid.toString())
        preferenceChange.let { statement ->
            statement.setBoolean(1, preferences.isSidebarEnabled)
            statement.setBoolean(2, preferences.isPlayerListEnabled)
            statement.setBoolean(3, preferences.isWelcomeTitleEnabled)
            statement.setBoolean(4, preferences.isWelcomeActionbarEnabled)
            statement.setBoolean(5, preferences.isBackgroundActionbarEnabled)
            statement.setBoolean(6, preferences.isBossBarEnabled)
            statement.setString(7, player)
            check(statement.executeUpdate() == 1) { "Preferences were not saved" }
        }
    }
}
