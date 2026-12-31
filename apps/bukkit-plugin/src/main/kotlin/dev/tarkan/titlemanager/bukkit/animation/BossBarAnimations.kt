package dev.tarkan.titlemanager.bukkit.animation

import dev.tarkan.titlemanager.animation.AnimationTimeline
import dev.tarkan.titlemanager.animation.StaticAnimation
import dev.tarkan.titlemanager.animation.VariablePlaceholderAnimation
import dev.tarkan.titlemanager.animation.mapFrames
import dev.tarkan.titlemanager.bukkit.configuration.GradientsConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.PlaceholderConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.extensions.color
import dev.tarkan.titlemanager.bukkit.integration.ExternalRefresh
import dev.tarkan.titlemanager.bukkit.integration.legacyAnimation
import dev.tarkan.titlemanager.bukkit.plugin.PlayerVariable
import dev.tarkan.titlemanager.bukkit.plugin.compilePipeline
import dev.tarkan.titlemanager.bukkit.plugin.legacyFrame
import dev.tarkan.titlemanager.engine.placeholder.Literal
import dev.tarkan.titlemanager.engine.placeholder.Variable
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.animation.AnimationParser
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import dev.tarkan.titlemanager.time.TimedItem

/** Preserve missing values and raw numbers through nested files so a bad frame
 * can be discarded without replacing the other properties of a visible bar. */
internal class BossBarAnimations(
    private val variables: VariablePlaceholderRegistry<PlayerContext>,
    private val placeholders: PlaceholderConfiguration,
    private val gradients: GradientsConfiguration,
    private val files: Map<String, String>,
    private val lines: IntermediaryParser,
    private val rich: MiniMessageAnimations,
) {
    private val parsers = mutableMapOf<Boolean, AnimationParser<PlayerContext>>()

    private fun parser(numeric: Boolean): AnimationParser<PlayerContext> = parsers.getOrPut(numeric) {
        val registry = animationPlaceholders(gradients, files, lines, String::color) { parser(numeric) }
        AnimationParser(registry) { node, timing ->
            val pipeline = variables.compilePipeline(node, placeholders)
            if (pipeline == null) {
                val missing = PlayerVariable(node.id) { _, _ -> error("Unknown placeholder '${node.id}'") }
                return@AnimationParser VariablePlaceholderAnimation(missing, timing, node.data)
            }
            if (!numeric && pipeline.direct && node.data == null &&
                (pipeline.variable.id == "balance" || pipeline.variable.id == "group")
            ) {
                return@AnimationParser StaticAnimation(TimedItem(timing, "%{${pipeline.variable.id}}"))
            }
            VariablePlaceholderAnimation(pipeline.variable, timing) { context ->
                val value = pipeline.resolve(context, TextFormat.LEGACY, hasOuterDefault = true)
                require(value.available)
                if (numeric) value.number?.toPlainString() ?: value.display else value.legacyFrame()
            }
        }
    }

    fun fixed(source: String): Boolean = lines.parseLine(source).parse().all { node ->
        when (node) {
            is Literal -> !ExternalRefresh.token.containsMatchIn(node.text) && !rich.hasLiveIcon(node.text)

            is Variable -> {
                val variable = variables[node.id]
                variable != null && (!variable.usesContext || variable.id == "name")
            }

            else -> false
        }
    }

    fun timeline(context: PlayerContext, source: String, format: TextFormat, numeric: Boolean): AnimationTimeline<() -> HudFrame> {
        val line = lines.parseLine(source)
        val animation = if (!numeric && format != TextFormat.LEGACY) {
            rich.parse(line, format, requireAvailable = true, persistent = true)
        } else {
            parser(numeric).legacyAnimation(line).mapFrames(::HudFrame)
        }
        return AnimationTimeline.fromTimedItems(animation.singleIterationRenderers(context, true))
    }
}
