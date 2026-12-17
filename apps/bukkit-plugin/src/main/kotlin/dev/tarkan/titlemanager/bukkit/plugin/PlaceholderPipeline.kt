package dev.tarkan.titlemanager.bukkit.plugin

import dev.tarkan.titlemanager.animation.VariablePlaceholderAnimation
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.parser.IntermediaryVariablePlaceholderNode
import dev.tarkan.titlemanager.parser.animation.AnimationParser
import dev.tarkan.titlemanager.parser.placeholder.animation.AnimationPlaceholderRegistry
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholder
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

internal fun playerAnimationParser(
    variables: VariablePlaceholderRegistry<PlayerContext>,
    animations: AnimationPlaceholderRegistry<PlayerContext>,
    escape: (String) -> String = { it }
) = AnimationParser(animations) { node, timing ->
    val pipeline = try {
        variables.compilePipeline(node)
    } catch (_: IllegalArgumentException) {
        // Commands may bypass configuration validation. Recover just this one expression.
        val variable = variables[node.id.substringBefore('|')] ?: return@AnimationParser null
        val data = node.data?.takeUnless { '|' in node.id }?.splitLiteral('|')?.first()
        PlaceholderPipeline(variable, data, emptyList(), invalid = true)
    } ?: return@AnimationParser null
    VariablePlaceholderAnimation(pipeline.variable, timing) { context -> escape(pipeline.render(context)) }
}

internal class Transformation(
    val name: String,
    val fallback: String? = null,
    val apply: (PlaceholderValue) -> PlaceholderValue
)

internal class PlaceholderPipeline(
    val variable: VariablePlaceholder<PlayerContext, String>,
    private val data: String?,
    private val operations: List<Transformation>,
    private val invalid: Boolean = false
) {
    val fallback = operations.firstNotNullOfOrNull { it.fallback }

    fun render(context: PlayerContext): String {
        if (invalid) context.plugin.hudFormatting.transformation(variable.id, "syntax")
        var original = ""
        var step = "lookup"
        try {
            if (operations.isEmpty()) return variable.processReplace(data, context)
            var value = if (variable is PlayerVariable) variable.value(data, context)
                else PlaceholderValue(variable.processReplace(data, context))
            original = value.display
            if (!value.available || original.isEmpty()) {
                if (fallback == null) context.plugin.hudFormatting.transformation(variable.id, step)
                return fallback ?: original
            }
            for (operation in operations) {
                step = operation.name
                value = operation.apply(value)
            }
            return value.display
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            if (fallback != null) return fallback
            context.plugin.hudFormatting.transformation(variable.id, step)
            return original
        }
    }
}

internal fun VariablePlaceholderRegistry<PlayerContext>.compilePipeline(
    node: IntermediaryVariablePlaceholderNode
): PlaceholderPipeline? {
    // A registered alias may itself contain a pipe. The gradient payload is free-form legacy text.
    get(node.id)?.let { exact ->
        if (exact.id == "gradient" || '|' in node.id) {
            return PlaceholderPipeline(exact, node.data?.replace("\\|", "|"), emptyList())
        }
    }
    val id = node.id.substringBefore('|')
    val variable = get(id)
    val payload = node.id.removePrefix(id) + (node.data?.let { ":$it" } ?: "")
    if (variable == null) {
        require('|' !in payload && !id.startsWith("builtin:", ignoreCase = true)) {
            "Unknown placeholder '$id' in %{$id$payload}."
        }
        return null
    }
    val parts = payload.splitLiteral('|')
    var data = parts.first().takeIf { it.startsWith(':') }?.drop(1)
    val operations = mutableListOf<Transformation>()
    if (data != null && variable is PlayerVariable && variable.shorthand != null) {
        operations += when (variable.shorthand) {
            Shorthand.PRECISION -> operation("round:$data")
            Shorthand.CASE -> {
                require(data == "upper" || data == "lower") { "'$id' expects upper or lower." }
                operation(data)
            }
        }
        data = null
    }
    for (source in parts.drop(1)) operations += operation(source)
    return PlaceholderPipeline(variable, data, operations)
}

// Consume only the current separator's escape so a later argument split still sees escaped colons.
private fun String.splitLiteral(separator: Char): List<String> {
    if (separator !in this) return listOf(this)
    val result = mutableListOf<String>()
    val part = StringBuilder()
    var index = 0
    while (index < length) {
        val ch = this[index++]
        when {
            ch == '\\' && getOrNull(index) == separator -> part.append(this[index++])
            ch == separator -> {
                result += part.toString()
                part.clear()
            }
            else -> part.append(ch)
        }
    }
    result += part.toString()
    return result
}

private fun PlaceholderValue.numeric(): BigDecimal {
    number?.let { return it }
    // A player's name can look like an exponent. Only expand plain decimal text.
    require(!display.contains('e', ignoreCase = true))
    return display.toBigDecimal()
}

private val arity = mapOf("number" to 0, "round" to 1, "default" to 1, "upper" to 0, "lower" to 0, "replace" to 2)

private fun operation(source: String): Transformation {
    val parts = source.splitLiteral(':')
    val name = parts.first()
    require(name.isNotEmpty()) { "Remove the empty transformation after '|'." }
    val count = requireNotNull(arity[name]) { "Unknown transformation '$name'. Use ${arity.keys.joinToString()}." }
    require(parts.size == count + 1) { "'$name' expects $count argument${if (count == 1) "" else "s"}." }
    return when (name) {
        "default" -> Transformation(name, parts[1]) { if (it.display.isEmpty()) PlaceholderValue(parts[1]) else it }
        "number" -> Transformation(name) { value ->
            val number = value.numeric()
            val format = NumberFormat.getNumberInstance(Locale.US).apply { maximumFractionDigits = number.scale().coerceAtLeast(0) }
            PlaceholderValue(format.format(number), number)
        }
        "round" -> {
            val precision = parts[1].toIntOrNull()
            require(precision != null && precision in 0..12) { "'round' expects a precision from 0 to 12, got '${parts[1]}'." }
            Transformation(name) { value ->
                val number = value.numeric().setScale(precision, RoundingMode.HALF_UP)
                PlaceholderValue(number.stripTrailingZeros().toPlainString(), number)
            }
        }
        "upper" -> editText(name) { it.uppercase() }
        "lower" -> editText(name) { it.lowercase() }
        "replace" -> {
            require(parts[1].isNotEmpty()) { "'replace' expects nonempty search text." }
            editText(name) { it.replace(parts[1], parts[2]) }
        }
        else -> error("Missing transformation '$name'")
    }
}

private val legacyRuns = Regex("""§[0-9a-fk-orx]|[^§]+|§""", RegexOption.IGNORE_CASE)

private fun editText(name: String, edit: (String) -> String) = Transformation(name) { value ->
    PlaceholderValue(legacyRuns.replace(value.display) { run ->
        if (run.value.startsWith('§')) run.value else edit(run.value)
    })
}
