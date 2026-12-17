package dev.tarkan.titlemanager.bukkit.animation

import dev.tarkan.titlemanager.animation.LegacyCharacters
import dev.tarkan.titlemanager.animation.TimelineAnimation
import dev.tarkan.titlemanager.time.TimedItem
import dev.tarkan.titlemanager.time.Timing
import dev.tarkan.titlemanager.animation.RepeatingFrames
import kotlinx.coroutines.flow.Flow

abstract class GradientAnimation<TContext>(
    timing: Timing?,
    private val separator: String = "",
    private val text: String? = null
) : TimelineAnimation<TContext, String>, RepeatingFrames {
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

    override fun cycle(): List<TimedItem<String>>? {
        val palette = colors(true)
        val charsPerFrame = (15L + separator.length) * (text?.length ?: 1)
        if (charsPerFrame > 1_048_576L / palette.size) return null
        return palette.indices.map { TimedItem(frameTiming, frame(palette, it)) }
    }

    override fun singleIterationFlowWithTimings(context: TContext, isInfinite: Boolean) =
        play(context, isInfinite, false)

    override fun flowWithTimings(context: TContext, isInfinite: Boolean) =
        play(context, isInfinite, isInfinite)

    private fun play(context: TContext, radial: Boolean, repeat: Boolean): Flow<TimedItem<String>> {
        val palette = colors(radial)
        return playColors(context, repeat, palette.size, frameTiming) { frame(palette, it) }
    }
}
