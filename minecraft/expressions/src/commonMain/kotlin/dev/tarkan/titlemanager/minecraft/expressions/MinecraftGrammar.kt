package dev.tarkan.titlemanager.minecraft.expressions

import dev.tarkan.titlemanager.engine.placeholder.AnimationCall
import dev.tarkan.titlemanager.engine.placeholder.Expression
import dev.tarkan.titlemanager.engine.placeholder.ExpressionParser
import dev.tarkan.titlemanager.engine.placeholder.Literal
import dev.tarkan.titlemanager.engine.placeholder.Variable

/** Select at the document boundary. Never derive the grammar from installed extensions. */
enum class MinecraftGrammar : ExpressionParser {
    /** The first colon starts the argument, except for the reserved builtin: prefix on Placeholders. */
    LEGACY,

    /** A double colon after a namespace qualifies the name. A following colon starts the argument. */
    QUALIFIED,
    ;

    override fun parse(text: String): List<Expression> = buildList {
        // An effect owns its argument, including any nested Placeholder syntax.
        split(text, animations, ::AnimationCall) { variables(it) }
    }

    /** Alias definitions allow Placeholders and leave animation syntax literal. */
    fun parseVariables(text: String): List<Expression> = buildList { variables(text) }

    private fun MutableList<Expression>.variables(text: String) {
        split(text, placeholders, ::Variable) { add(Literal(it)) }
    }

    private inline fun MutableList<Expression>.split(
        text: String,
        pattern: Regex,
        reference: (String, String?) -> Expression,
        literal: (String) -> Unit,
    ) {
        var offset = 0
        for (match in pattern.findAll(text)) {
            if (offset < match.range.first) literal(text.substring(offset, match.range.first))
            val id = match.groupValues[1]
            val argument = match.groups[2]?.value?.let { unescape(it, pattern == animations) }
            add(parseReference(id, argument, reference))
            offset = match.range.last + 1
        }
        if (offset < text.length || offset == 0) literal(text.substring(offset))
    }

    private inline fun parseReference(
        id: String,
        argument: String?,
        create: (String, String?) -> Expression,
    ): Expression {
        // Colons inside builtin: requests or a transformation already belong to an argument.
        if (this == LEGACY || argument?.startsWith(':') != true || ':' in id || '|' in id) {
            return create(id, argument)
        }
        val end = argument.indexOf(':', startIndex = 1)
        if (end < 0) return create(id + argument, null)
        return create(id + argument.take(end), argument.drop(end + 1))
    }

    private fun unescape(data: String, animation: Boolean): String {
        if ("\\}" !in data) return data
        if (this == LEGACY || !animation || "%{" !in data) return data.replace("\\}", "}")
        // A nested Placeholder consumes its own escapes when the effect parses the argument.
        return nestedOrEscape.replace(data) { if (it.value == "\\}") "}" else it.value }
    }
}

private const val NESTED = """%\{(?:[^}\\]|\\.)*\}"""
private val nestedOrEscape = Regex("""$NESTED|\\\}""")
private val animations = Regex("""\$\{([^}:]+)(?::((?:$NESTED|[^}\\]|\\.)*))?\}""")
private val placeholders = Regex("""%\{((?:builtin:)?[^}:]+)(?::((?:[^}\\]|\\.)*))?\}""", RegexOption.IGNORE_CASE)
