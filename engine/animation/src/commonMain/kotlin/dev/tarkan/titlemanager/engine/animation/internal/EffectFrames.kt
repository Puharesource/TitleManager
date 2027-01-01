package dev.tarkan.titlemanager.engine.animation.internal

import dev.tarkan.titlemanager.engine.text.RichStyle
import dev.tarkan.titlemanager.engine.text.RichText
import kotlin.math.roundToInt

/** Frame coordinates shared with hosts that keep their own styled units and timing metadata. */
object EffectFrames {
    fun reveal(step: Long, size: Int, reverse: Boolean = false): Int {
        val count = minOf(step, size.toLong()).toInt()
        return if (reverse) size - count else count
    }

    fun marquee(index: Int, width: Int): IntRange = index until index + width

    // Emit contiguous slices so hosts can copy styled text in bulk, including across a wrap.
    inline fun marqueeSpans(start: Int, width: Int, size: Int, append: (Int, Int) -> Unit) {
        if (size == 0) return
        var from = start
        var left = width
        while (left > 0) {
            val count = minOf(left, size - from)
            append(from, count)
            left -= count
            from = 0
        }
    }

    fun window(units: List<RichText>, range: IntRange) = RichText(
        children = buildList {
            marqueeSpans(range.first, range.last - range.first + 1, units.size) { start, count ->
                repeat(count) { add(units[start + it]) }
            }
        },
    )

    const val SHINE_WIDTH = 3

    fun shine(index: Int): IntRange = index - SHINE_WIDTH until index

    // A continuous sweep can use a host's own falloff instead of a solid three-unit band.
    fun sweepCenter(progress: Double, extent: Double, margin: Double): Double = (extent + 2 * margin) * progress - margin

    fun brighten(color: Int, fraction: Double) = mix(color, 0xffffff, fraction)
    fun mix(a: Int, b: Int, t: Double): Int {
        fun channel(bit: Int): Int {
            val x = (a shr bit) and 255
            val y = (b shr bit) and 255
            return (x + (y - x) * t).roundToInt() shl bit
        }
        return channel(16) or channel(8) or channel(0)
    }

    fun gradient(index: Int, offset: Int, size: Int): Int = (index + offset) % size

    // A host can group an entire styled prefix with a single unit before colouring it.
    fun gradient(units: List<RichText>, palette: List<RichStyle>, index: Int) = RichText(
        children = units.mapIndexed { offset, unit ->
            RichText(style = palette[gradient(index, offset, palette.size)], children = listOf(unit))
        },
    )
}
