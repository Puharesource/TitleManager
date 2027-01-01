package dev.tarkan.titlemanager.bukkit.storage

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement

/** Open on the owning worker. Close partial connections if schema creation or import fails. */
internal fun openDatabase(dataFolder: File, initialize: Connection.() -> Unit): Connection {
    Class.forName("org.sqlite.JDBC")
    val file = dataFolder.resolve("data/titlemanager.sqlite")
    Files.createDirectories(file.parentFile.toPath())
    val connection = DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}")
    try {
        connection.createStatement().use { it.executeUpdate("CREATE TABLE IF NOT EXISTS imports (source TEXT PRIMARY KEY)") }
        connection.initialize()
        return connection
    } catch (failure: Throwable) {
        runCatching { connection.close() }.onFailure(failure::addSuppressed)
        throw failure
    }
}

/** Commit this source's marker with its rows. Import from a complete snapshot, including on retry. */
internal fun Connection.importOnce(
    source: File,
    snapshot: (File, File) -> Unit = { from, to -> Files.copy(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING) },
    read: Connection.(File) -> Unit,
) {
    if (!source.exists()) return
    autoCommit = false
    try {
        val claimed = prepareStatement("INSERT OR IGNORE INTO imports (source) VALUES (?)").use {
            it.setString(1, source.name)
            it.executeUpdate() == 1
        }
        if (claimed) read(source.backup(snapshot))
        commit()
    } catch (failure: Throwable) {
        runCatching { rollback() }.onFailure(failure::addSuppressed)
        throw failure
    }
    autoCommit = true
}

private fun File.backup(snapshot: (File, File) -> Unit): File {
    require(isFile) { "Expected a file at $absolutePath" }
    val directory = Files.createDirectories(parentFile.resolve("data/backups").toPath())
    val temp = Files.createTempFile(directory, "$name-", ".tmp")
    try {
        snapshot(this, temp.toFile())
        var target = directory.resolve(name)
        var attempt = 1
        while (Files.exists(target)) {
            if (Files.mismatch(temp, target) == -1L) return target.toFile()
            target = directory.resolve("$name.${attempt++}")
        }
        return Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE).toFile()
    } finally {
        Files.deleteIfExists(temp)
    }
}

/** A skipped insert is valid only when a previously saved row already owns the same key. */
internal fun PreparedStatement.saveOrVerify(importing: Boolean, query: String, bindKey: PreparedStatement.() -> Unit) {
    if (executeUpdate() != 0) return
    check(importing) { "Expected to save a row" }
    connection.prepareStatement(query).use { lookup ->
        lookup.bindKey()
        lookup.executeQuery().use { check(it.next()) { "Incomplete import: no row for the skipped key" } }
    }
}
