@file:JvmName("JavaDurations")

package dev.tarkan.titlemanager.time

import java.time.Duration

/**
 * Convert nonnegative Java durations with whole milliseconds in the signed 64-bit range.
 * From Java use `JavaDurations.toTitleManagerDuration(duration)`.
 */
fun Duration.toTitleManagerDuration(): TitleManagerDuration {
    require(nano % 1_000_000 == 0) { "Duration must be a whole number of milliseconds" }
    return TitleManagerDuration.seconds(seconds) + TitleManagerDuration.milliseconds(nano / 1_000_000L)
}

/**
 * Convert elapsed time with `JavaDurations.toJavaDuration(duration)` from Java.
 * For ticks, call [TitleManagerDuration.toElapsed] first.
 */
fun TitleManagerDuration.toJavaDuration(): Duration = Duration.ofMillis(elapsedMilliseconds())
