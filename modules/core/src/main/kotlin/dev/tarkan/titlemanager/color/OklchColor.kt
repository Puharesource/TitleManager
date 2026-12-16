@file:OptIn(ExperimentalJsExport::class)

package dev.tarkan.titlemanager.color

import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport
import kotlin.math.*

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
            fun sample(c: Double) = linearRgb(lightness, c * a, c * b)

            // All sRGB colors have chroma below 0.4. Bound the search even for huge CSS numbers.
            var high = chroma.coerceAtMost(0.4)
            val original = sample(high)
            if (original.inGamut()) return original.packed()

            var low = 0.0
            repeat(26) {
                val mid = (low + high) / 2.0
                if (sample(mid).inGamut()) low = mid else high = mid
            }
            return sample(low).packed()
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

private const val number = """[+-]?(?:[0-9]*\.)?[0-9]+(?:[Ee][+-]?[0-9]+)?"""
private const val space = """[ \t\r\n\f]"""
private val oklch = Regex(
    """oklch\($space*($number)(%?)$space+($number)(%?)$space+($number)(deg|grad|rad|turn)?$space*\)""",
    RegexOption.IGNORE_CASE
)

// CSS Color 4 §19. Combine the D65 sRGB ↔ XYZ and XYZ ↔ LMS matrices.
private fun linearRgb(lightness: Double, a: Double, b: Double): LinearRgb {
    fun cube(x: Double) = x * x * x
    val l = cube(lightness + 0.3963377773761749 * a + 0.2158037573099136 * b)
    val m = cube(lightness - 0.1055613458156586 * a - 0.0638541728258133 * b)
    val s = cube(lightness - 0.0894841775298119 * a - 1.2914855480194092 * b)
    return LinearRgb(
        4.07674163607596 * l - 3.307711539258063 * m + 0.23096990318210486 * s,
        -1.2684379732850315 * l + 2.609757349287688 * m - 0.34131937600265727 * s,
        -0.004196076138675495 * l - 0.7034186179359363 * m + 1.7076146940746117 * s
    )
}

private class LinearRgb(val red: Double, val green: Double, val blue: Double) {
    // Allow roundoff when a primary is converted from sRGB and back.
    fun inGamut(): Boolean = red.inRange() && green.inRange() && blue.inRange()
    private fun Double.inRange() = this >= -1e-12 && this <= 1.0 + 1e-12

    fun packed(): Int = (red.channel() shl 16) or (green.channel() shl 8) or blue.channel()

    private fun Double.channel(): Int {
        val value = if (this <= 0.0031308) 12.92 * this else 1.055 * pow(1.0 / 2.4) - 0.055
        return (value.coerceIn(0.0, 1.0) * 255).roundToInt()
    }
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
