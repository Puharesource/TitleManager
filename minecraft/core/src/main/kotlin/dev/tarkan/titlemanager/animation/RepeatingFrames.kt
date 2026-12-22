package dev.tarkan.titlemanager.animation

import dev.tarkan.titlemanager.time.TimedItem

/** Opt-in for animations that know their loop without a player or playback clock. */
interface RepeatingFrames {
    fun cycle(): List<TimedItem<String>>?
}

/** Core text effects have the same frames in a loop and in a single pass. */
interface TextEffect<C> :
    TimelineAnimation<C, String>,
    RepeatingFrames {
    override fun cycle(): List<TimedItem<String>>

    override fun flowWithTimings(context: C, isInfinite: Boolean) = if (context is PlaybackClock) {
        cycle().schedule()?.play(context, isInfinite)
            ?: super.flowWithTimings(context, isInfinite)
    } else {
        super.flowWithTimings(context, isInfinite)
    }

    override fun singleIterationFramesWithTimings(context: C, isInfinite: Boolean) = cycle()
}

/**
 * Reuse deterministic loops even inside a personalized field. Only a single
 * timer with literal surroundings can also share the fully composed cycle.
 */
class PersistentAnimation<C>(
    source: Animation<C, String>,
    onPrepared: ((Int) -> Unit)? = null,
) {
    val playback: Animation<C, String>
    val cycle: List<TimedItem<String>>?

    init {
        val parts = (source as? CombinedAnimation)?.animations ?: listOf(source)
        val prepared = parts.map { part ->
            val frames = part.loop()
            if (frames == null) {
                part
            } else {
                onPrepared?.invoke(frames.size)
                PreparedLoop<C>(frames)
            }
        }
        cycle = prepared.compose()
        playback = if (cycle == null) CombinedAnimation(prepared) else CombinedAnimation(listOf(PreparedLoop(cycle)))
    }

    private class PreparedLoop<C>(val frames: List<TimedItem<String>>) : TimelineAnimation<C, String> {
        private val schedule by lazy { FrameSchedule(frames) }
        override fun singleIterationFramesWithTimings(context: C, isInfinite: Boolean) = frames
        override fun flowWithTimings(context: C, isInfinite: Boolean) = if (context is PlaybackClock) {
            schedule.play(context, isInfinite)
        } else {
            super.flowWithTimings(context, isInfinite)
        }
    }

    private fun Animation<C, String>.loop(): List<TimedItem<String>>? {
        val frames = when (this) {
            is RepeatingFrames -> cycle() ?: return null

            // An animation file with literal lines has one timer per line in sequence.
            is SequenceAnimation -> literalFrames() ?: return null

            else -> return null
        }
        return frames.takeUnless { it.isEmpty() || it.any { frame -> frame.timing.totalMilliseconds == 0u } }
    }

    private fun List<Animation<C, String>>.compose(): List<TimedItem<String>>? {
        val loop = singleOrNull { it !is StaticAnimation } as? PreparedLoop ?: return null
        if (size == 1) return loop.frames

        val before = StringBuilder()
        val after = StringBuilder()
        var target = before
        for (part in this) {
            if (part === loop) {
                target = after
            } else {
                target.append((part as StaticAnimation).items.singleOrNull()?.item ?: return null)
            }
        }
        // Avoid multiplying long literals by e.g. a very large countdown.
        val chars = (before.length.toLong() + after.length) * loop.frames.size
        if (chars > 1_048_576) return null
        return loop.frames.map { TimedItem(it.timing, "$before${it.item}$after") }
    }
}

internal fun <T> List<TimedItem<T>>.schedule() = if (isEmpty() || any { it.timing.totalMilliseconds == 0u }) null else FrameSchedule(this)
