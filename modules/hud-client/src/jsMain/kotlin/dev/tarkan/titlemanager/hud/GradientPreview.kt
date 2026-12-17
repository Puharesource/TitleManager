package dev.tarkan.titlemanager.hud

import dev.tarkan.titlemanager.api.TitleManagerCoreApi
import dev.tarkan.titlemanager.color.ColorGradient
import dev.tarkan.titlemanager.color.hsl
import dev.tarkan.titlemanager.color.rgb

/** Use the animation's hue path. Bound the work for an editor strip and include its final stop. */
@OptIn(ExperimentalJsExport::class)
@JsExport
fun gradientPreview(stops: Array<String>, longHue: Boolean, precision: Int): Array<String> {
    val colors = stops.map { TitleManagerCoreApi.parseLegacyHexColorRgb(it).hsl }
    val gradient = if (longHue) ColorGradient.longHsl(*colors.toTypedArray()) else ColorGradient.hsl(*colors.toTypedArray())
    // Keep every authored stop even when precision is not divisible by the number of segments.
    val segments = colors.size - 1
    val steps = segments * (precision.coerceAtMost(64) / segments).coerceAtLeast(1)
    return Array(steps + 1) { index ->
        val rgb = gradient.interpolate(index / steps.toFloat()).rgb
        "#" + rgb.toString(16).padStart(6, '0')
    }
}
