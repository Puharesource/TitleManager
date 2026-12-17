package dev.tarkan.titlemanager.bukkit.animation

import dev.tarkan.titlemanager.animation.LegacyCharacters
import dev.tarkan.titlemanager.animation.TimelineAnimation
import dev.tarkan.titlemanager.time.TimedItem
import dev.tarkan.titlemanager.time.Timing
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

abstract class GradientAnimation<TContext>(
    timing: Timing?,
    private val separator: String = "",
    text: String? = null
) : TimelineAnimation<TContext, String> {
    protected val characters = text?.let(::LegacyCharacters)
    private val frameTiming = timing ?: Timing.createStatic(50u)

    protected abstract fun colors(radial: Boolean): List<String>

    private fun frame(colors: List<String>, index: Int): String {
        if (characters == null) return colors[index]
        return buildString {
            for (offset in 0 until characters.size) {
                append(colors[(index + offset) % colors.size])
                append(separator)
                append(characters.window(offset, 1))
            }
        }
    }

    override fun singleIterationRenderers(context: TContext, loop: Boolean): List<TimedItem<() -> String>> {
        val colors = colors(loop)
        return colors.indices.map { index -> TimedItem(frameTiming) { frame(colors, index) } }
    }

    override fun singleIterationFramesWithTimings(context: TContext, isInfinite: Boolean) =
        singleIterationRenderers(context, isInfinite).map { TimedItem(it.timing, it.item()) }

    // Existing native flows report a 50 ms frame even when the delay is customized.
    override fun singleIterationFlowWithTimings(context: TContext, isInfinite: Boolean): Flow<TimedItem<String>> = flow {
        val colors = colors(isInfinite)
        for (index in colors.indices) {
            emit(TimedItem(Timing.createStatic(50u), frame(colors, index)))
            delay(frameTiming.totalMilliseconds.toLong())
        }
    }
}
