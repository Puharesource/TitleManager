package dev.tarkan.titlemanager.bukkit.animation

import dev.tarkan.titlemanager.animation.SequenceAnimation
import dev.tarkan.titlemanager.bukkit.configuration.GradientsConfiguration
import dev.tarkan.titlemanager.bukkit.integration.legacyAnimation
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
): AnimationPlaceholderRegistry.Builder<TContext> = addAnimationSources(animationFiles.animationSources(), intermediaryParser, animationParser)

internal fun Iterable<Path>.animationSources() = associate { it.nameWithoutExtension to it.readText() }

private fun <TContext> AnimationPlaceholderRegistry.Builder<TContext>.addAnimationSources(
    sources: Map<String, String>,
    intermediaryParser: IntermediaryParser,
    animationParser: () -> AnimationParser<TContext>,
): AnimationPlaceholderRegistry.Builder<TContext> {
    for ((name, source) in sources) {
        addSimple(name, dataSerializer = StringAnimationDataSerializer) {
            val parser = animationParser()
            SequenceAnimation(intermediaryParser.parseText(source).map { parser.legacyAnimation(it) })
        }
    }

    return this
}

internal fun <TContext> animationPlaceholders(
    gradients: GradientsConfiguration,
    animationFiles: Map<String, String>,
    intermediaryParser: IntermediaryParser,
    shineColor: (String) -> String = { it },
    animationParser: () -> AnimationParser<TContext>,
) = AnimationPlaceholderRegistry.build<TContext> {
    // Existing server files keep their names when a new effect ships.
    addBuiltinAnimations(gradients, shineColor, animationFiles.keys.map { it.lowercase() }.toSet())
    addAnimationSources(animationFiles, intermediaryParser, animationParser)
}

internal fun <TContext> AnimationPlaceholderRegistry.Builder<TContext>.addBuiltinAnimations(
    gradients: GradientsConfiguration,
    shineColor: (String) -> String,
    existing: Set<String> = emptySet(),
) {
    addCoreAnimationPlaceholders(shineColor, existing)
    if ("cycle" !in existing) {
        addSimple("cycle", dataSerializer = ColorCycleAnimation.DataSerializer(gradients)) {
            ColorCycleAnimation(it?.timing, it!!.gradient)
        }
    }
    if ("gradient" !in existing) {
        addSimple("gradient", dataSerializer = ColorGradientAnimation.DataSerializer(gradients)) {
            ColorGradientAnimation(it?.timing, it!!.gradient, it.separator, it.text)
        }
    }
    if ("cgradient" !in existing) {
        addSimple("cgradient", dataSerializer = ClampedColorGradientAnimation.DataSerializer(gradients)) {
            ClampedColorGradientAnimation(it?.timing, it!!.gradient, it.separator, it.text)
        }
    }
}
