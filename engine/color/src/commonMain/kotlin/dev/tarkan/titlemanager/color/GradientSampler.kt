@file:OptIn(ExperimentalJsExport::class)

package dev.tarkan.titlemanager.color

import dev.tarkan.titlemanager.engine.color.Gradient
import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport

/** Compatibility entry point returned by TitleManagerCoreApi.createGradient. */
@JsExport
class GradientSampler(colors: Array<String>, colorSpace: String) {
    private val gradient = Gradient(colors, colorSpace)

    fun sampleRgb(position: Double): Int = gradient.sampleRgb(position)
}
