package dev.tarkan.titlemanager.parser.animation

import dev.tarkan.titlemanager.animation.Animation
import dev.tarkan.titlemanager.animation.CombinedAnimation
import dev.tarkan.titlemanager.animation.SequenceAnimation
import dev.tarkan.titlemanager.animation.StaticAnimation
import dev.tarkan.titlemanager.animation.VariablePlaceholderAnimation
import dev.tarkan.titlemanager.parser.IntermediaryAnimationPlaceholderNode
import dev.tarkan.titlemanager.parser.IntermediaryLineNode
import dev.tarkan.titlemanager.parser.IntermediaryParsedAnimationLine
import dev.tarkan.titlemanager.parser.IntermediaryTextNode
import dev.tarkan.titlemanager.parser.IntermediaryVariablePlaceholderNode
import dev.tarkan.titlemanager.parser.placeholder.animation.AnimationPlaceholderRegistry
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import dev.tarkan.titlemanager.time.TimedItem
import dev.tarkan.titlemanager.time.Timing

class AnimationParser<TContext>(
    private val animationPlaceholderRegistry: AnimationPlaceholderRegistry<TContext>,
    private val compileVariable: (IntermediaryVariablePlaceholderNode, Timing) -> Animation<TContext, String>?
) {
    constructor(
        variablePlaceholderRegistry: VariablePlaceholderRegistry<TContext>,
        animationPlaceholderRegistry: AnimationPlaceholderRegistry<TContext>
    ) : this(animationPlaceholderRegistry, { node, timing ->
        variablePlaceholderRegistry[node.id]?.let { VariablePlaceholderAnimation(it, timing, node.data) }
    })

    private companion object {
        private const val UNKNOWN_VARIABLE_PLACEHOLDER = "Unknown-Variable-Placeholder"
        private const val UNKNOWN_ANIMATION_PLACEHOLDER = "Unknown-Animation-Placeholder"
    }

    fun parseAnimation(line: IntermediaryParsedAnimationLine): Animation<TContext, String> {
        val parsedLines = line.parse().map { it.toParsedString(line.timing) }

        return CombinedAnimation(parsedLines)
    }

    fun parseAnimation(lines: List<IntermediaryParsedAnimationLine>): Animation<TContext, String> {
        val parsedLines = lines.map { parseAnimation(it) }

        return SequenceAnimation(parsedLines)
    }

    private fun IntermediaryLineNode.toParsedString(timing: Timing = Timing.default): Animation<TContext, String> {
        return when(this) {
            is IntermediaryTextNode -> StaticAnimation(TimedItem(timing, text))
            is IntermediaryVariablePlaceholderNode -> compileVariable(this, timing) ?: StaticAnimation(TimedItem(Timing.never, UNKNOWN_VARIABLE_PLACEHOLDER))
            is IntermediaryAnimationPlaceholderNode -> animationPlaceholderRegistry[id]?.compile(data) ?: StaticAnimation(TimedItem(Timing.never, UNKNOWN_ANIMATION_PLACEHOLDER))
            else -> throw IllegalArgumentException("Unknown IntermediaryLineNode")
        }
    }
}