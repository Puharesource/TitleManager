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

class CoroutineScopeManager(
    plugin: TitleManagerPlugin,
    val context: CoroutineDispatcher,
    exceptionHandler: CoroutineExceptionHandler? = null
) : Closeable {
    private val handler = exceptionHandler ?: EmptyCoroutineContext
    private val syncJob = SupervisorJob()
    private val asyncJob = SupervisorJob()

    val syncContext = plugin.server.scheduler.getMainThreadExecutor(plugin).asCoroutineDispatcher()

    val syncScope = CoroutineScope(syncJob + syncContext + handler)
    val scope = CoroutineScope(asyncJob + context + handler)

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