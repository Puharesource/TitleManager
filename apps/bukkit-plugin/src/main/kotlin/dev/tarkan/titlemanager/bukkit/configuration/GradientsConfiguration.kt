package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.api.NamedGradient
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import net.kyori.adventure.text.format.TextColor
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
    internal val animation by lazy { NamedGradient(colors.toTypedArray(), colorSpace) }

    internal fun validate(name: String) {
        require(precision > 0) { "Gradient '$name' precision must be greater than zero, got $precision" }
        require(colors.size >= 2) { "Gradient '$name' must contain at least two colors, got $colors" }
        try {
            // Resolve the sampler at load time so a bad stop cannot fail during a HUD update.
            animation
        } catch (error: IllegalArgumentException) {
            throw IllegalArgumentException("Invalid gradient '$name'. ${error.message}", error)
        }
    }

    val cachedColors: List<String> by lazy { getColors(false) }

    val cachedRadialColors: List<String> by lazy { getColors(true) }

    internal val textColors by lazy { textColors(false, precision) }
    internal val radialTextColors by lazy { textColors(true, precision) }

    internal fun textColors(isRadial: Boolean, precision: Int): List<TextColor> =
        animation.sampleRgbColors(precision, isRadial).map { TextColor.color(it) }

    fun getColors(isRadial: Boolean, precision: Int = this.precision): List<String> =
        animation.sampleColors(precision, isRadial).asList()
}
