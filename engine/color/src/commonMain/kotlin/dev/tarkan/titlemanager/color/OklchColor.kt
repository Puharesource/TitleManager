@file:OptIn(ExperimentalJsExport::class)

package dev.tarkan.titlemanager.color

import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.withSign

/** Opaque OKLCH channels, with lightness in 0..1 and hue in degrees. */
@JsExport
class OklchColor(lightness: Double, chroma: Double, hue: Double) {
    init {
        require(lightness.isFinite() && chroma.isFinite() && hue.isFinite()) { "OKLCH channels must be finite" }
    }

    val lightness = lightness.coerceIn(0.0, 1.0)
    val chroma = chroma.coerceAtLeast(0.0)
    val hue = hue.mod(360.0)

    /** Packed 24-bit sRGB for display. */
    val rgb: Int
        get() {
            if (lightness <= 0.0) return 0
            if (lightness >= 1.0) return 0xffffff

            val radians = hue * (PI / 180.0)
            val a = cos(radians)
            val b = sin(radians)
            val l = 0.3963377773761749 * a + 0.2158037573099136 * b
            val m = -0.1055613458156586 * a - 0.0638541728258133 * b
            val s = -0.0894841775298119 * a - 1.2914855480194092 * b
            fun sample(c: Double) = linearRgb(cube(lightness + c * l), cube(lightness + c * m), cube(lightness + c * s))

            // All sRGB colors have chroma below 0.4. Bound the search even for huge CSS numbers.
            val limit = chroma.coerceAtMost(0.4)
            val original = sample(limit)
            if (original.inGamut()) return original.packed()

            val boundaries = chromaIntervals(lightness, l, m, s, limit)
            for (i in 1..boundaries.lastIndex) {
                val low = boundaries[i]
                var high = boundaries[i - 1]
                val bottom = sample(low)
                // Intersect the interval with each channel's allowed range, starting
                // at the highest chroma. The two endpoints can fail different channels.
                for (channel in bottom.indices) {
                    val top = sample(high)[channel]
                    if (top in 0.0..1.0) continue
                    fun outside(value: Double) = if (top > 1.0) value > 1.0 else value < 0.0
                    if (outside(bottom[channel])) break
                    var inside = low
                    repeat(36) {
                        val mid = (inside + high) / 2.0
                        if (outside(sample(mid)[channel])) high = mid else inside = mid
                    }
                    high = inside
                }
                val candidate = sample(high)
                if (candidate.inGamut()) return candidate.packed()
            }
            return sample(0.0).packed()
        }
}

internal fun parseOklch(value: String): OklchColor {
    val channels = requireNotNull(oklch.matchEntire(value)) { "Expected oklch(lightness chroma hue)" }.groupValues
    val lightness = channels[1].toDouble() / if (channels[2] == "%") 100.0 else 1.0
    val chroma = channels[3].toDouble() / if (channels[4] == "%") 250.0 else 1.0
    val angle = channels[5].toDouble()
    val degrees = when (channels[6].lowercase()) {
        "grad" -> angle * 0.9
        "turn" -> angle * 360.0
        "rad" -> angle * (180.0 / PI)
        else -> angle
    }
    return OklchColor(lightness, chroma, degrees)
}

private const val NUMBER = """[+-]?(?:[0-9]*\.)?[0-9]+(?:[Ee][+-]?[0-9]+)?"""
private const val SPACE = """[ \t\r\n\f]"""
private val oklch = Regex(
    """oklch\($SPACE*($NUMBER)(%?)$SPACE+($NUMBER)(%?)$SPACE+($NUMBER)(deg|grad|rad|turn)?$SPACE*\)""",
    RegexOption.IGNORE_CASE,
)

private fun cube(x: Double) = x * x * x

// Near blue, red can leave and re-enter gamut. Split at the extrema of each
// cubic channel so that every channel is monotone within each interval.
private fun chromaIntervals(lightness: Double, l: Double, m: Double, s: Double, limit: Double): List<Double> {
    // derivative / 3 = a*C² + 2*b*C + d, from expanding (lightness + C*l)³ etc.
    val cubic = linearRgb(cube(l), cube(m), cube(s))
    val quadratic = linearRgb(l * l, m * m, s * s)
    val linear = linearRgb(l, m, s)
    val boundaries = mutableListOf(0.0, limit)
    for (i in cubic.indices) {
        val a = cubic[i]
        val b = lightness * quadratic[i]
        val d = lightness * lightness * linear[i]
        val discriminant = b * b - a * d
        if (discriminant <= 0.0) continue
        val q = -b - sqrt(discriminant).withSign(b)
        for (root in listOf(q / a, d / q)) {
            if (root > 0.0 && root < limit) boundaries += root
        }
    }
    boundaries.sortDescending()
    return boundaries
}

// CSS Color 4 §19. Combine the D65 sRGB ↔ XYZ and XYZ ↔ LMS matrices.
private fun linearRgb(l: Double, m: Double, s: Double) = doubleArrayOf(
    4.07674163607596 * l - 3.307711539258063 * m + 0.23096990318210486 * s,
    -1.2684379732850315 * l + 2.609757349287688 * m - 0.34131937600265727 * s,
    -0.004196076138675495 * l - 0.7034186179359363 * m + 1.7076146940746117 * s,
)

// Allow roundoff when a primary is converted from sRGB and back.
private fun DoubleArray.inGamut() = all { it >= -1e-12 && it <= 1.0 + 1e-12 }

private fun DoubleArray.packed(): Int {
    fun Double.channel(): Int {
        val value = if (this <= 0.0031308) 12.92 * this else 1.055 * pow(1.0 / 2.4) - 0.055
        return (value.coerceIn(0.0, 1.0) * 255).roundToInt()
    }
    return (this[0].channel() shl 16) or (this[1].channel() shl 8) or this[2].channel()
}

internal fun Int.toOklch(): OklchColor {
    fun linearChannel(bits: Int): Double {
        val value = (bits and 255) / 255.0
        return if (value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
    }
    val r = linearChannel(this shr 16)
    val g = linearChannel(this shr 8)
    val b = linearChannel(this)
    if (r == g && g == b) return OklchColor(cbrt(r), 0.0, 0.0)

    val l = cbrt(0.41222146947076294 * r + 0.5363325372617349 * g + 0.051445993267502196 * b)
    val m = cbrt(0.21190349581782517 * r + 0.6806995506452345 * g + 0.10739695353694056 * b)
    val s = cbrt(0.08830245919005639 * r + 0.2817188391361215 * g + 0.6299787016738223 * b)

    val lightness = 0.2104542683093140 * l + 0.7936177747023054 * m - 0.0040720430116193 * s
    val labA = 1.9779985324311684 * l - 2.4285922420485799 * m + 0.4505937096174110 * s
    val labB = 0.0259040424655478 * l + 0.7827717124575296 * m - 0.8086757549230774 * s
    return OklchColor(lightness, hypot(labA, labB), atan2(labB, labA) * 180.0 / PI)
}
