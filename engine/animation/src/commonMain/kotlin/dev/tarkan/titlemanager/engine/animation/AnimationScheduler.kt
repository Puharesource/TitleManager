package dev.tarkan.titlemanager.engine.animation

import dev.tarkan.titlemanager.engine.text.RichText

/** Call once with the actual host time, including any stall. */
fun interface AnimationWake {
    fun resume(nowMillis: Long)
}

/**
 * Borrowed host scheduler. Queue one asynchronous wake at or after the absolute deadline.
 * Serialize callbacks with engine access. Closing the returned handle cancels only this wake.
 */
fun interface AnimationScheduler {
    fun schedule(deadlineMillis: Long, wake: AnimationWake): AutoCloseable
}

fun interface FrameSink {
    fun display(content: RichText)
}

/**
 * A deterministic host for tests and previews. Each advance represents one host turn.
 * No sleeping or background jobs. Overdue wakes see the new time, in registration order.
 */
class ManualAnimationScheduler : AnimationScheduler {
    private val pending = mutableSetOf<Task>()
    private var nowMillis = 0L

    private class Task(val deadline: Long, val wake: AnimationWake)

    val pendingCount: Int get() = pending.size

    override fun schedule(deadlineMillis: Long, wake: AnimationWake): AutoCloseable {
        require(deadlineMillis > nowMillis) { "Schedule a future deadline." }
        val task = Task(deadlineMillis, wake)
        pending.add(task)
        return AutoCloseable { pending.remove(task) }
    }

    fun advanceTo(nowMillis: Long) {
        require(nowMillis >= this.nowMillis) { "Cannot rewind the scheduler." }
        this.nowMillis = nowMillis
        if (pending.isEmpty()) return
        pending.filter { it.deadline <= nowMillis }.forEachIsolated { task ->
            if (pending.remove(task)) task.wake.resume(nowMillis)
        }
    }
}

// Give every independent task its turn before reporting host failures.
internal inline fun <T> Iterable<T>.forEachIsolated(action: (T) -> Unit) {
    var failure: Exception? = null
    for (item in this) {
        try {
            action(item)
        } catch (error: Exception) {
            val first = failure
            if (first == null) failure = error else first.addSuppressed(error)
        }
    }
    failure?.let { throw it }
}
