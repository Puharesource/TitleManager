package dev.tarkan.titlemanager.bukkit.storage

import java.io.File
import java.sql.Connection
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import java.util.concurrent.Executors

/** One connection on one worker. Only the newest pending snapshot per independent key matters. */
internal class SqliteWriter<K, V>(
    folder: File,
    initialize: Connection.() -> Unit,
    private val onFailure: (Exception) -> Unit,
    private val saves: SaveDiagnostics.Category,
    private val write: Connection.(Map<K, V>) -> Unit,
) : AutoCloseable {
    private val io = Executors.newSingleThreadExecutor { Thread(it, "TitleManager SQLite") }
    private val database = try {
        CompletableFuture.supplyAsync({ openDatabase(folder, initialize) }, io).join()
    } catch (failure: CompletionException) {
        io.shutdown()
        throw failure.cause ?: failure
    }

    private var pending = mutableMapOf<K, V>()

    @Synchronized
    fun save(key: K, snapshot: V) {
        check(!io.isShutdown) { "Storage is closed" }
        saves.enqueue {
            if (pending.isEmpty()) io.execute(::flush)
            pending[key] = snapshot
        }
    }

    private fun flush() {
        val batch = synchronized(this) { pending.also { pending = mutableMapOf() } }
        try {
            saves.persist(batch.size) {
                database.autoCommit = false
                database.write(batch)
                database.commit()
            }
        } catch (failure: Exception) {
            runCatching { database.rollback() }.onFailure(failure::addSuppressed)
            onFailure(failure)
        }
    }

    /** Drain even when the thread stopping the plugin is interrupted. */
    override fun close() {
        val closed = synchronized(this) {
            if (io.isShutdown) return
            CompletableFuture.runAsync(database::close, io).also { io.shutdown() }
        }
        // The last task closes the database after all queued writes. shutdown prevents new ones.
        closed.join()
    }
}
