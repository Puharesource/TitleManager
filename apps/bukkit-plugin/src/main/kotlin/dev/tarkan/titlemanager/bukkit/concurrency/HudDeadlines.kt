package dev.tarkan.titlemanager.bukkit.concurrency

import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.TreeMap
import kotlin.coroutines.resume

/** One alarm per plugin. A cancelled field releases its continuation even for a distant deadline. */
internal class HudDeadlines(private val scope: CoroutineScope, private val now: () -> Long) {
    private val waits = TreeMap<Long, MutableSet<CancellableContinuation<Unit>>>()
    private var alarm: Job? = null
    private var earliest: Long? = null

    suspend fun await(deadline: Long) = suspendCancellableCoroutine<Unit> { continuation ->
        synchronized(waits) {
            waits.getOrPut(deadline) { linkedSetOf() }.add(continuation)
            arm()
        }
        continuation.invokeOnCancellation {
            synchronized(waits) {
                val group = waits[deadline]
                if (group != null && group.remove(continuation) && group.isEmpty()) {
                    waits.remove(deadline)
                    arm()
                }
            }
        }
    }

    private fun arm() {
        val next = waits.firstEntry()?.key
        if (next == earliest) return
        alarm?.cancel()
        earliest = next
        if (next == null || !scope.isActive) return
        alarm = scope.launch {
            delay(next - now())
            val due = synchronized(waits) {
                if (!isActive) return@launch
                alarm = null
                earliest = null
                val time = now()
                val groups = mutableListOf<MutableSet<CancellableContinuation<Unit>>>()
                while (waits.isNotEmpty() && waits.firstKey() <= time) {
                    groups.add(waits.pollFirstEntry().value)
                }
                arm()
                groups
            }
            // Keep the worker dispatcher and cancellation checks of each original caller.
            for (group in due) for (waiter in group) waiter.resume(Unit)
        }
    }
}
