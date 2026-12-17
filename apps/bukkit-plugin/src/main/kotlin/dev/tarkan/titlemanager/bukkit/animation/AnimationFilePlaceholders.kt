package dev.tarkan.titlemanager.bukkit.animation

import dev.tarkan.titlemanager.bukkit.configuration.GradientsConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.PlaceholderConfiguration
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.plugin.playerAnimationParser
import dev.tarkan.titlemanager.bukkit.extensions.color
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.animation.AnimationParser
import dev.tarkan.titlemanager.parser.animation.serialization.StringAnimationDataSerializer
import dev.tarkan.titlemanager.parser.placeholder.animation.AnimationPlaceholderRegistry
import dev.tarkan.titlemanager.parser.placeholder.animation.addCoreAnimationPlaceholders
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import java.nio.file.Path
import kotlin.io.path.nameWithoutExtension
import kotlin.io.path.readText

fun <TContext> AnimationPlaceholderRegistry.Builder<TContext>.addAnimationFilePlaceholders(
    animationFiles: Iterable<Path>,
    intermediaryParser: IntermediaryParser,
    animationParser: () -> AnimationParser<TContext>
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
    animationParser: () -> AnimationParser<TContext>
) = AnimationPlaceholderRegistry.build<TContext> {
    addCoreAnimationPlaceholders(shineColor)
    addSimple("cycle", dataSerializer = ColorCycleAnimation.DataSerializer(gradients)) {
        ColorCycleAnimation(it?.timing, it!!.gradient)
    }
    addSimple("gradient", dataSerializer = ColorGradientAnimation.DataSerializer(gradients)) {
        ColorGradientAnimation(it?.timing, it!!.gradient, it.separator, it.text)
    }
    addSimple("cgradient", dataSerializer = ClampedColorGradientAnimation.DataSerializer(gradients)) {
        ClampedColorGradientAnimation(it?.timing, it!!.gradient, it.separator, it.text)
    }
    addAnimationFilePlaceholders(animationFiles, intermediaryParser, animationParser)
}

/** Escape values at the variable boundary, including those in nested animation files.
 * Only the administrator's own frames supply MiniMessage tags. */
internal class MiniMessageAnimations(
    variables: VariablePlaceholderRegistry<PlayerContext>,
    placeholders: PlaceholderConfiguration,
    gradients: GradientsConfiguration,
    files: List<Path>,
    lines: IntermediaryParser
) {
    private val createParser = { legacyColors: Boolean, nested: () -> AnimationParser<PlayerContext> ->
        val registry = animationPlaceholders(gradients, files, lines, String::color, nested)
        playerAnimationParser(variables, registry, placeholders, legacyColors) { it.replace("\\", "\\\\").replace("<", "\\<") }
    }

    val parser: AnimationParser<PlayerContext> by lazy { createParser(false) { parser } }
    val mixedParser: AnimationParser<PlayerContext> by lazy { createParser(true) { mixedParser } }
}
