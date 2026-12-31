@file:OptIn(ExperimentalJsExport::class)

package dev.tarkan.titlemanager.hud

import dev.tarkan.titlemanager.engine.color.Gradient
import dev.tarkan.titlemanager.engine.color.parseColor
import dev.tarkan.titlemanager.engine.color.parseColorRgb

private fun Int.hex() = "#" + toString(16).padStart(6, '0')

@JsExport
fun previewColor(source: String): String? = try {
    parseColorRgb(source).hex()
} catch (_: IllegalArgumentException) {
    null
}

@JsExport
fun oklchReplacement(hex: String): String {
    val color = parseColor(hex)
    return "oklch(${color.lightness} ${color.chroma} ${color.hue})"
}

@JsExport
fun gradientPreview(stops: Array<String>, longHue: Boolean, precision: Int): Array<String> = previewGradient(stops, if (longHue) "HSL Long" else "HSL", precision)

/** Keep the original stop channels until sampling, then map to the game's colour gamut. */
@JsExport
fun previewGradient(stops: Array<String>, colorSpace: String, precision: Int): Array<String> {
    val gradient = Gradient(stops, colorSpace)
    val segments = stops.size - 1
    val steps = segments * (precision.coerceAtMost(64) / segments).coerceAtLeast(1)
    return Array(steps + 1) { index -> gradient.sampleRgb(index.toDouble() / steps).hex() }
}
