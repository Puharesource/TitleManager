package dev.tarkan.titlemanager.bukkit.plugin

import dev.tarkan.titlemanager.bukkit.animation.HudFrame
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.bukkit.configuration.PlaceholderConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.parser.IntermediaryParsedAnimationLine
import dev.tarkan.titlemanager.parser.IntermediaryTextNode
import dev.tarkan.titlemanager.parser.IntermediaryVariablePlaceholderNode
import dev.tarkan.titlemanager.parser.placeholder.variable.StringDataVariablePlaceholder
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import dev.tarkan.titlemanager.time.Timing

/** Bind references after all names have been registered, including forward references. */
internal class ComputedAlias(val name: String, private val source: String) : StringDataVariablePlaceholder<PlayerContext>(name.lowercase()) {
    private lateinit var parts: List<Part>
    private data class Part(val literal: String = "", val pipeline: PlaceholderPipeline? = null)

    override val refreshWhileVisible by lazy { references.any { it.variable.refreshWhileVisible } }
    val singleExpression get() = parts.singleOrNull()?.pipeline
    val references get() = parts.mapNotNull { it.pipeline }

    fun compile(variables: VariablePlaceholderRegistry<PlayerContext>, placeholders: PlaceholderConfiguration) {
        parts = IntermediaryParsedAnimationLine(Timing.default, source).parseVariables().map { node ->
            when (node) {
                is IntermediaryTextNode -> {
                    require("%{" !in node.text) { "Use a placeholder name inside matching %{...} braces." }
                    Part(node.text)
                }

                is IntermediaryVariablePlaceholderNode -> Part(
                    pipeline = requireNotNull(variables.compilePipeline(node, placeholders)) {
                        "Unknown placeholder '${node.id}'."
                    },
                )

                else -> error("Unexpected alias node $node")
            }
        }
    }

    fun value(context: PlayerContext, format: TextFormat, hasOuterDefault: Boolean = false): PlaceholderValue {
        // A single expression retains its raw numeric value. Only a text template joins displays.
        singleExpression?.let { return it.resolve(context, format, hasOuterDefault) }
        if (format == TextFormat.LEGACY) {
            return PlaceholderValue(parts.joinToString("") { it.pipeline?.resolve(context, format)?.display ?: it.literal })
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
            throw ConfigurationException("placeholder.yml: aliases.${alias.name}: Circular reference $chain. Remove the repeated reference.")
        }
        try {
            alias.compile(variables, placeholders)
        } catch (failure: IllegalArgumentException) {
            throw ConfigurationException("placeholder.yml: aliases.${alias.name}: ${failure.message}", failure)
        }
        for (reference in alias.references) {
            (reference.variable as? ComputedAlias)?.let(::visit)
        }
        path.remove(alias)
        compiled += alias
    }
    aliases.forEach(::visit)
}
