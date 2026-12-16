package dev.tarkan.titlemanager.bukkit.concurrency

import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.Closeable
import java.util.concurrent.Executor

class CoroutineScopeManager(
    plugin: TitleManagerPlugin,
    val context: CoroutineDispatcher,
    exceptionHandler: CoroutineExceptionHandler? = null
) : Closeable {
    private val handler = exceptionHandler ?: EmptyCoroutineContext
    private val syncJob = SupervisorJob()
    private val asyncJob = SupervisorJob()

    val syncContext = BukkitBatch(plugin.server.scheduler.getMainThreadExecutor(plugin)).asCoroutineDispatcher()

    val syncScope = CoroutineScope(syncJob + syncContext + handler)
    val scope = CoroutineScope(asyncJob + context + handler)

    internal val deadlines = HudDeadlines(scope, plugin::elapsedMilliseconds)

    inline fun <T> run(concurrencyType: ConcurrencyType, crossinline body: suspend CoroutineScope.() -> T) {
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

// Each coroutine dispatch still runs on Bukkit, with its own cancellation and context.
// Freeze the batch at the start of the callback so a busy producer cannot monopolize a tick.
private class BukkitBatch(private val bukkit: Executor) : Executor {
    private var pending = mutableListOf<Runnable>()

    @Synchronized
    override fun execute(command: Runnable) {
        if (pending.isEmpty()) bukkit.execute {
            val batch = synchronized(this) {
                pending.also { pending = mutableListOf() }
            }
            batch.forEach { it.run() }
        }
        pending.add(command)
    }
}
