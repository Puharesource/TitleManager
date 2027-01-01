package dev.tarkan.titlemanager.bukkit.concurrency

import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.bukkit.Bukkit
import java.io.Closeable
import java.util.concurrent.Executor
import kotlin.coroutines.Continuation
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

class CoroutineScopeManager(
    plugin: TitleManagerPlugin,
    val context: CoroutineDispatcher,
    exceptionHandler: CoroutineExceptionHandler? = null,
) : Closeable {
    private val handler = exceptionHandler ?: EmptyCoroutineContext
    private val syncJob = SupervisorJob()
    private val asyncJob = SupervisorJob()

    private val mainThread = Executor { plugin.server.scheduler.runTask(plugin, it) }
    private val batch = BukkitBatch(plugin, mainThread)
    val syncContext = mainThread.asCoroutineDispatcher()

    internal suspend fun <T> onMain(action: suspend () -> T) = batch.call(action)

    val syncScope = CoroutineScope(syncJob + syncContext + handler)
    val scope = CoroutineScope(asyncJob + context + handler)

    internal val deadlines = HudDeadlines(scope, plugin::elapsedMilliseconds)

    inline fun run(concurrencyType: ConcurrencyType, crossinline body: suspend CoroutineScope.() -> Unit) {
        when (concurrencyType) {
            ConcurrencyType.UNDEFINED -> runBlocking {
                body()
            }

            ConcurrencyType.SYNC -> syncScope.launch {
                body()
            }

            ConcurrencyType.ASYNC -> scope.launch {
                body()
            }
        }
    }

    override fun close() {
        syncScope.cancel("TitleManager disabled")
        scope.cancel("TitleManager disabled")
        (context as? AutoCloseable)?.close()
    }
}

// Enqueue the operation before entering Bukkit's dispatcher. This lets a
// replacement unlink its obsolete work without ever running a Bukkit
// continuation on a worker, even during cancellation.
private class BukkitBatch(
    private val plugin: TitleManagerPlugin,
    private val bukkit: Executor,
) : CoroutineDispatcher() {

    // A full 100-player Sidebar and Player list can submit 1,700 operations.
    // Suspend excess producers in their own sessions, never block Bukkit.
    private val slots = Semaphore(2048)
    private var pending = linkedSetOf<Runnable>()
    private var scheduled = false

    override fun isDispatchNeeded(context: CoroutineContext) = !Bukkit.isPrimaryThread()
    override fun dispatch(context: CoroutineContext, block: Runnable) = bukkit.execute(block)

    suspend fun <T> call(action: suspend () -> T): T {
        if (Bukkit.isPrimaryThread()) return action()
        return slots.withPermit { submit(action) }
    }

    private suspend fun <T> submit(action: suspend () -> T): T = suspendCancellableCoroutine { caller ->
        val command = Runnable {
            if (caller.isActive) {
                action.startCoroutine(Continuation(caller.context + this) { caller.resumeWith(it) })
            }
        }
        enqueue(command)
        caller.invokeOnCancellation { remove(command) }
    }

    @Synchronized
    private fun remove(command: Runnable) {
        if (pending.remove(command)) plugin.hudObserver?.pendingHandoffs(pending.size)
    }

    @Synchronized
    private fun enqueue(command: Runnable) {
        pending.add(command)
        plugin.hudObserver?.pendingHandoffs(pending.size)
        if (scheduled) return
        scheduled = true
        try {
            // Even a submission during Bukkit's current heartbeat waits for
            // the next tick. A single tick cannot consume successive batches.
            plugin.server.scheduler.runTaskLater(plugin, Runnable(::drain), 1L)
        } catch (rejected: RuntimeException) {
            scheduled = false
            remove(command)
            throw rejected
        }
    }

    private fun drain() {
        val batch = synchronized(this) {
            scheduled = false
            plugin.hudObserver?.pendingHandoffs(0)
            pending.also { pending = linkedSetOf() }
        }
        batch.forEach { it.run() }
    }
}
