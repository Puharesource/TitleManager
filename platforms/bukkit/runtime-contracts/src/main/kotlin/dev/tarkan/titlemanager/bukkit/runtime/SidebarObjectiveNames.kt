package dev.tarkan.titlemanager.bukkit.runtime

import java.math.BigInteger
import java.util.Random

/** Fresh names keep independent senders from claiming the same client objective. */
object SidebarObjectiveNames {
    private val source = ThreadLocal.withInitial { Random() }

    fun next(): String = BigInteger(80, source.get()).toString(32)

    fun nextDirect(): String = "tm" + BigInteger(50, source.get()).toString(32)

    /** Scope a reproducible sequence to a single main-thread run. */
    fun <T> withSeed(seed: Long, action: () -> T): T {
        val previous = source.get()
        source.set(Random(seed))
        return try {
            action()
        } finally {
            source.set(previous)
        }
    }
}
