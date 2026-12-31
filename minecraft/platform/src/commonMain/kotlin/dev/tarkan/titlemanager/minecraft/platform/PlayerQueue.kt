package dev.tarkan.titlemanager.minecraft.platform

import dev.tarkan.titlemanager.ExperimentalTitleManagerApi

internal expect inline fun <T> locked(monitor: Any, action: () -> T): T

/** Run synchronously on the current execution owner of this exact connection. */
@ExperimentalTitleManagerApi
fun interface PlayerTask {
    fun run(player: PlayerConnection)
}

/** A full queue leaves the request with its caller. A stale connection or session cannot accept work again. */
@ExperimentalTitleManagerApi
enum class Submission {
    ACCEPTED,
    STALE,
    FULL,
}

/**
 * One bounded queue per connection. Share it across display owners and close it on disconnect.
 * Producers may submit concurrently. Changes of ownership serialize with delivery on this connection only.
 * Keep callbacks short and never wait for another player's delivery.
 */
@ExperimentalTitleManagerApi
class PlayerQueue(player: PlayerConnection, scheduler: Scheduler, private val capacity: Int) : AutoCloseable {
    init {
        require(capacity > 0) { "Queue capacity must be positive." }
    }

    // Ownership changes take delivery before lock. Producers need only lock, never held over a callback.
    private val delivery = Any()
    private val lock = Any()
    private var connection: PlayerConnection? = player
    private var scheduler: Scheduler? = scheduler
    private var wakeup: Wakeup? = null
    private var handle: AutoCloseable? = null
    private val pending = ArrayDeque<Work>()
    private val sessions = mutableMapOf<Capability<*>, DisplaySession>()

    private enum class Kind { REQUEST, FRAME, END }

    private class Work(val session: DisplaySession?, val task: PlayerTask, val kind: Kind)

    @ExperimentalTitleManagerApi
    inner class DisplaySession internal constructor(private val slot: Capability<*>) : AutoCloseable {
        private var ending = false

        /** Retain each update, including required refreshes, until delivery or invalidation. */
        fun submit(task: PlayerTask): Submission = offer(task, Kind.REQUEST)

        /** Keep only the newest pending animation sample. Read the timeline when the task runs. */
        fun frame(task: PlayerTask): Submission = offer(task, Kind.FRAME)

        /** Queue a final transition. A replacement before delivery cancels that transition. */
        fun end(clear: PlayerTask): Submission = offer(clear, Kind.END)

        private fun offer(task: PlayerTask, kind: Kind): Submission {
            locked(lock) {
                if (sessions[slot] !== this || ending) return Submission.STALE
                if (kind == Kind.FRAME) pending.removeAll { it.session === this && it.kind == Kind.FRAME }
                if (pending.size == capacity) return Submission.FULL
                ending = kind == Kind.END
                pending.addLast(Work(this, task, kind))
            }
            schedule()
            return Submission.ACCEPTED
        }

        /** Invalidate pending work without clearing the client. */
        override fun close() {
            locked(delivery) {
                locked(lock) {
                    if (sessions[slot] !== this) return
                    sessions.remove(slot)
                    pending.removeAll { it.session === this }
                }
            }
        }
    }

    /** Claim one display slot immediately, invalidating the previous session even for identical content. */
    fun replace(slot: Capability<*>): DisplaySession = locked(delivery) {
        locked(lock) {
            check(connection != null) { "Connection closed" }
            sessions[slot]?.close()
            DisplaySession(slot).also { sessions[slot] = it }
        }
    }

    /** Queue explicit requests in order, independently of display replacements. */
    fun submit(task: PlayerTask): Submission {
        locked(lock) {
            if (connection == null) return Submission.STALE
            if (pending.size == capacity) return Submission.FULL
            pending.addLast(Work(null, task, Kind.REQUEST))
        }
        schedule()
        return Submission.ACCEPTED
    }

    private fun schedule() {
        // An inline callback may add work. Return to the host before requesting the next turn.
        var inlineFailure: Throwable? = null
        while (true) {
            val next = locked(lock) {
                if (wakeup != null || pending.isEmpty()) null else Wakeup().also { wakeup = it }
            } ?: break
            try {
                next.start()
            } catch (failure: Throwable) {
                if (locked(lock) { wakeup === next }) {
                    close()
                    throw failure
                }
                // A failed inline delivery already retired its wakeup. Continue accepted work.
                if (inlineFailure == null) inlineFailure = failure
            }
        }
        inlineFailure?.let { throw it }
    }

    private inner class Wakeup : Task {
        fun start() {
            val host = locked(lock) { scheduler } ?: return
            val player = locked(lock) { connection } ?: return
            val scheduled = host.schedule(player, 0, this)
            locked(lock) {
                if (wakeup === this) {
                    handle = scheduled
                    return
                }
            }
            // Disconnect or inline execution raced the scheduler's return.
            scheduled.close()
        }

        override fun run() {
            val player = locked(lock) { connection } ?: return
            // Limit each turn even when producers add more work during delivery.
            val count = locked(lock) {
                if (wakeup !== this) return
                pending.size
            }
            try {
                repeat(count) {
                    locked(delivery) {
                        val work = locked(lock) { pending.removeFirstOrNull() } ?: return
                        if (work.kind == Kind.END) work.session!!.close()
                        work.task.run(player)
                    }
                }
            } finally {
                val deferred = locked(lock) {
                    wakeup = null
                    val registered = handle != null
                    handle = null
                    registered
                }
                // Until start() installs the handle, the scheduling loop is still responsible.
                if (deferred) schedule()
            }
        }
    }

    /** Cancel this connection's wakeup and release all references to the host and player. */
    override fun close() {
        val scheduled = locked(delivery) {
            locked(lock) {
                connection = null
                scheduler = null
                sessions.clear()
                pending.clear()
                wakeup = null
                handle.also { handle = null }
            }
        }
        scheduled?.close()
    }
}
