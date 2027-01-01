package dev.tarkan.titlemanager.bukkit.plugin

import dev.tarkan.titlemanager.bukkit.animation.HudFrame
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.bukkit.configuration.PlaceholderConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.extensions.color
import dev.tarkan.titlemanager.bukkit.integration.ExternalRefresh
import dev.tarkan.titlemanager.engine.placeholder.Literal
import dev.tarkan.titlemanager.engine.placeholder.Variable
import dev.tarkan.titlemanager.parser.IntermediaryParsedAnimationLine
import dev.tarkan.titlemanager.parser.placeholder.variable.StringDataVariablePlaceholder
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import dev.tarkan.titlemanager.time.Timing

/** Bind references after all names have been registered, including forward references. */
internal class ComputedAlias(val name: String, private val source: String) : StringDataVariablePlaceholder<PlayerContext>(name.lowercase()) {
    private lateinit var parts: List<Part>
    private data class Part(val literal: String = "", val pipeline: PlaceholderPipeline? = null)

    override val refreshWhileVisible by lazy { references.any { it.variable.refreshWhileVisible } }
    val external: Boolean by lazy { references.any { it.external } }
    val legacyTemplate = source.takeUnless { "%{" in it }
    val singleExpression get() = parts.singleOrNull()?.pipeline
    val references get() = parts.mapNotNull { it.pipeline }

    // Scan only literal fragments at bind time. A raw parameter can itself contain a pipe.
    private fun literal(text: String): List<Part> = buildList {
        require("%{" !in text) { "Use a placeholder name inside matching %{...} braces." }
        var offset = 0
        for (token in ExternalRefresh.token.findAll(text)) {
            if (offset < token.range.first) add(Part(text.substring(offset, token.range.first)))
            val request = token.value.substring(1, token.value.lastIndex)
            add(Part(pipeline = PlaceholderPipeline(externalPlaceholder, request, emptyList())))
            offset = token.range.last + 1
        }
        if (offset < text.length) add(Part(text.substring(offset)))
    }

    fun compile(variables: VariablePlaceholderRegistry<PlayerContext>, placeholders: PlaceholderConfiguration) {
        parts = IntermediaryParsedAnimationLine(Timing.default, source).parseVariables().flatMap { node ->
            when (node) {
                is Literal -> literal(node.text)

                is Variable -> {
                    val pipeline = requireNotNull(variables.compilePipeline(node, placeholders)) {
                        "Unknown placeholder '${node.id}'."
                    }
                    listOf(Part(pipeline = pipeline))
                }

                else -> error("Unexpected alias node $node")
            }
        }
    }

    fun value(context: PlayerContext, format: TextFormat, hasOuterDefault: Boolean = false): PlaceholderValue {
        // A single expression retains its raw numeric value. Only a text template joins displays.
        singleExpression?.let { return it.resolve(context, format, hasOuterDefault) }
        if (format == TextFormat.LEGACY) {
            return PlaceholderValue(parts.joinToString("") { it.pipeline?.resolve(context, format)?.display ?: it.literal.color() })
        }
        val frame = parts.map {
            if (it.pipeline == null) HudFrame(it.literal) else it.pipeline.frame(it.pipeline.resolve(context, format))
        }.reduce(HudFrame::plus)
        return PlaceholderValue.authored(frame.render(format, context))
    }

    override fun processReplace(data: String?, context: PlayerContext) = value(context, TextFormat.LEGACY).display
}

internal fun compileAliases(
    aliases: List<ComputedAlias>,
    variables: VariablePlaceholderRegistry<PlayerContext>,
    placeholders: PlaceholderConfiguration,
) {
    val path = linkedSetOf<ComputedAlias>()
    val compiled = mutableSetOf<ComputedAlias>()
    fun visit(alias: ComputedAlias) {
        if (alias in compiled) return
        if (!path.add(alias)) {
            val chain = (path.toList() + alias).joinToString(" -> ") { it.name }
            throw ConfigurationException("${placeholders.sourceFile}: aliases.${alias.name}: Circular reference $chain. Remove the repeated reference.")
        }
        try {
            alias.compile(variables, placeholders)
        } catch (failure: IllegalArgumentException) {
            throw ConfigurationException("${placeholders.sourceFile}: aliases.${alias.name}: ${failure.message}", failure)
        }
        for (reference in alias.references) {
            (reference.variable as? ComputedAlias)?.let(::visit)
        }
        path.remove(alias)
        compiled += alias
    }
    aliases.forEach(::visit)
}
