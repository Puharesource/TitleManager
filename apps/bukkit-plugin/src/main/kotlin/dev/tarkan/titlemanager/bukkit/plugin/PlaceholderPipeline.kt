package dev.tarkan.titlemanager.bukkit.plugin

import dev.tarkan.titlemanager.animation.StaticAnimation
import dev.tarkan.titlemanager.animation.VariableAnimation
import dev.tarkan.titlemanager.animation.VariablePlaceholderAnimation
import dev.tarkan.titlemanager.bukkit.animation.HudFrame
import dev.tarkan.titlemanager.bukkit.configuration.PlaceholderConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.extensions.color
import dev.tarkan.titlemanager.bukkit.integration.legacyInsertion
import dev.tarkan.titlemanager.bukkit.integration.legacySource
import dev.tarkan.titlemanager.engine.placeholder.Variable
import dev.tarkan.titlemanager.parser.animation.AnimationParser
import dev.tarkan.titlemanager.parser.placeholder.animation.AnimationPlaceholderRegistry
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholder
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import dev.tarkan.titlemanager.time.TimedItem
import kotlin.coroutines.cancellation.CancellationException

internal fun playerAnimationParser(
    variables: VariablePlaceholderRegistry<PlayerContext>,
    animations: AnimationPlaceholderRegistry<PlayerContext>,
    placeholders: PlaceholderConfiguration,
    persistent: Boolean = false,
) = AnimationParser(animations) { node, timing ->
    val pipeline = variables.commandPipeline(node, placeholders) ?: return@AnimationParser null
    // A legacy alias with only raw requests can still use the field's own refresh policy.
    if (pipeline.direct && !persistent) {
        (pipeline.variable as? ComputedAlias)?.legacyTemplate?.let {
            return@AnimationParser StaticAnimation(TimedItem(timing, it.legacySource()))
        }
    }
    // Defer plain Vault requests, including those in animation files, to the display's refresh policy.
    if (node.data == null && '|' !in node.id && pipeline.variable.id in setOf("balance", "group") && !(persistent && placeholders.usesTickRefresh)) {
        return@AnimationParser StaticAnimation(TimedItem(timing, "%{${pipeline.variable.id}}"))
    }
    if (persistent && pipeline.external) {
        return@AnimationParser object : VariableAnimation<PlayerContext, String>(pipeline.variable, timing, {
            pipeline.resolve(it, TextFormat.LEGACY).legacyFrame()
        }) {
            override val refreshWhileVisible = true
        }
    }
    // Live shared values are already formatted. A transformed occurrence must run its own pipeline.
    VariablePlaceholderAnimation(pipeline.variable, timing, node.data, useSharedValue = pipeline.direct) { context ->
        if (!pipeline.external) context.plugin.hudObserver?.lookup()
        pipeline.resolve(context, TextFormat.LEGACY).legacyFrame()
    }
}

private fun VariablePlaceholderRegistry<PlayerContext>.commandPipeline(node: Variable, placeholders: PlaceholderConfiguration): PlaceholderPipeline? {
    return try {
        compilePipeline(node, placeholders, recoverInvalidSteps = true)
    } catch (_: IllegalArgumentException) {
        // Commands may bypass configuration validation. Recover just this one expression.
        val variable = this[node.id.substringBefore('|')] ?: return null
        val data = node.data?.takeUnless { '|' in node.id }?.splitLiteral('|')?.first()
        PlaceholderPipeline(variable, data, emptyList(), invalid = true)
    }
}

// Escape only the final insertion. Nested aliases and transformations need the original characters.
internal fun PlaceholderValue.legacyFrame() = if (configuredText) display.legacySource() else display.legacyInsertion()

internal class Transformation(
    val name: String,
    val fallback: String? = null,
    val apply: (PlaceholderValue) -> PlaceholderValue,
)

private val emptyValue = PlaceholderValue("")

internal class PlaceholderPipeline(
    val variable: VariablePlaceholder<PlayerContext, String>,
    private val data: String?,
    private val operations: List<Transformation>,
    private val invalid: Boolean = false,
) {
    val direct get() = operations.isEmpty() && !invalid
    val externalRequest = data?.takeIf { variable === externalPlaceholder }
    private val providerKey = when {
        externalRequest != null -> "%$externalRequest%"
        variable is PlayerVariable && (variable.id == "balance" || variable.id == "group") -> "%{${variable.id}}"
        else -> null
    }
    val refreshKey: String? get() = providerKey ?: (variable as? ComputedAlias)?.singleExpression?.refreshKey
    val external: Boolean get() = providerKey != null || (variable as? ComputedAlias)?.external == true
    private val provider = if (externalRequest != null) "papi:$externalRequest" else variable.id
    val fallback = operations.firstNotNullOfOrNull { it.fallback }

    // A standalone colour directive deliberately styles the following text.
    // Once transformed, its result is ordinary data like any other replacement.
    fun frame(value: PlaceholderValue) = if (variable.id == "color" && operations.isEmpty()) {
        HudFrame(value.display)
    } else {
        HudFrame(value.asComponent(), value.available)
    }

    private fun lookup(context: PlayerContext, format: TextFormat, hasOuterDefault: Boolean): PlaceholderValue {
        var original = providerKey?.let(context::requestValue) ?: when (variable) {
            is PlayerVariable -> variable.value(data, context)
            is CountdownPlaceholder -> variable.value(context)
            is ComputedAlias -> variable.value(context, format, hasOuterDefault || fallback != null)
            else -> PlaceholderValue(variable.processReplace(data, context))
        }
        if (format == TextFormat.LEGACY) {
            // Both the alias source and the inline gradient body are authored text.
            if ((original.configuredText || variable.id == "gradient") && '&' in original.display) {
                original = original.copy(display = original.display.color())
            }
        } else if (original.configuredText) {
            original = PlaceholderValue.authored(HudFrame(original.display).render(format, context))
        }
        return original
    }

    fun resolve(context: PlayerContext, format: TextFormat, hasOuterDefault: Boolean = false): PlaceholderValue {
        if (invalid) context.plugin.hudFormatting.transformation(provider, "syntax")
        var original = emptyValue
        var step = "lookup"
        try {
            original = lookup(context, format, hasOuterDefault)
            if (operations.isEmpty() && externalRequest == null) return original
            // A transformation may produce arbitrary data. Never retain markup privileges.
            var value = if (original.configuredText) original.copy(configuredText = false) else original
            var first = 0
            if (!value.available || original.display.isEmpty()) {
                if (fallback == null) {
                    if (!hasOuterDefault) context.plugin.hudFormatting.transformation(provider, step)
                    return original
                }
                first = operations.indexOfFirst { it.fallback != null } + 1
                value = PlaceholderValue(fallback)
            }
            for (index in first until operations.size) {
                val operation = operations[index]
                step = operation.name
                value = operation.apply(value)
            }
            return value
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            if (fallback != null) return PlaceholderValue(fallback)
            if (hasOuterDefault) return original.copy(available = false)
            context.plugin.hudFormatting.transformation(provider, step)
            return original
        }
    }
}

internal fun VariablePlaceholderRegistry<PlayerContext>.compilePipeline(
    node: Variable,
    placeholders: PlaceholderConfiguration,
    recoverInvalidSteps: Boolean = false,
): PlaceholderPipeline? {
    // A registered alias may itself contain a pipe. The gradient payload is free-form legacy text.
    get(node.id)?.let { exact ->
        if (exact.id == "gradient" || '|' in node.id) {
            return PlaceholderPipeline(exact, node.data?.replace("\\|", "|"), emptyList())
        }
    }
    val id = node.id.substringBefore('|')
    val payload = node.id.removePrefix(id) + (node.data?.let { ":$it" } ?: "")
    val parts = payload.splitLiteral('|')
    var data = parts.first().takeIf { it.startsWith(':') }?.drop(1)
    // Bare aliases retain their meaning. Explicit requests select the provider.
    val variable = when {
        node.id.equals("papi", ignoreCase = true) && data != null -> externalPlaceholder
        node.id.equals("countdown", ignoreCase = true) && data != null -> CountdownPlaceholder(data)
        else -> get(id)
    }
    if (variable == null) {
        require('|' !in payload && !id.startsWith("builtin:", ignoreCase = true)) {
            "Unknown placeholder '$id' in %{$id$payload}."
        }
        return null
    }
    if (variable === externalPlaceholder) {
        require(data != null && data.indexOf('_') > 0 && '%' !in data && data.substringBefore('_').none(Char::isWhitespace)) {
            "Use %{papi:identifier_parameters} with one PlaceholderAPI request and no surrounding percent signs."
        }
    }
    val operations = mutableListOf<Transformation>()
    if (data != null && variable is PlayerVariable && variable.shorthand != null) {
        operations += when (variable.shorthand) {
            Shorthand.PRECISION -> placeholders.operation("round:$data")

            Shorthand.CASE -> {
                require(data == "upper" || data == "lower" || data == "title") { "'$id' expects upper, lower or title." }
                placeholders.operation(data)
            }
        }
        data = null
    }
    for (source in parts.drop(1)) {
        operations += try {
            placeholders.operation(source)
        } catch (error: IllegalArgumentException) {
            if (!recoverInvalidSteps) throw error
            // Keep parsing the command so even a later default can recover this step.
            // Avoid retaining a plugin exception after its owner disables.
            val invalid = IllegalArgumentException(error.message)
            Transformation(source.substringBefore(':')) { throw invalid }
        }
    }
    return PlaceholderPipeline(variable, data, operations)
}

// Consume only the current separator's escape so a later argument split still sees escaped colons.
internal fun String.splitLiteral(separator: Char): List<String> {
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

internal val builtInArity = textArity + numericArity

private fun PlaceholderConfiguration.operation(source: String): Transformation {
    val parts = source.splitLiteral(':')
    val name = parts.first()
    require(name.isNotEmpty()) { "Remove the empty transformation after '|'." }
    val count = builtInArity[name] ?: return requireNotNull(transformations?.compile(name, parts.drop(1))) {
        "Unknown transformation '$name'. Use ${builtInArity.keys.joinToString()} or check the plugin that registers it."
    }
    require(parts.size == count + 1) { "'$name' expects $count argument${if (count == 1) "" else "s"}." }
    return if (name in textArity) textOperation(name, parts) else numericOperation(name, parts)
}
