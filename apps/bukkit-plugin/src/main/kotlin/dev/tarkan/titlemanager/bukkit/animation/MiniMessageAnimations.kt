package dev.tarkan.titlemanager.bukkit.animation

import dev.tarkan.titlemanager.animation.*
import dev.tarkan.titlemanager.bukkit.configuration.GradientsConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.NamedStyles
import dev.tarkan.titlemanager.bukkit.configuration.PlaceholderConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.extensions.color
import dev.tarkan.titlemanager.bukkit.plugin.compilePipeline
import dev.tarkan.titlemanager.bukkit.text.parseComponent
import dev.tarkan.titlemanager.parser.*
import dev.tarkan.titlemanager.parser.placeholder.animation.AnimationPlaceholderRegistry
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import dev.tarkan.titlemanager.time.TimedItem
import java.nio.file.Path
import kotlin.io.path.nameWithoutExtension
import kotlin.io.path.readText

internal class MiniMessageAnimations(
    private val variables: VariablePlaceholderRegistry<PlayerContext>,
    private val placeholders: PlaceholderConfiguration,
    gradients: GradientsConfiguration,
    files: List<Path>,
    private val lines: IntermediaryParser,
    val namedStyles: NamedStyles
) {
    private val animations = AnimationPlaceholderRegistry.build<PlayerContext> {
        addBuiltinAnimations(gradients, String::color)
    }
    private val sources = files.associateBy { it.nameWithoutExtension.lowercase() }

    fun parse(
        line: IntermediaryParsedAnimationLine,
        format: TextFormat,
        requireAvailable: Boolean = false
    ): TimelineAnimation<PlayerContext, HudFrame> {
        fun literal(text: String) = StaticAnimation<PlayerContext, HudFrame>(TimedItem(line.timing, HudFrame(text)))
        val parts: List<TimelineAnimation<PlayerContext, HudFrame>> = line.parse().map { node ->
            when (node) {
                is IntermediaryTextNode -> literal(node.text)
                is IntermediaryVariablePlaceholderNode -> {
                    val pipeline = variables.compilePipeline(node, placeholders, recoverInvalidSteps = !requireAvailable)
                    if (pipeline == null) {
                        if (!requireAvailable) return@map literal("Unknown-Variable-Placeholder")
                        return@map literal("").mapFrames { error("Unknown placeholder '${node.id}'") }
                    }
                    VariableAnimation(pipeline.variable, line.timing) { context ->
                        val value = pipeline.resolve(context, format, hasOuterDefault = requireAvailable)
                        if (requireAvailable) require(value.available)
                        pipeline.frame(value)
                    }
                }
                is IntermediaryAnimationPlaceholderNode -> {
                    val source = sources[node.id.lowercase()]
                    if (source != null) {
                        FrameSequence(lines.parseText(source.readText()).map { parse(it, format, requireAvailable) })
                            .mapFrames(HudFrame::nested)
                    } else animations[node.id]?.compile(node.data)?.mapFrames {
                        if (node.id.equals("cycle", true)) HudFrame(it) else HudFrame(format.parseComponent(it, namedStyles))
                    } ?: literal("Unknown-Animation-Placeholder")
                }
                else -> error("Unknown animation node")
            }
        }
        return ParallelAnimation(parts, HudFrame::plus)
    }
}
