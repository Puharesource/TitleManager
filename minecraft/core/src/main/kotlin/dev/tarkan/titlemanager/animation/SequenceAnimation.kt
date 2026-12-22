package dev.tarkan.titlemanager.animation

import dev.tarkan.titlemanager.time.TimedItem
import dev.tarkan.titlemanager.time.Timing
import kotlinx.coroutines.flow.emitAll

/**
 * Represents an animation that plays a sequence of other animations in order.
 *
 * @param TContext The type of context required to execute the animations.
 * @property animations A list of animations to be played sequentially.
 */
class SequenceAnimation<TContext>(internal val animations: List<Animation<TContext, String>>) : FrameSequence<TContext, String>(animations) {
    internal fun literalFrames(): List<TimedItem<String>>? = animations.map {
        val part = (it as? CombinedAnimation)?.animations?.singleOrNull() ?: return null
        (part as? StaticAnimation)?.items?.singleOrNull() ?: return null
    }

    // File lines containing variables still have known deadlines. Evaluate
    // only the selected line, never every player's inputs for skipped lines.
    private fun timedLines(): List<TimedItem<List<TimelineAnimation<TContext, String>>>>? = animations.map { line ->
        val parts = (line as? CombinedAnimation)?.animations ?: return null
        var timing: Timing? = null
        val fields = parts.map { part ->
            val duration = when (part) {
                is StaticAnimation -> part.items.singleOrNull()?.timing ?: return null
                is VariablePlaceholderAnimation -> part.timing
                else -> return null
            }
            if (timing != null && timing != duration) return null
            timing = duration
            part.asTimelineAnimation()
        }
        TimedItem(timing ?: return null, fields)
    }

    override fun flowWithTimings(context: TContext, isInfinite: Boolean) = if (context is PlaybackClock) {
        literalFrames()?.schedule()?.play(context, isInfinite)
            ?: timedLines()?.schedule()?.playMapped(context, isInfinite) { frame, current ->
                val usesContext = frame.item.any { it is VariablePlaceholderAnimation && it.usesContext }
                context.resolveVariables(usesContext) {
                    // Bukkit may have stalled since the handoff. Keep the original origin.
                    val (timing, selected) = if (usesContext) {
                        current() ?: return@resolveVariables null
                    } else {
                        frame
                    }
                    TimedItem(
                        timing,
                        selected.joinToString("") {
                            it.singleIterationFramesWithTimings(context).single().item
                        },
                    )
                }
            }
            ?: super.flowWithTimings(context, isInfinite)
    } else {
        super.flowWithTimings(context, isInfinite)
    }
}

open class FrameSequence<TContext, TItem>(private val animations: List<Animation<TContext, TItem>>) : TimelineAnimation<TContext, TItem> {
    override val refreshWhileVisible = animations.any { it.refreshWhileVisible }

    /**
     * Produces a flow that emits items from each animation in the sequence, one after the other.
     *
     * @param context The context required to execute the animations.
     * @param isInfinite If `true`, the animations will repeat infinitely; otherwise, they will play once in sequence.
     * @return A flow of [dev.tarkan.titlemanager.time.TimedItem] containing the items and their timing information for the entire sequence.
     */
    override fun singleIterationFlowWithTimings(context: TContext, isInfinite: Boolean) = kotlinx.coroutines.flow.flow {
        for (animation in animations) {
            val flow = animation.flowWithTimings(context)

            emitAll(flow)
        }
    }

    override fun singleIterationFramesWithTimings(context: TContext, isInfinite: Boolean): List<TimedItem<TItem>> {
        val items = mutableListOf<TimedItem<TItem>>()

        for (animation in animations) {
            val timelineAnimation = animation.asTimelineAnimation()

            for (item in timelineAnimation.singleIterationFramesWithTimings(context)) {
                items.add(item)

                if (item.timing == Timing.never) {
                    return items
                }
            }
        }

        return items
    }

    override fun singleIterationRenderers(context: TContext, loop: Boolean): List<TimedItem<() -> TItem>> = animations.flatMap { it.asTimelineAnimation().singleIterationRenderers(context, loop) }
}
