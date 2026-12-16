package dev.tarkan.titlemanager.bukkit.animation

import dev.tarkan.titlemanager.animation.PlaybackClock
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

    fun play(context: Any?, repeat: Boolean = false) =
        playColors(context, repeat, colors.size, duration, ::frame)
}

// Large gradients must stay lazy. Seek by their uniform frame spacing
// without constructing the text of any skipped offsets.
internal fun playColors(
    context: Any?,
    repeat: Boolean,
    size: Int,
    timing: Timing?,
    frame: (Int) -> String
) = flow {
    val step = timing?.totalMilliseconds?.toLong() ?: 50L
    val clock = context as? PlaybackClock
    val start = clock?.elapsedMilliseconds() ?: 0L
    var index = 0L
    while (repeat || index < size) {
        emit(TimedItem(Timing.createStatic(50u), frame((index % size).toInt())))
        if (clock == null || step == 0L) {
            delay(step)
            index++
        } else {
            delay((index + 1) * step - (clock.elapsedMilliseconds() - start))
            index = (clock.elapsedMilliseconds() - start) / step
        }
    }
}
