package dev.tarkan.titlemanager.parser

import dev.tarkan.titlemanager.engine.placeholder.Expression
import dev.tarkan.titlemanager.minecraft.expressions.MinecraftGrammar
import dev.tarkan.titlemanager.time.Timing

/** Standalone animation line. Include the grammar in equality for shared frame preparation. */
data class IntermediaryParsedAnimationLine(val timing: Timing, val text: String, val grammar: MinecraftGrammar) {
    constructor(timing: Timing, text: String) : this(timing, text, MinecraftGrammar.LEGACY)

    fun parse(): List<Expression> = grammar.parse(text)

    fun parseVariables(): List<Expression> = grammar.parseVariables(text)
}
