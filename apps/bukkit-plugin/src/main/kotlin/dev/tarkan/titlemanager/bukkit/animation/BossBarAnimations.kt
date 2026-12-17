package dev.tarkan.titlemanager.bukkit.animation

import dev.tarkan.titlemanager.animation.AnimationTimeline
import dev.tarkan.titlemanager.animation.TimelineAnimation
import dev.tarkan.titlemanager.animation.VariablePlaceholderAnimation
import dev.tarkan.titlemanager.bukkit.configuration.GradientsConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.PlaceholderConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.extensions.color
import dev.tarkan.titlemanager.bukkit.plugin.PlayerVariable
import dev.tarkan.titlemanager.bukkit.plugin.compilePipeline
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.animation.AnimationParser
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import java.nio.file.Path

/** Preserve missing values and raw numbers through nested files so a bad frame
 * can be discarded without replacing the other properties of a visible bar. */
internal class BossBarAnimations(
    private val variables: VariablePlaceholderRegistry<PlayerContext>,
    private val placeholders: PlaceholderConfiguration,
    private val gradients: GradientsConfiguration,
    private val files: List<Path>,
    private val lines: IntermediaryParser
) {
    private val parsers = mutableMapOf<TextFormat?, AnimationParser<PlayerContext>>()

    private fun parser(format: TextFormat?): AnimationParser<PlayerContext> = parsers.getOrPut(format) {
        val registry = animationPlaceholders(gradients, files, lines, String::color) { parser(format) }
        AnimationParser(registry) { node, timing ->
            val pipeline = variables.compilePipeline(node, placeholders)
            if (pipeline == null) {
                val missing = PlayerVariable(node.id) { _, _ -> error("Unknown placeholder '${node.id}'") }
                return@AnimationParser VariablePlaceholderAnimation(missing, timing, node.data)
            }
            VariablePlaceholderAnimation(pipeline.variable, timing) { context ->
                val value = pipeline.resolve(context, format != TextFormat.MINIMESSAGE, hasOuterDefault = true)
                require(value.available)
                when (format) {
                    null -> value.number?.toPlainString() ?: value.display
                    TextFormat.LEGACY -> value.display
                    else -> value.display.replace("\\", "\\\\").replace("<", "\\<")
                }
            }
        }
    }

    fun timeline(context: PlayerContext, source: String, format: TextFormat, numeric: Boolean): AnimationTimeline<() -> String> {
        val animation = parser(if (numeric) null else format).parseAnimation(lines.parseLine(source))
        return AnimationTimeline.fromTimedItems((animation as TimelineAnimation).singleIterationRenderers(context, true))
    }
}
