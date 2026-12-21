package dev.tarkan.titlemanager.bukkit.storage

import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.storage.schema.PlayerInfo
import dev.tarkan.titlemanager.selection.SelectionHistory
import dev.tarkan.titlemanager.selection.SelectionStrategy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.bukkit.entity.Player
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.Lock
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

class SqlitePlayerStorage(private val plugin: TitleManagerPlugin) : PlayerStorage {
    private val databaseFile: File = File(plugin.dataFolder, "playerinfo.sqlite")

    private val connection: Connection
    private val insertPlayerSql: String
    private val connectionLock: Lock = ReentrantLock()

    private val cache: MutableMap<UUID, PlayerInfo> = mutableMapOf()

    // Order writes and subsequent pre-login reads without doing SQLite work on the server thread.
    private val playerIo = Dispatchers.IO.limitedParallelism(1)
    private val pending = SupervisorJob()
    private val writes = CoroutineScope(playerIo + pending)
    private data class Visit(val uuid: UUID, val context: String)
    private val changes = linkedMapOf<Visit, SelectionHistory>()
    private var draining = false
    private val histories = ConcurrentHashMap<UUID, MutableMap<String, SelectionHistory>>()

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

    override fun get(player: Player) = get(player.uniqueId)

    override fun get(uuid: UUID): PlayerInfo = cache[uuid] ?: throw IllegalArgumentException("UUID '$uuid' doesn't exist in cache")

    override suspend fun load(uuid: UUID): PlayerInfo {
        val playerInfo = getOrCreatePlayerInfo(uuid)

        cache[uuid] = playerInfo

        return playerInfo
    }

    override fun welcomeHistory(uuid: UUID, context: String) = histories[uuid]?.get(context)

    override fun recordWelcome(uuid: UUID, context: String, history: SelectionHistory) {
        val player = histories[uuid] ?: return
        if (player.put(context, history) == history) return
        // The serialized dispatcher also runs pre-login reads. Queue a single drain
        // before any reconnect can read, retaining only the newest choice per key.
        synchronized(changes) {
            changes[Visit(uuid, context)] = history
            if (draining) return
            draining = true
            writes.launch { drainChanges() }
        }
    }

    private fun drainChanges() {
        while (true) {
            val (visit, history) = synchronized(changes) {
                val key = changes.keys.firstOrNull()
                if (key == null) {
                    draining = false
                    return
                }
                key to changes.remove(key)!!
            }
            val (uuid, context) = visit
            try {
                connectionLock.withLock {
                    connection.prepareStatement(
                        "INSERT OR REPLACE INTO welcome_history " +
                            "(uuid, context, strategy, previous_id, sequence_after_id, visited, draws) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    ).use { statement ->
                        statement.setString(1, uuid.toString())
                        statement.setString(2, context)
                        statement.setString(3, history.strategy.name)
                        statement.setString(4, history.previousId)
                        statement.setString(5, history.sequenceAfterId)
                        statement.setString(6, Json.encodeToString(history.visitedIds))
                        statement.setLong(7, history.seededDraws)
                        statement.executeUpdate()
                    }
                }
            } catch (error: Exception) {
                plugin.logger.warning("Cannot save Welcome history for $uuid at $context: ${error.message}")
            }
        }
    }

    private fun loadWelcomeHistory(uuid: UUID) {
        val history = ConcurrentHashMap<String, SelectionHistory>()
        connection.prepareStatement("SELECT * FROM welcome_history WHERE uuid = ?").use { statement ->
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
                        plugin.logger.warning("Skipping invalid Welcome history for $uuid at $context: ${error.message}")
                    }
                }
            }
        }
        histories[uuid] = history
    }

    override fun unload(uuid: UUID) {
        histories.remove(uuid)
        cache.remove(uuid)
    }

    override suspend fun setBossBarEnabled(uuid: UUID, enabled: Boolean) {
        connectionLock.withLock {
            connection.prepareStatement("UPDATE playerinfo SET is_boss_bar_enabled = ? WHERE uuid = ?;").use { statement ->
                statement.setBoolean(1, enabled)
                statement.setString(2, uuid.toString())
                statement.executeUpdate()
            }
        }
        cache[uuid] = get(uuid).copy(isBossBarEnabled = enabled)
    }

    override suspend fun setSidebarEnabled(uuid: UUID, enabled: Boolean) {
        cache[uuid] = get(uuid).copy(isSidebarEnabled = enabled)

        connectionLock.withLock {
            connection.prepareStatement("UPDATE playerinfo SET is_sidebar_enabled = ? WHERE uuid = ?;").use { statement ->
                statement.setBoolean(1, enabled)
                statement.setString(2, uuid.toString())

                statement.executeUpdate()
            }
        }
    }

    override suspend fun setPlayerListEnabled(uuid: UUID, enabled: Boolean) {
        cache[uuid] = get(uuid).copy(isPlayerListEnabled = enabled)

        connectionLock.withLock {
            connection.prepareStatement("UPDATE playerinfo SET is_player_list_enabled = ? WHERE uuid = ?;").use { statement ->
                statement.setBoolean(1, enabled)
                statement.setString(2, uuid.toString())

                statement.executeUpdate()
            }
        }
    }

    override suspend fun setWelcomeTitleEnabled(uuid: UUID, enabled: Boolean) {
        cache[uuid] = get(uuid).copy(isWelcomeTitleEnabled = enabled)

        connectionLock.withLock {
            connection.prepareStatement("UPDATE playerinfo SET is_welcome_title_enabled = ? WHERE uuid = ?;").use { statement ->
                statement.setBoolean(1, enabled)
                statement.setString(2, uuid.toString())

                statement.executeUpdate()
            }
        }
    }

    override suspend fun setWelcomeActionbarEnabled(uuid: UUID, enabled: Boolean) {
        cache[uuid] = get(uuid).copy(isWelcomeActionbarEnabled = enabled)

        connectionLock.withLock {
            connection.prepareStatement("UPDATE playerinfo SET is_welcome_actionbar_enabled = ? WHERE uuid = ?;").use { statement ->
                statement.setBoolean(1, enabled)
                statement.setString(2, uuid.toString())

                statement.executeUpdate()
            }
        }
    }

    override suspend fun setBackgroundActionbarEnabled(uuid: UUID, enabled: Boolean) {
        cache[uuid] = get(uuid).copy(isBackgroundActionbarEnabled = enabled)

        connectionLock.withLock {
            connection.prepareStatement("UPDATE playerinfo SET is_background_actionbar_enabled = ? WHERE uuid = ?;").use { statement ->
                statement.setBoolean(1, enabled)
                statement.setString(2, uuid.toString())

                statement.executeUpdate()
            }
        }
    }

    override fun close() {
        pending.complete()
        runBlocking { pending.join() }
        connection.close()
    }

    private suspend fun getOrCreatePlayerInfo(uuid: UUID): PlayerInfo = withContext(playerIo) {
        connectionLock.withLock {
            loadWelcomeHistory(uuid)
            var playerInfo = getPlayerInfo(uuid)

            if (playerInfo == null) {
                playerInfo = PlayerInfo(uuid = uuid)

                insertPlayerInfo(playerInfo)
            }

            playerInfo
        }
    }

    private fun getPlayerInfo(uuid: UUID): PlayerInfo? {
        return connection.prepareStatement("SELECT * FROM playerinfo WHERE uuid = ?;").use { statement ->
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

    private fun insertPlayerInfo(playerInfo: PlayerInfo) {
        connection.prepareStatement(insertPlayerSql).use { statement ->
            statement.setString(1, playerInfo.uuid.toString())
            statement.setBoolean(2, playerInfo.isSidebarEnabled)
            statement.setBoolean(3, playerInfo.isPlayerListEnabled)
            statement.setBoolean(4, playerInfo.isWelcomeTitleEnabled)
            statement.setBoolean(5, playerInfo.isWelcomeActionbarEnabled)
            statement.setBoolean(6, playerInfo.isBackgroundActionbarEnabled)

            statement.executeUpdate()
        }
    }

    private fun updatePlayerInfo(playerInfo: PlayerInfo) {
        connection.prepareStatement("UPDATE playerinfo SET is_sidebar_enabled = ?, is_player_list_enabled = ?, is_welcome_title_enabled = ?, is_welcome_actionbar_enabled = ?, is_background_actionbar_enabled = ? WHERE uuid = ?;").use { statement ->
            statement.setBoolean(1, playerInfo.isSidebarEnabled)
            statement.setBoolean(2, playerInfo.isPlayerListEnabled)
            statement.setBoolean(3, playerInfo.isWelcomeTitleEnabled)
            statement.setBoolean(4, playerInfo.isWelcomeActionbarEnabled)

            statement.setBoolean(5, playerInfo.isBackgroundActionbarEnabled)
            statement.setString(6, playerInfo.uuid.toString())
            statement.executeUpdate()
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
        val createStatement = requireNotNull(plugin.getResource("Schema/SQLite/create_database.sql")) {
            "Missing SQLite schema resource"
        }.reader().use { it.readText() }

        connectionLock.withLock {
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
