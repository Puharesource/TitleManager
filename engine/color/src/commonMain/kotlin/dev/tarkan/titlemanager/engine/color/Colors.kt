@file:OptIn(ExperimentalJsExport::class)

package dev.tarkan.titlemanager.engine.color

import dev.tarkan.titlemanager.color.OklchColor
import dev.tarkan.titlemanager.color.parseOklch
import dev.tarkan.titlemanager.color.toOklch
import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport

private val hexadecimal = Regex("#[0-9a-fA-F]{6}")

/** Parse an opaque #RRGGBB color without accepting other notation. */
@JsExport
fun parseHexColorRgb(color: String): Int {
    require(hexadecimal.matches(color)) { "Legacy RGB colors must use #RRGGBB syntax" }
    return color.substring(1).toInt(16)
}

/** Parse either #RRGGBB or opaque oklch() as packed 24-bit sRGB. */
@JsExport
fun parseColorRgb(color: String): Int = if (color.startsWith("#")) parseHexColorRgb(color) else parseOklch(color).rgb

/** Parse either #RRGGBB or opaque oklch() without reducing chroma for display. */
@JsExport
fun parseColor(color: String): OklchColor = if (color.startsWith("#")) parseHexColorRgb(color).toOklch() else parseOklch(color)
