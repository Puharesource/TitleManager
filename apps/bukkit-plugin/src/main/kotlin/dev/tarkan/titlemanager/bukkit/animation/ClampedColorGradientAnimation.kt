package dev.tarkan.titlemanager.bukkit.animation

import dev.tarkan.titlemanager.animation.internal.GradientArgument
import dev.tarkan.titlemanager.bukkit.configuration.GradientConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.GradientsConfiguration
import dev.tarkan.titlemanager.parser.animation.serialization.AnimationDataSerializer
import dev.tarkan.titlemanager.time.Timing

class ClampedColorGradientAnimation<TContext>(timing: Timing?, private val gradient: GradientConfiguration, separator: String, text: String) : GradientAnimation<TContext>(timing, separator, text) {
    private val regularGradient by lazy { gradient.getColors(false, checkNotNull(characters).size + 1) }
    private val radialGradient by lazy { gradient.getColors(true, checkNotNull(characters).size + 1) }

    override fun colors(radial: Boolean) = if (radial) radialGradient else regularGradient

    data class Data(val timing: Timing? = null, val gradientName: String, val gradient: GradientConfiguration, val separator: String, val text: String)

    class DataSerializer(private val config: GradientsConfiguration) : AnimationDataSerializer<Data> {
        override fun serialize(data: Data?): String {
            requireNotNull(data) { "No data found" }

            return buildString {
                if (data.timing != null) {
                    append(data.timing.toSerializedString())
                }

                append(data.gradientName)
            }
        }

        override fun deserialize(serializedString: String?): Data {
            val argument = GradientArgument(serializedString, cycle = false)
            val gradient = config.findGradient(argument.name) ?: throw IllegalArgumentException("No gradient with name '${argument.name}' found")
            return Data(argument.timing, argument.name, gradient, argument.separator, argument.text)
        }

        private fun Timing.toSerializedString() = "[$fadeInMilliseconds;$stayMilliseconds;$fadeOutMilliseconds]"
    }
}
