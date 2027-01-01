package dev.tarkan.titlemanager.minecraft.storage

import dev.tarkan.titlemanager.ExperimentalTitleManagerApi
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.function.Consumer
import java.util.function.Supplier

/** Serializes access to a player store independently of server ticks. */
@ExperimentalTitleManagerApi
class PlayerPersistence<P : Any, H : Any> private constructor(
    open: Supplier<PlayerStore<P, H>>,
    private val owned: Boolean,
    private val onFailure: Consumer<Exception>,
) : AutoCloseable {
    @Volatile
    private var worker: Thread? = null
    private val io = ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS, LinkedBlockingQueue(LIMIT + 1)) { task ->
        Thread(task, "TitleManager storage").also { worker = it }
    }
    private val store = try {
        CompletableFuture.supplyAsync(open, io).join()
    } catch (failure: CompletionException) {
        stopWorker()
        throw failure.cause ?: failure
    }

    private data class Key(val player: String, val context: String?)
    private val pending = mutableMapOf<Key, Runnable>()
    private var closing: CompletableFuture<Void>? = null

    /** Reads follow all previously accepted changes, including changes just before disconnect. */
    @Synchronized
    fun load(player: String): CompletableFuture<PlayerData<P, H>> {
        requireCapacity()
        val result = CompletableFuture.supplyAsync({ store.load(player) }, io)
        // No subsequent change may replace a write observed by this read.
        pending.clear()
        return result
    }

    fun savePreferences(player: String, preferences: P) = write(Key(player, null)) {
        store.savePreferences(player, preferences)
    }

    fun saveWelcome(player: String, context: String, history: H) = write(Key(player, context)) {
        store.saveWelcome(player, context, history)
    }

    @Synchronized
    private fun write(key: Key, save: () -> Unit) {
        check(!io.isShutdown) { "Player storage is closed" }
        pending.remove(key)?.let(io::remove)
        requireCapacity()
        val change = object : Runnable {
            override fun run() {
                synchronized(this@PlayerPersistence) { pending.remove(key, this) }
                try {
                    save()
                } catch (error: Exception) {
                    onFailure.accept(error)
                }
            }
        }
        io.execute(change)
        pending[key] = change
    }

    // Reserve the final queue slot for close, even when back pressure rejects new changes.
    private fun requireCapacity() {
        check(!io.isShutdown) { "Player storage is closed" }
        if (io.queue.size >= LIMIT) throw RejectedExecutionException("Player storage queue full")
    }

    /**
     * Drain accepted writes and release this worker. Only owned stores are closed.
     * Call from the host. A synchronous callback on this worker cannot wait for itself.
     */
    override fun close() {
        check(Thread.currentThread() !== worker) { "Close player storage from outside its worker" }
        val closed = synchronized(this) {
            closing ?: CompletableFuture.runAsync({ if (owned) store.close() }, io).also {
                closing = it
                io.shutdown()
            }
        }
        // Preserve the interrupt flag without discarding accepted writes.
        try {
            closed.join()
        } finally {
            stopWorker()
        }
    }

    private fun stopWorker() {
        io.shutdown()
        var interrupted = false
        while (!io.isTerminated) {
            try {
                io.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS)
            } catch (_: InterruptedException) {
                interrupted = true
            }
        }
        if (interrupted) Thread.currentThread().interrupt()
    }

    @ExperimentalTitleManagerApi
    companion object {
        private const val LIMIT = 4096

        /** Open on the worker before returning. The supplier cleans up partial construction on failure. */
        @JvmStatic
        fun <P : Any, H : Any> owned(open: Supplier<PlayerStore<P, H>>, onFailure: Consumer<Exception>): PlayerPersistence<P, H> = PlayerPersistence(open, true, onFailure)

        /** Leave the host's store open, including after failed initialization of the host. */
        @JvmStatic
        fun <P : Any, H : Any> borrowed(store: PlayerStore<P, H>, onFailure: Consumer<Exception>): PlayerPersistence<P, H> = PlayerPersistence({ store }, false, onFailure)
    }
}
