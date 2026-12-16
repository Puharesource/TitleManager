package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.api.TitleManagerCoreApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.util.*

@Serializable
data class GradientsConfiguration(
    val gradients: Map<String, GradientConfiguration>
) {
    @Transient
    private val caseInsensitiveGradients = TreeMap<String, GradientConfiguration>(String.CASE_INSENSITIVE_ORDER)

    init {
        gradients.forEach { (name, gradient) ->
            gradient.validate(name)
            caseInsensitiveGradients[name] = gradient
        }
    }

    fun findGradient(name: String): GradientConfiguration? {
        return caseInsensitiveGradients[name]
    }
}

@SerialName("GradientConfigurationConfiguration")
@Serializable
data class GradientConfiguration(
    val colorSpace: String,
    val precision: Int,
    val colors: List<String>
) {
    internal fun validate(name: String) {
        require(colorSpace.lowercase() in setOf("hsl", "hsl long", "oklch", "oklch long")) {
            "Gradient color space must be HSL, HSL Long, OKLCH or OKLCH Long. Found '$colorSpace' in '$name'."
        }
        require(precision > 0) { "Gradient '$name' precision must be greater than zero, got $precision" }
        require(colors.size >= 2) { "Gradient '$name' must contain at least two colors, got $colors" }
        for (color in colors) {
            try {
                TitleManagerCoreApi.parseColor(color)
            } catch (error: IllegalArgumentException) {
                throw IllegalArgumentException("Invalid color '$color' in gradient '$name'. ${error.message}", error)
            }
        }
    }

    private val gradient by lazy {
        TitleManagerCoreApi.createGradient(colors.toTypedArray(), colorSpace)
    }

    private val radialGradient by lazy {
        val mirrored = colors + colors.dropLast(1).asReversed()
        TitleManagerCoreApi.createGradient(mirrored.toTypedArray(), colorSpace)
    }

    val cachedColors: List<String> by lazy { getColors(false) }

    val cachedRadialColors: List<String> by lazy { getColors(true) }

    fun getColors(isRadial: Boolean, precision: Int = this.precision): List<String> {
        val sampler = if (isRadial) radialGradient else gradient
        return List(precision) { index ->
            TitleManagerCoreApi.legacyRgbIntColorCode(sampler.sampleRgb(index.toDouble() / precision))
        }
    }
}
