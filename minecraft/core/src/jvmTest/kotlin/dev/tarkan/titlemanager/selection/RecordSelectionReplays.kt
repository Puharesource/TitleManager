package dev.tarkan.titlemanager.selection

import java.io.File

// Record actual JVM histories and continuations so a new random algorithm can still pass on both targets.
fun main(args: Array<String>) {
    File(args.single(), "JvmReplays.kt").printWriter().use { out ->
        out.println("package dev.tarkan.titlemanager.selection")
        out.println("internal val jvmReplays = mapOf(")
        for (strategy in SelectionStrategy.entries) {
            val selector = startRotation(strategy)
            val history = selector.snapshot()
            val next = continueRotation(selector)
            val key = "SelectionStrategy.$strategy"
            out.println(
                "    $key to (SelectionHistory($key, ${history.previousId.literal()}, " +
                    "${history.sequenceAfterId.literal()}, setOf(${history.visitedIds.literals()}), " +
                    "${history.seededDraws}L) to listOf(${next.literals()})),",
            )
        }
        out.println(")")

        val switched = rotation(SelectionStrategy.WEIGHTED)
        switched.restore(startRotation(SelectionStrategy.SHUFFLE).snapshot(), originalEntries)
        out.println("internal val jvmAfterStrategyChange = listOf(${continueRotation(switched).literals()})")
    }
}

// The scenario uses single-letter identifiers.
private fun String?.literal() = this?.let { "\"$it\"" } ?: "null"
private fun Iterable<String>.literals() = joinToString { it.literal() }
