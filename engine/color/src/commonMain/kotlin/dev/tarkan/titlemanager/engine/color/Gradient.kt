@file:OptIn(ExperimentalJsExport::class)

package dev.tarkan.titlemanager.engine.color

import dev.tarkan.titlemanager.color.HslColorGradient
import dev.tarkan.titlemanager.color.LongHslColorGradient
import dev.tarkan.titlemanager.color.OklchColor
import dev.tarkan.titlemanager.color.hsl
import dev.tarkan.titlemanager.color.rgb
import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport
import kotlin.math.abs

/** An evenly spaced gradient with stops parsed once, ready to sample as packed 24-bit sRGB. */
@JsExport
class Gradient(colors: Array<String>, colorSpace: String) {
    private val sample: (Double) -> Int

    init {
        require(colors.size >= 2) { "A gradient requires at least two color stops" }
        val mode = colorSpace.lowercase()
        when (mode) {
            "rgb" -> {
                val stops = IntArray(colors.size) { parseColorRgb(colors[it]) }
                sample = { stops.interpolateRgb(it.toFloat().singlePrecision()) }
            }

            "hsl", "hsl long" -> {
                val stops = colors.map { parseStop(it, ::parseColorRgb).hsl }
                val gradient = if (mode == "hsl") HslColorGradient(stops) else LongHslColorGradient(stops)
                sample = { gradient.interpolate(it.toFloat()).rgb }
            }

            "oklch", "oklch long" -> {
                val stops = colors.map { parseStop(it, ::parseColor) }
                val longHue = mode == "oklch long"
                sample = { stops.interpolateOklch(it, longHue) }
            }

            else -> throw IllegalArgumentException("Unknown gradient color space '$colorSpace'")
        }
    }

    /** Clamp a finite position to the first (0) or last (1) stop when outside the gradient. */
    fun sampleRgb(position: Double): Int {
        require(position.isFinite()) { "Gradient position must be finite" }
        return sample(position.coerceIn(0.0, 1.0))
    }
}

private fun IntArray.interpolateRgb(percentage: Float): Int {
    if (percentage >= 1f) return last()
    val scaled = (lastIndex * percentage).singlePrecision()
    val index = scaled.toInt()
    val start = this[index]
    val end = this[index + 1]
    val fraction = scaled % 1f
    val remaining = (1f - fraction).singlePrecision()
    fun channel(shift: Int): Int {
        val a = (((start shr shift) and 255) * remaining).singlePrecision()
        val b = (((end shr shift) and 255) * fraction).singlePrecision()
        return (a + b).singlePrecision().toInt()
    }
    return (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
}

// Kotlin/JS evaluates Float expressions as doubles. Preserve the JVM's rounding at each step.
private fun Float.singlePrecision() = Float.fromBits(toBits())

private fun <T> parseStop(value: String, parse: (String) -> T): T = try {
    parse(value)
} catch (error: IllegalArgumentException) {
    throw IllegalArgumentException("Invalid color '$value'. ${error.message}", error)
}

private fun List<OklchColor>.interpolateOklch(position: Double, longHue: Boolean): Int {
    val scaled = position * lastIndex
    val index = scaled.toInt()
    if (index == lastIndex) return last().rgb
    val start = this[index]
    val end = this[index + 1]
    val t = scaled - index
    fun blend(a: Double, b: Double) = a + t * (b - a)
    val hue = when {
        start.chroma == 0.0 -> end.hue
        end.chroma == 0.0 -> start.hue
        else -> start.hue + t * hueDelta(start.hue, end.hue, longHue)
    }
    return OklchColor(
        blend(start.lightness, end.lightness),
        blend(start.chroma, end.chroma),
        hue,
    ).rgb
}

// CSS Color 4 hue interpolation keeps the original direction for exact half turns.
private fun hueDelta(start: Double, end: Double, longHue: Boolean): Double {
    // Angle unit conversions can introduce a few ulps around zero and half turns.
    val tolerance = 1e-12
    fun normalized(hue: Double) = if (360.0 - hue < tolerance) 0.0 else hue
    val delta = normalized(end) - normalized(start)
    val arc = abs(delta)
    if (arc < tolerance) return if (longHue) 360.0 else 0.0
    if (abs(arc - 180.0) < tolerance) return delta
    // Take the other arc only when the direct path has the wrong length.
    if ((arc > 180.0) == longHue) return delta
    return if (delta < 0.0) delta + 360.0 else delta - 360.0
}
