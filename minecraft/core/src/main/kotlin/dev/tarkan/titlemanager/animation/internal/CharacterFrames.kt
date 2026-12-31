package dev.tarkan.titlemanager.animation.internal

import dev.tarkan.titlemanager.animation.LegacyCharacters
import dev.tarkan.titlemanager.animation.MarqueeAnimation
import dev.tarkan.titlemanager.animation.ShineAnimation
import dev.tarkan.titlemanager.engine.animation.internal.EffectFrames
import dev.tarkan.titlemanager.time.TimedItem
import dev.tarkan.titlemanager.time.Timing

/** Timed selections over styled graphemes. Resolve native components only for a displayed selection. */
object CharacterFrames {
    fun reveal(size: Int, delete: Boolean): List<TimedItem<Int>> = reveal(size, delete, 1000L) { it }

    inline fun <T> reveal(size: Int, delete: Boolean, delay: Long, render: (Int) -> T): List<TimedItem<T>> {
        val timing = Timing.createStatic(delay.toUInt())
        return (0..size).map { TimedItem(timing, render(EffectFrames.reveal(it.toLong(), size, delete))) }
    }

    fun marquee(size: Int, data: MarqueeAnimation.Data): List<TimedItem<IntRange>> {
        val width = if (size == 0 || data.width == 0) size else data.width
        return (0 until size.coerceAtLeast(1)).map { index ->
            TimedItem(data.timing, EffectFrames.marquee(index, width))
        }
    }

    inline fun <T> shine(size: Int, data: ShineAnimation.Data, render: (Int) -> T): List<TimedItem<T>> {
        val last = size + EffectFrames.SHINE_WIDTH
        return (0..last).map { index ->
            val timing = when (index) {
                0 -> data.startTiming
                last -> data.endTiming
                else -> null
            } ?: data.intermediaryTiming
            TimedItem(timing, render(index))
        }
    }

    fun gradient(text: LegacyCharacters, separator: String, colors: List<String>, index: Int): String = buildString {
        for (offset in 0 until text.size) {
            append(colors[EffectFrames.gradient(index, offset, colors.size)])
            append(separator)
            append(text.window(offset, 1))
        }
    }
}
