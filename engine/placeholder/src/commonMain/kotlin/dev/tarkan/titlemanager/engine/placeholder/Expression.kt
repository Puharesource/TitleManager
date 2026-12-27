package dev.tarkan.titlemanager.engine.placeholder

/** One part of a line, before resolving aliases, looking up providers or starting playback. */
interface Expression

/** Text supplied by the author. */
data class Literal(val text: String) : Expression

/** A Placeholder request. An omitted argument is null, distinct from an empty string. */
data class Variable(val id: String, val data: String?) : Expression

/** An animation request. The effect decides whether its argument contains more expressions. */
data class AnimationCall(val id: String, val data: String?) : Expression

/** Parse one line without depending on a registry or a recipient. */
fun interface ExpressionParser {
    fun parse(text: String): List<Expression>
}
