package dev.tarkan.titlemanager.bukkit.storage

import dev.tarkan.titlemanager.bukkit.storage.schema.PlayerInfo
import dev.tarkan.titlemanager.minecraft.storage.PlayerData
import dev.tarkan.titlemanager.minecraft.storage.PlayerStore
import dev.tarkan.titlemanager.selection.SelectionHistory
import dev.tarkan.titlemanager.selection.SelectionStrategy
import kotlinx.serialization.json.Json
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.util.UUID
import java.util.logging.Logger

internal class SqlitePlayerStore(private val databaseFile: File, private val logger: Logger) : PlayerStore<PlayerInfo, SelectionHistory> {
    private val connection: Connection
    private val insertPlayerSql: String
    private val statements = mutableListOf<PreparedStatement>()

    // One worker owns the connection, so each fixed query needs just one statement.
    private fun statement(sql: String) = lazy(LazyThreadSafetyMode.NONE) {
        connection.prepareStatement(sql).also(statements::add)
    }

    init {
        Class.forName("org.sqlite.JDBC")

        ensureDatabaseFile()
        connection = DriverManager.getConnection("jdbc:sqlite:${databaseFile.absolutePath}")
        val columns: Set<String>
        try {
            // Adding the Sidebar column and copying its values must succeed together.
            connection.autoCommit = false
            columns = createDatabaseSchema()
            connection.commit()
            connection.autoCommit = true
        } catch (failure: Throwable) {
            runCatching { connection.rollback() }.onFailure(failure::addSuppressed)
            runCatching { connection.close() }.onFailure(failure::addSuppressed)
            throw failure
        }

        // 2.3.6 requires the old column even after migration. Reuse the Sidebar binding
        // for new rows, but never read the old preference again after the first upgrade.
        val legacy = "scoreboard_toggled" in columns
        insertPlayerSql = """
            INSERT INTO playerinfo (
                uuid, is_sidebar_enabled, is_player_list_enabled, is_welcome_title_enabled,
                is_welcome_actionbar_enabled, is_background_actionbar_enabled${if (legacy) ", scoreboard_toggled" else ""}
            ) VALUES (?1, ?2, ?3, ?4, ?5, ?6${if (legacy) ", ?2" else ""})
        """.trimIndent()
    }

    override fun load(player: String): PlayerData<PlayerInfo, SelectionHistory> {
        val uuid = UUID.fromString(player)
        val info = getPlayerInfo(uuid) ?: PlayerInfo(uuid).also(::insertPlayerInfo)
        return PlayerData(info, loadWelcomeHistory(uuid))
    }

    private val welcomeChange by statement(
        "INSERT OR REPLACE INTO welcome_history " +
            "(uuid, context, strategy, previous_id, sequence_after_id, visited, draws) VALUES (?, ?, ?, ?, ?, ?, ?)",
    )

    override fun saveWelcome(player: String, context: String, history: SelectionHistory) {
        welcomeChange.let { statement ->
            statement.setString(1, player)
            statement.setString(2, context)
            statement.setString(3, history.strategy.name)
            statement.setString(4, history.previousId)
            statement.setString(5, history.sequenceAfterId)
            statement.setString(6, Json.encodeToString(history.visitedIds))
            statement.setLong(7, history.seededDraws)
            statement.executeUpdate()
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

    private val newPlayer by statement(insertPlayerSql)

    private fun insertPlayerInfo(playerInfo: PlayerInfo) {
        newPlayer.let { statement ->
            statement.setString(1, playerInfo.uuid.toString())
            statement.setBoolean(2, playerInfo.isSidebarEnabled)
            statement.setBoolean(3, playerInfo.isPlayerListEnabled)
            statement.setBoolean(4, playerInfo.isWelcomeTitleEnabled)
            statement.setBoolean(5, playerInfo.isWelcomeActionbarEnabled)
            statement.setBoolean(6, playerInfo.isBackgroundActionbarEnabled)

            statement.executeUpdate()
        }
    }

    private val preferenceChange by statement(
        """
        UPDATE playerinfo SET is_sidebar_enabled = ?, is_player_list_enabled = ?, is_welcome_title_enabled = ?,
            is_welcome_actionbar_enabled = ?, is_background_actionbar_enabled = ?, is_boss_bar_enabled = ?
        WHERE uuid = ?
        """.trimIndent(),
    )

    override fun savePreferences(player: String, preferences: PlayerInfo) {
        require(player == preferences.uuid.toString())
        preferenceChange.let { statement ->
            statement.setBoolean(1, preferences.isSidebarEnabled)
            statement.setBoolean(2, preferences.isPlayerListEnabled)
            statement.setBoolean(3, preferences.isWelcomeTitleEnabled)
            statement.setBoolean(4, preferences.isWelcomeActionbarEnabled)
            statement.setBoolean(5, preferences.isBackgroundActionbarEnabled)
            statement.setBoolean(6, preferences.isBossBarEnabled)
            statement.setString(7, player)
            check(statement.executeUpdate() > 0) { "Missing player $player" }
        }
    }

    private fun ensureDatabaseFile() {
        val parentFile = databaseFile.parentFile

        if (parentFile != null && !parentFile.exists() && !parentFile.mkdirs()) {
            error("Unable to create database directory '${parentFile.absolutePath}'")
        }

        if (databaseFile.exists()) {
            if (!databaseFile.isFile) {
                error("Database path '${databaseFile.absolutePath}' is not a file")
            }

            return
        }

        if (!databaseFile.createNewFile()) {
            error("Unable to create database file '${databaseFile.absolutePath}'")
        }
    }

    private fun createDatabaseSchema(): Set<String> {
        val createStatement = requireNotNull(javaClass.getResourceAsStream("/Schema/SQLite/create_database.sql")) {
            "Missing SQLite schema resource"
        }.reader().use { it.readText() }

        connection.createStatement().use { statement ->
            statement.executeUpdate(createStatement)
            statement.executeUpdate(
                """
                CREATE TABLE IF NOT EXISTS welcome_history (
                    uuid TEXT NOT NULL, context TEXT NOT NULL, strategy TEXT NOT NULL,
                    previous_id TEXT, sequence_after_id TEXT, visited TEXT NOT NULL,
                    draws INTEGER NOT NULL, PRIMARY KEY (uuid, context)
                )
                """.trimIndent(),
            )
        }
        val columns = playerInfoColumns()
        migratePlayerInfoSchema(columns)
        return columns
    }

    private fun migratePlayerInfoSchema(columns: Set<String>) {
        if ("scoreboard_toggled" in columns && "is_sidebar_enabled" !in columns) {
            addBooleanColumn("is_sidebar_enabled")
            connection.createStatement().use { statement ->
                statement.executeUpdate("UPDATE playerinfo SET is_sidebar_enabled = scoreboard_toggled;")
            }
        }

        for (column in listOf("is_player_list_enabled", "is_welcome_title_enabled", "is_welcome_actionbar_enabled", "is_background_actionbar_enabled", "is_boss_bar_enabled")) {
            if (column !in columns) {
                addBooleanColumn(column)
            }
        }
    }

    private fun playerInfoColumns(): Set<String> = connection.createStatement().use { statement ->
        statement.executeQuery("PRAGMA table_info(playerinfo);").use { resultSet ->
            buildSet {
                while (resultSet.next()) {
                    add(resultSet.getString("name"))
                }
            }
        }
    }

    private fun addBooleanColumn(columnName: String) {
        connection.createStatement().use { statement ->
            statement.executeUpdate("ALTER TABLE playerinfo ADD COLUMN $columnName INTEGER NOT NULL DEFAULT 1;")
        }
    }
}
