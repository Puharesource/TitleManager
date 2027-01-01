package dev.tarkan.titlemanager.bukkit.storage

import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.Statement

internal fun Connection.initializePlayers(folder: File) {
    val schema = requireNotNull(SqlitePlayerStore::class.java.getResourceAsStream("/Schema/SQLite/create_database.sql"))
    createStatement().use { it.executeUpdate(schema.reader().use { reader -> reader.readText() }) }
    var attached = false
    importOnce(folder.resolve("playerinfo.sqlite"), ::snapshotPlayers) { backup ->
        prepareStatement("ATTACH DATABASE ? AS legacy").use {
            it.setString(1, backup.absolutePath)
            it.execute()
        }
        attached = true
        createStatement().use { sql ->
            sql.importPreferences()
            if (sql.columns("welcome_history").isNotEmpty()) {
                val fields = "uuid, context, strategy, previous_id, sequence_after_id, visited, draws"
                sql.copyRows("welcome_history", fields, fields, "uuid, context")
            }
        }
    }
    if (attached) createStatement().use { it.execute("DETACH DATABASE legacy") }
}

// Include committed WAL pages without copying an inconsistent database and sidecars.
private fun snapshotPlayers(source: File, backup: File) {
    DriverManager.getConnection("jdbc:sqlite:${source.absolutePath}").use { db ->
        db.prepareStatement("VACUUM INTO ?").use {
            it.setString(1, backup.absolutePath)
            it.execute()
        }
    }
}

private fun Statement.columns(table: String) = executeQuery("PRAGMA legacy.table_info($table)").use { result ->
    buildSet {
        while (result.next()) add(result.getString("name"))
    }
}

private fun Statement.importPreferences() {
    val columns = columns("playerinfo")
    val sidebar = if ("is_sidebar_enabled" in columns) "is_sidebar_enabled" else "scoreboard_toggled"
    val optional = listOf(
        "is_player_list_enabled",
        "is_welcome_title_enabled",
        "is_welcome_actionbar_enabled",
        "is_background_actionbar_enabled",
        "is_boss_bar_enabled",
    )
    val fields = "uuid, is_sidebar_enabled, " + optional.joinToString()
    val values = "uuid, $sidebar, " + optional.joinToString { if (it in columns) it else "1" }
    copyRows("playerinfo", fields, values, "uuid")
}

private fun Statement.copyRows(table: String, fields: String, values: String, keys: String) {
    // Older tables can lack a primary key. Keep the first choice, as the 2.3.6 lookup did.
    executeUpdate("INSERT INTO $table ($fields) SELECT $values FROM legacy.$table WHERE true ON CONFLICT ($keys) DO NOTHING")
    executeQuery("SELECT $keys FROM legacy.$table EXCEPT SELECT $keys FROM $table LIMIT 1").use {
        check(!it.next()) { "Incomplete playerinfo.sqlite import for $table" }
    }
}
