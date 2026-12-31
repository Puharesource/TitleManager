@file:JvmName("Animations")

package dev.tarkan.titlemanager.engine.animation

import dev.tarkan.titlemanager.engine.animation.internal.EffectFrames
import dev.tarkan.titlemanager.engine.text.RichStyle
import dev.tarkan.titlemanager.engine.text.RichText
import kotlin.jvm.JvmName

/** Reveal literal text, including any apparent markup. */
fun typewriter(text: String, stepMillis: Long): AnimationDefinition = typewriter(RichText(text), stepMillis)

/** Reveal one whole grapheme or inline element per step, then keep the complete text visible. */
fun typewriter(content: RichText, stepMillis: Long): AnimationDefinition {
    require(stepMillis > 0) { "A typewriter step must be positive." }
    return AnimationDefinition {
        val units = content.graphemes()
        val complete = AnimationFrame(content, null)
        PreparedAnimation { elapsedMillis ->
            require(elapsedMillis >= 0) { "Elapsed time must be nonnegative." }
            val count = elapsedMillis / stepMillis
            if (count >= units.size) {
                complete
            } else {
                val prefix = RichText(children = units.subList(0, count.toInt()))
                AnimationFrame(prefix, stepMillis - elapsedMillis % stepMillis)
            }
        }
    }
}

/** Scroll a positive-width window left by one grapheme per step, wrapping at the end. */
fun marquee(content: RichText, stepMillis: Long, width: Int): AnimationDefinition {
    require(width > 0) { "A marquee width must be positive." }
    require(stepMillis > 0) { "A marquee step must be positive." }
    return AnimationDefinition {
        val units = content.graphemes()
        if (units.isEmpty()) return@AnimationDefinition still(content)
        fun window(index: Int) = RichText(children = EffectFrames.marquee(index, width).map { units[it % units.size] })
        val holds = units.cyclicHolds() ?: return@AnimationDefinition still(window(0))
        cycle(units.size, stepMillis, ::window) { index ->
            (holds[index] - width + 1).coerceAtLeast(1)
        }
    }
}

private fun still(content: RichText): PreparedAnimation {
    val frame = AnimationFrame(content, null)
    return PreparedAnimation { elapsed ->
        require(elapsed >= 0) { "Elapsed time must be nonnegative." }
        frame
    }
}

// Number of consecutive equal entries from each position, including a run across the seam.
// A constant sequence has no next change. Compute once without expanding the frames.
private fun <T> List<T>.cyclicHolds(): IntArray? {
    var length = indexOfFirst { it != last() }
    if (length < 0) return null
    val holds = IntArray(size)
    for (i in indices.reversed()) {
        if (i < lastIndex && this[i] != this[i + 1]) length = 0
        holds[i] = ++length
    }
    return holds
}

private fun remaining(step: Long, elapsed: Long, hold: Int): Long? {
    val delay = step - elapsed % step
    val extra = hold - 1
    return if (extra <= (Long.MAX_VALUE - delay) / step) delay + extra * step else null
}

private fun cycle(count: Int, step: Long, render: (Int) -> RichText, hold: (Int) -> Int): PreparedAnimation {
    return PreparedAnimation { elapsed ->
        require(elapsed >= 0) { "Elapsed time must be nonnegative." }
        val index = (elapsed / step % count).toInt()
        AnimationFrame(render(index), remaining(step, elapsed, hold(index)))
    }
}

/** Sweep a three-unit highlight from left to right once. Explicit text styles take precedence. */
fun shine(content: RichText, stepMillis: Long, base: RichStyle, highlight: RichStyle): AnimationDefinition {
    require(stepMillis > 0) { "A shine step must be positive." }
    return AnimationDefinition {
        val units = content.graphemes()
        if (units.isEmpty()) return@AnimationDefinition still(content)
        val normal = units.map { it.under(base) }
        val resting = RichText(children = normal)
        if (base == highlight) return@AnimationDefinition still(resting)
        val bright = units.map { it.under(highlight) }
        // Each visible style change has a leading and a trailing edge. Skip masked highlights.
        val width = EffectFrames.SHINE_WIDTH
        val holds = IntArray(units.size + width)
        for (i in units.indices) {
            if (normal[i].runs() != bright[i].runs()) {
                holds[i] = 1
                holds[i + width] = 1
            }
        }
        val lastChange = holds.indexOfLast { it != 0 } + 1
        if (lastChange == 0) return@AnimationDefinition still(resting)
        for (i in lastChange - 2 downTo 0) {
            if (holds[i] == 0) holds[i] = holds[i + 1] + 1
        }
        val complete = AnimationFrame(resting, null)
        PreparedAnimation { elapsed ->
            require(elapsed >= 0) { "Elapsed time must be nonnegative." }
            val step = elapsed / stepMillis
            if (step >= lastChange) return@PreparedAnimation complete
            val index = step.toInt()
            val band = EffectFrames.shine(index)
            val frame = RichText(children = normal.mapIndexed { i, unit -> if (i in band) bright[i] else unit })
            AnimationFrame(frame, remaining(stepMillis, elapsed, holds[index]))
        }
    }
}

private fun RichText.under(style: RichStyle) = RichText(style = style, children = listOf(this))

/** Rotate a sampled colour palette by one position per step, preserving explicitly coloured text. */
fun gradient(content: RichText, stepMillis: Long, colors: Array<String>): AnimationDefinition {
    require(stepMillis > 0) { "A gradient step must be positive." }
    require(colors.isNotEmpty()) { "A gradient needs a palette." }
    val palette = colors.map { RichStyle().withColor(it) }
    return AnimationDefinition {
        val units = content.graphemes()
        val active = units.indices.filter { i -> units[i].runs().any { it.style.color == null } }
        if (active.isEmpty()) return@AnimationDefinition still(content)
        fun frame(index: Int) = RichText(
            children = units.mapIndexed { offset, unit ->
                unit.under(palette[EffectFrames.gradient(index, offset, palette.size)])
            },
        )
        val holds = palette.cyclicHolds() ?: return@AnimationDefinition still(frame(0))
        cycle(palette.size, stepMillis, ::frame) { index ->
            active.minOf { holds[EffectFrames.gradient(index, it, palette.size)] }
        }
    }
}
