package dev.tarkan.titlemanager.bukkit.animation

import dev.tarkan.titlemanager.time.TimedItem
import dev.tarkan.titlemanager.time.Timing
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow

internal class GradientFrames(
    private val colors: List<String>,
    private val text: String,
    private val separator: String,
    timing: Timing?
) {
    private val duration = timing ?: Timing.createStatic(50u)

    private fun frame(offset: Int) = buildString {
        for ((index, c) in text.withIndex()) {
            append(colors[(offset + index) % colors.size])
            append(separator)
            append(c)
        }
    }

    fun cycle(): List<TimedItem<String>>? {
        // A clamped gradient can expand quadratically. Keep streaming large inputs.
        val charsPerFrame = (15L + separator.length) * text.length
        if (charsPerFrame > 1_048_576L / colors.size) return null
        return colors.indices.map { TimedItem(duration, frame(it)) }
    }

    fun play() = flow {
        for (i in colors.indices) {
            emit(TimedItem(Timing.createStatic(50u), frame(i)))
            delay(duration.totalMilliseconds.toLong())
        }
    }
}
