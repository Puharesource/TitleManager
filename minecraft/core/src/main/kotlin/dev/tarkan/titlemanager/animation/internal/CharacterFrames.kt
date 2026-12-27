package dev.tarkan.titlemanager.animation.internal

import dev.tarkan.titlemanager.animation.MarqueeAnimation
import dev.tarkan.titlemanager.animation.ShineAnimation
import dev.tarkan.titlemanager.time.TimedItem
import dev.tarkan.titlemanager.time.Timing

/** Timed selections over styled graphemes. Resolve native components only for a displayed selection. */
object CharacterFrames {
    fun reveal(size: Int, delete: Boolean): List<TimedItem<Int>> {
        val counts = if (delete) size downTo 0 else 0..size
        return counts.map { TimedItem(Timing.createStatic(1000u), it) }
    }

    fun marquee(size: Int, data: MarqueeAnimation.Data): List<TimedItem<IntRange>> {
        val width = if (size == 0 || data.width == 0) size else data.width
        return (0 until size.coerceAtLeast(1)).map { index ->
            TimedItem(data.timing, index until index + width)
        }
    }

    fun shine(size: Int, data: ShineAnimation.Data): List<TimedItem<IntRange>> {
        val last = size + 3
        return (0..last).map { index ->
            val timing = when (index) {
                0 -> data.startTiming
                last -> data.endTiming
                else -> null
            } ?: data.intermediaryTiming
            TimedItem(timing, index - 3 until index)
        }
    }
}
