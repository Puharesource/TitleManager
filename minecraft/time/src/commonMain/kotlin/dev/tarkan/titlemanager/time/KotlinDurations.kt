package dev.tarkan.titlemanager.time

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** Convert a finite, nonnegative Kotlin duration exactly. Reject fractions of a millisecond. */
fun Duration.toTitleManagerDuration(): TitleManagerDuration {
    require(isFinite()) { "Duration must be finite" }
    val millis = inWholeMilliseconds
    require(this == millis.milliseconds) { "Duration must be a whole number of milliseconds" }
    return TitleManagerDuration.milliseconds(millis)
}

/** Convert elapsed time to a finite Kotlin duration. For ticks, call [TitleManagerDuration.toElapsed] first. */
fun TitleManagerDuration.toKotlinDuration(): Duration {
    val result = elapsedMilliseconds().milliseconds
    require(result.isFinite()) { "Duration exceeds the finite kotlin.time.Duration range" }
    return result
}

internal fun TitleManagerDuration.elapsedMilliseconds(): Long {
    require(clock == TitleManagerDuration.Clock.ELAPSED) {
        "Convert ticks with toElapsed(millisecondsPerTick) first"
    }
    return quantity
}
