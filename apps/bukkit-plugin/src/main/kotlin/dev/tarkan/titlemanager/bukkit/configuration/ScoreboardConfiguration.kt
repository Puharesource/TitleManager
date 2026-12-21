package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.api.Sidebar
import dev.tarkan.titlemanager.bukkit.api.internal.toRichText
import dev.tarkan.titlemanager.bukkit.text.checkSpans
import dev.tarkan.titlemanager.bukkit.text.parseComponent
import dev.tarkan.titlemanager.engine.playback.Content
import dev.tarkan.titlemanager.minecraft.authoring.DesignValidator
import dev.tarkan.titlemanager.minecraft.authoring.ResolvedSidebar
import dev.tarkan.titlemanager.minecraft.authoring.ResolvedSidebars
import dev.tarkan.titlemanager.minecraft.authoring.ScoreStyleParser
import dev.tarkan.titlemanager.minecraft.authoring.Severity
import dev.tarkan.titlemanager.minecraft.authoring.SidebarSource
import dev.tarkan.titlemanager.minecraft.authoring.SourceLocation
import dev.tarkan.titlemanager.minecraft.authoring.SourceValue
import dev.tarkan.titlemanager.minecraft.authoring.scoreStyle
import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarDefinition
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarLine
import dev.tarkan.titlemanager.minecraft.hud.sidebar.literal
import dev.tarkan.titlemanager.text.RichText
import dev.tarkan.titlemanager.text.toPortable
import kotlinx.serialization.Serializable
import net.kyori.adventure.text.Component

private fun NamedStyles.scoreStyles() = ScoreStyleParser { sample, mode ->
    TextFormat.valueOf(mode.name).parseComponent(sample, this).compact().toRichText().toPortable()
}

// The portable layout selects templates. Only the installed host binds them to Bukkit's clock and providers.
internal class SidebarField(val input: Sidebar.Content, val location: SourceLocation? = null) : Content by when (input) {
    is Sidebar.Formatted -> literal(input.source)
    is Sidebar.Literal -> literal(input.text.toPortable())
}

internal val Content.sidebarField get() = this as SidebarField

internal class SidebarTemplate(
    val definition: SidebarDefinition,
    val textFormat: TextFormat,
    val literals: Map<Sidebar.Literal, Component> = emptyMap(),
)

internal fun DesignValidator.checkSidebarField(path: String, source: String) {
    if ("\${" !in source && "%{" !in source) return
    val at = SourceLocation("Sidebar", path, null, null)
    val error = expressions(listOf(SourceValue.Scalar(at, source))).firstOrNull { it.severity == Severity.ERROR }
    require(error == null) { "$at: ${error?.message}" }
}

/** Validate even inactive fallbacks before replacing a live session. */
internal fun Sidebar.prepare(config: ScoreboardConfiguration, references: DesignValidator, literal: (RichText) -> Component, warn: (String) -> Unit): SidebarTemplate {
    val textFormat = config.textFormat
    val literals = mutableMapOf<Sidebar.Literal, Component>()
    fun prepareField(field: String, input: Sidebar.Content): SidebarField {
        when (input) {
            is Sidebar.Literal -> try {
                literals[input] = literal(input.text).compact()
            } catch (error: IllegalArgumentException) {
                throw IllegalArgumentException("Sidebar $field: ${error.message}", error)
            }

            is Sidebar.Formatted -> {
                references.checkSidebarField(field, input.source)
                if (textFormat == TextFormat.LEGACY) return SidebarField(input)
                try {
                    checkSpans(input.source, "Sidebar $field", warn, config.namedStyles.validation)
                } catch (error: ConfigurationException) {
                    throw IllegalArgumentException(error.message, error)
                }
            }
        }
        return SidebarField(input)
    }

    val parser = config.namedStyles.scoreStyles()
    fun style(path: String, value: String) = SourceValue.Scalar(SourceLocation("Sidebar", path, null, null), value)
        .scoreStyle(TextMode.valueOf(textFormat.name), parser)
    val builder = SidebarDefinition.builder().heading(prepareField("title", title)).showScores(showScores)
    scoreStyle?.let { builder.scoreStyle(style("scoreStyle", it)) }
    rows.forEachIndexed { index, row ->
        val path = "rows[$index]"
        builder.row(
            SidebarLine(
                prepareField("$path.text", row.text),
                row.value?.let { prepareField("$path.value", it) },
                row.showScore,
                row.scoreStyle?.let { style("$path.scoreStyle", it) },
                row.fallback?.let { prepareField("$path.fallback", it) },
            ),
        )
    }
    return SidebarTemplate(builder.build(), textFormat, literals)
}

@Serializable
data class SidebarRow(
    val text: String? = null,
    val value: String? = null,
    val showScore: Boolean? = null,
    val scoreStyle: String? = null,
    val fallback: String? = null,
)

open class ScoreboardConfigurationPart internal constructor(resolved: ResolvedSidebar) {
    val textFormat = TextFormat.valueOf(resolved.mode.name)
    val enabled = resolved.enabled
    val updateIntervalMilliseconds = resolved.updateIntervalMilliseconds
    val title = resolved.title
    val rows = resolved.rows?.map { SidebarRow(it.text, it.value, it.showScore, it.scoreStyle, it.fallback) }
    val showScores = resolved.showScores
    val scoreStyle = resolved.scoreStyleSource
    val content = resolved.content
    internal val layout = SidebarTemplate(resolved.definition, textFormat)

    // Visit both routes once for lint and cache eligibility. Inherited fields keep their author's location.
    internal val fields = buildList {
        val full = resolved.definition.layout(true)
        val limited = resolved.definition.layout(false)
        fun addField(field: Content, label: String) {
            val template = field.sidebarField
            val source = (template.input as Sidebar.Formatted).source
            val at = template.location ?: return
            add(ConfiguredText(at.name, "scoreboard $label (${at.path})", source, location = at))
        }
        addField(full.heading, "title")
        for (index in 0 until full.rowCount) {
            val row = full.row(index)
            val label = if (rows == null) "content row ${row.score + 1}" else "row ${index + 1}"
            addField(row.text, "$label text")
            row.value?.let { addField(it, "$label value") }
            val fallback = limited.row(index).text
            if (fallback !== row.text) addField(fallback, "$label fallback")
        }
    }
}

class ScoreboardConfiguration private constructor(resolved: ResolvedSidebars, internal val namedStyles: NamedStyles) : ScoreboardConfigurationPart(resolved.main) {
    val worlds = resolved.worlds.mapValues { ScoreboardConfigurationPart(it.value) }

    internal constructor(source: SidebarSource, global: TextFormat, styles: NamedStyles) : this(
        source.resolve(
            TextMode.valueOf(global.name),
            { text, _, at -> SidebarField(Sidebar.Formatted(text), at) },
            styles.scoreStyles(),
        ),
        styles,
    )

    internal val text = (worlds.values + this).filter { it.enabled }.flatMap { it.fields }.distinctBy { it.location to it.value }
}
