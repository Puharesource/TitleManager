package dev.tarkan.titlemanager.bukkit.integration

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Coalesce only outstanding, identical periodic requests for the same player.
 * Initial applications, replacements and commands always resolve independently.
 */
internal class ExternalPolls(
    private val main: CoroutineDispatcher,
    private val lookup: (String, String) -> String
) {
    private data class Request(val token: String, val deadline: Long)
    private val pending = mutableMapOf<Request, CompletableDeferred<String?>>()

    suspend fun refresh(token: String, provider: String, deadline: Long): String {
        val request = Request(token, deadline)
        while (true) {
            val result = CompletableDeferred<String?>()
            val existing = synchronized(pending) { pending.getOrPut(request) { result } }
            if (existing !== result) {
                existing.await()?.let { return it }
                // The first field disappeared during the handoff. Retry only
                // while this field still belongs to its active session.
                currentCoroutineContext().ensureActive()
                continue
            }
            try {
                val value = withContext(main) { lookup(token, provider) }
                result.complete(value)
                return value
            } catch (failure: Throwable) {
                if (failure !is CancellationException) result.completeExceptionally(failure)
                throw failure
            } finally {
                synchronized(pending) { pending.remove(request) }
                result.complete(null)
            }
        }
    }
}
