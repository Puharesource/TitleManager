package dev.tarkan.titlemanager.bukkit.animation

import dev.tarkan.titlemanager.bukkit.configuration.GradientsConfiguration
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.animation.AnimationParser
import dev.tarkan.titlemanager.parser.animation.serialization.StringAnimationDataSerializer
import dev.tarkan.titlemanager.parser.placeholder.animation.AnimationPlaceholderRegistry
import dev.tarkan.titlemanager.parser.placeholder.animation.addCoreAnimationPlaceholders
import java.nio.file.Path
import kotlin.io.path.nameWithoutExtension
import kotlin.io.path.readText

fun <TContext> AnimationPlaceholderRegistry.Builder<TContext>.addAnimationFilePlaceholders(
    animationFiles: Iterable<Path>,
    intermediaryParser: IntermediaryParser,
    animationParser: () -> AnimationParser<TContext>,
): AnimationPlaceholderRegistry.Builder<TContext> {
    for (animationFile in animationFiles) {
        addSimple(animationFile.nameWithoutExtension, dataSerializer = StringAnimationDataSerializer) {
            val parsed = intermediaryParser.parseText(animationFile.readText())

            animationParser().parseAnimation(parsed)
        }
    }

    return this
}

internal fun <TContext> animationPlaceholders(
    gradients: GradientsConfiguration,
    animationFiles: Iterable<Path>,
    intermediaryParser: IntermediaryParser,
    shineColor: (String) -> String = { it },
    animationParser: () -> AnimationParser<TContext>,
) = AnimationPlaceholderRegistry.build<TContext> {
    // Existing server files keep their names when a new effect ships.
    addBuiltinAnimations(gradients, shineColor, animationFiles.map { it.nameWithoutExtension.lowercase() }.toSet())
    addAnimationFilePlaceholders(animationFiles, intermediaryParser, animationParser)
}

internal fun <TContext> AnimationPlaceholderRegistry.Builder<TContext>.addBuiltinAnimations(
    gradients: GradientsConfiguration,
    shineColor: (String) -> String,
    existing: Set<String> = emptySet(),
) {
    addCoreAnimationPlaceholders(shineColor, existing)
    addSimple("cycle", dataSerializer = ColorCycleAnimation.DataSerializer(gradients)) {
        ColorCycleAnimation(it?.timing, it!!.gradient)
    }
    addSimple("gradient", dataSerializer = ColorGradientAnimation.DataSerializer(gradients)) {
        ColorGradientAnimation(it?.timing, it!!.gradient, it.separator, it.text)
    }
    addSimple("cgradient", dataSerializer = ClampedColorGradientAnimation.DataSerializer(gradients)) {
        ClampedColorGradientAnimation(it?.timing, it!!.gradient, it.separator, it.text)
    }
}
