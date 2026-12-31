@file:OptIn(ExperimentalJsExport::class)

package dev.tarkan.titlemanager.api

import dev.tarkan.titlemanager.animation.LegacyCharacters
import dev.tarkan.titlemanager.animation.internal.CharacterFrames
import dev.tarkan.titlemanager.engine.color.Gradient
import dev.tarkan.titlemanager.legacy.legacyRgb
import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport

internal enum class GradientMode(val label: String) {
    RGB("RGB"),
    HSL("HSL"),
    HSL_LONG("HSL Long"),
    OKLCH("OKLCH"),
    OKLCH_LONG("OKLCH Long"),
    ;

    val isOklch get() = this == OKLCH || this == OKLCH_LONG

    companion object {
        fun find(value: String) = entries.firstOrNull { it.label.equals(value, ignoreCase = true) }
    }
}

/** Shared sampling and text layout for cycle, gradient and cgradient animations. */
@JsExport
class NamedGradient(colors: Array<String>, colorSpace: String) {
    init {
        requireNotNull(GradientMode.find(colorSpace)?.takeUnless { it == GradientMode.RGB }) {
            "Gradient color space must be HSL, HSL Long, OKLCH or OKLCH Long. Found '$colorSpace'."
        }
    }

    private val stops = colors.toList()
    private val gradient = Gradient(colors, colorSpace)
    private val radialGradient by lazy {
        val mirrored = stops + stops.dropLast(1).asReversed()
        Gradient(mirrored.toTypedArray(), colorSpace)
    }

    /** Legacy color codes for one pass, omitting the end position where a loop restarts. */
    fun sampleColors(precision: Int, mirrored: Boolean): Array<String> = sampleRgbColors(precision, mirrored).map(::legacyRgb).toTypedArray()

    @JsExport.Ignore
    fun sampleRgbColors(precision: Int, mirrored: Boolean): IntArray {
        require(precision > 0) { "Gradient precision must be positive, got $precision" }
        val sampler = if (mirrored) radialGradient else gradient
        return IntArray(precision) { index -> sampler.sampleRgb(index.toDouble() / precision) }
    }

    fun clampedPrecision(text: String): Int = LegacyCharacters(text).size + 1

    fun renderFrame(text: String, separator: String, colors: Array<String>, frame: Int): String = renderFrame(text, separator, colors.asList(), frame)

    @JsExport.Ignore
    fun renderFrame(text: String, separator: String, colors: List<String>, frame: Int): String = CharacterFrames.gradient(LegacyCharacters(text), separator, colors, frame)
}
