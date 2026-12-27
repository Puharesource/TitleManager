package dev.tarkan.titlemanager.bukkit.animation

import dev.tarkan.titlemanager.animation.internal.GradientArgument
import dev.tarkan.titlemanager.bukkit.configuration.GradientConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.GradientsConfiguration
import dev.tarkan.titlemanager.parser.animation.serialization.AnimationDataSerializer
import dev.tarkan.titlemanager.time.Timing

class ColorCycleAnimation<TContext>(timing: Timing? = null, private val gradient: GradientConfiguration) : GradientAnimation<TContext>(timing) {
    override fun colors(radial: Boolean) = if (radial) gradient.cachedRadialColors else gradient.cachedColors

    data class Data(val timing: Timing? = null, val gradientName: String, val gradient: GradientConfiguration)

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
            val argument = GradientArgument(serializedString, cycle = true)
            val gradient = config.findGradient(argument.name) ?: throw IllegalArgumentException("No gradient with name '${argument.name}' found.")
            return Data(argument.timing, argument.name, gradient)
        }

        private fun Timing.toSerializedString() = "[$fadeInMilliseconds;$stayMilliseconds;$fadeOutMilliseconds]"
    }
}
