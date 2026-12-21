@file:OptIn(ExperimentalJsExport::class)

package dev.tarkan.titlemanager.color

import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport
import kotlin.math.abs

/** An evenly spaced gradient with stops parsed once, ready to sample as packed 24-bit sRGB. */
@JsExport
class GradientSampler internal constructor(private val sample: (Double) -> Int) {
    /** Clamp a finite position to the first (0) or last (1) stop when outside the gradient. */
    fun sampleRgb(position: Double): Int {
        require(position.isFinite()) { "Gradient position must be finite" }
        return sample(position.coerceIn(0.0, 1.0))
    }

    internal companion object {
        fun oklch(colors: List<OklchColor>, longHue: Boolean) = GradientSampler { position ->
            val scaled = position * colors.lastIndex
            val index = scaled.toInt()
            if (index == colors.lastIndex) return@GradientSampler colors.last().rgb
            val start = colors[index]
            val end = colors[index + 1]
            val t = scaled - index
            fun blend(a: Double, b: Double) = a + t * (b - a)
            val hue = when {
                start.chroma == 0.0 -> end.hue
                end.chroma == 0.0 -> start.hue
                else -> start.hue + t * hueDelta(start.hue, end.hue, longHue)
            }
            OklchColor(
                blend(start.lightness, end.lightness),
                blend(start.chroma, end.chroma),
                hue,
            ).rgb
        }
    }
}

// CSS Color 4 hue interpolation keeps the original direction for exact half turns.
private fun hueDelta(start: Double, end: Double, longHue: Boolean): Double {
    // Angle unit conversions can introduce a few ulps around zero and half turns.
    val tolerance = 1e-12
    fun normalized(hue: Double) = if (360.0 - hue < tolerance) 0.0 else hue
    val delta = normalized(end) - normalized(start)
    return when {
        abs(delta) < tolerance -> if (longHue) 360.0 else 0.0
        abs(abs(delta) - 180.0) < tolerance -> delta
        longHue && delta > -180 && delta < 0 -> delta + 360
        longHue && delta > 0 && delta < 180 -> delta - 360
        !longHue && delta < -180 -> delta + 360
        !longHue && delta > 180 -> delta - 360
        else -> delta
    }
}
