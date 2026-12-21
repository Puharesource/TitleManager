package dev.tarkan.titlemanager.bukkit.configuration

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlNode
import com.charleskorn.kaml.YamlScalar
import dev.tarkan.titlemanager.api.TitleManagerCoreApi
import dev.tarkan.titlemanager.bukkit.api.Sidebar
import dev.tarkan.titlemanager.bukkit.text.checkSpans
import dev.tarkan.titlemanager.bukkit.text.parseComponent
import dev.tarkan.titlemanager.text.RichText
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.format.Style

private val rgb = Regex("""%\{(?:color|colour|c):(#[0-9a-fA-F]{6})}""")

private fun TextFormat.parseScoreStyle(style: String, path: String, namedStyles: NamedStyles): Style {
    val codes = rgb.replace(style) { TitleManagerCoreApi.legacyColorCode(it.groupValues[1]) }
    // Legacy serializers attach formatting to the next visible character.
    val sample = parseComponent(codes + "0", namedStyles).compact()
    require(sample is TextComponent && sample.content() == "0" && sample.children().isEmpty()) {
        "Sidebar ${path}scoreStyle '$style' must contain only formatting. Use value for visible text."
    }
    return sample.style()
}

/** All delivery paths use score order (bottom first) and validate styles before activation. */
internal class SidebarLayout(
    val title: Sidebar.Content,
    val lines: List<Sidebar.Row>,
    val textFormat: TextFormat,
    val showScores: Boolean,
    namedStyles: NamedStyles,
    scoreStyle: String? = null,
    val literals: Map<Sidebar.Literal, Component> = emptyMap(),
    path: String = "",
) {
    private val defaultStyle = scoreStyle?.let { textFormat.parseScoreStyle(it, path, namedStyles) }
    private val styles = buildMap<String, Style> {
        lines.asReversed().forEachIndexed { index, row ->
            val style = row.scoreStyle ?: return@forEachIndexed
            if (style !in this) this[style] = textFormat.parseScoreStyle(style, "${path}rows[$index].", namedStyles)
        }
    }

    fun style(row: Sidebar.Row) = styles[row.scoreStyle] ?: defaultStyle
}

/** Validate even inactive fallbacks before replacing a live session. */
internal fun Sidebar.prepare(config: ScoreboardConfiguration, literal: (RichText) -> Component, warn: (String) -> Unit): SidebarLayout {
    val textFormat = config.textFormat
    val literals = mutableMapOf<Sidebar.Literal, Component>()
    fun prepareField(field: String, input: Sidebar.Content) {
        when (input) {
            is Sidebar.Literal -> try {
                literals[input] = literal(input.text).compact()
            } catch (error: IllegalArgumentException) {
                throw IllegalArgumentException("Sidebar $field: ${error.message}", error)
            }

            is Sidebar.Formatted -> if (textFormat != TextFormat.LEGACY) {
                try {
                    checkSpans(input.source, "Sidebar $field", warn, config.namedStyles.validation)
                } catch (error: ConfigurationException) {
                    throw IllegalArgumentException(error.message, error)
                }
            }
        }
    }

    prepareField("title", title)
    rows.forEachIndexed { index, row ->
        prepareField("rows[$index].text", row.text)
        row.value?.let { prepareField("rows[$index].value", it) }
        row.fallback?.let { prepareField("rows[$index].fallback", it) }
    }
    return SidebarLayout(title, rows.asReversed(), textFormat, showScores, config.namedStyles, scoreStyle, literals)
}

@Serializable
data class SidebarRow(
    val text: String? = null,
    val value: String? = null,
    val showScore: Boolean? = null,
    val scoreStyle: String? = null,
    val fallback: String? = null,
)

// Resolve defaults only after decoding the whole layout. An omitted setting
// can inherit from a structured main layout or use its legacy default.
@Serializable
internal abstract class SidebarSettings(
    val enabled: Boolean? = null,
    @TimeUnit("milliseconds") val updateIntervalMilliseconds: Long? = null,
    val title: String? = null,
    val content: String? = null,
    val rows: List<YamlNode>? = null,
    val showScores: Boolean? = null,
    val scoreStyle: String? = null,
) {
    init {
        require(content == null || rows == null) { "Choose either content or rows in each Sidebar layout" }
        require(rows == null || rows.size <= MAX_SCOREBOARD_LINES) {
            "Configured Sidebar has ${rows?.size} rows, but supports at most $MAX_SCOREBOARD_LINES rows."
        }
        require(updateIntervalMilliseconds == null || updateIntervalMilliseconds > 0) {
            "Scoreboard update interval must be greater than zero milliseconds"
        }
    }

    @Transient
    val parsedRows = rows?.map {
        if (it is YamlScalar) SidebarRow(it.content) else Yaml.default.decodeFromYamlNode<SidebarRow>(it)
    }
}

@Serializable
internal class ScoreboardFile(
    val schemaVersion: Int = 1,
    val configVersion: Int = 0,
    val textFormat: TextFormat? = null,
    val worlds: Map<String, WorldSidebarSettings>? = null,
) : SidebarSettings() {
    init {
        require(schemaVersion == 1) { "Unsupported Sidebar schemaVersion $schemaVersion. Expected 1." }
    }
}

@Serializable
internal class WorldSidebarSettings(val inheritScoreStyle: Boolean = true) : SidebarSettings()

open class ScoreboardConfigurationPart internal constructor(
    settings: SidebarSettings,
    val textFormat: TextFormat,
    internal val namedStyles: NamedStyles,
    parent: ScoreboardConfigurationPart? = null,
    path: String = "",
) {
    val enabled: Boolean = settings.enabled ?: parent?.enabled ?: true
    val updateIntervalMilliseconds: Long = settings.updateIntervalMilliseconds ?: parent?.updateIntervalMilliseconds ?: 50L
    val title: String = settings.title ?: parent?.title ?: "\${shine:[0;2;0][0;25;0][0;25;0][&3;&b]My Server}"
    val rows: List<SidebarRow>? = settings.parsedRows ?: parent?.rows?.takeIf { settings.content == null }
    val showScores: Boolean = settings.showScores ?: parent?.showScores ?: (rows == null)

    val scoreStyle: String? = settings.scoreStyle ?: parent?.scoreStyle?.takeUnless {
        settings is WorldSidebarSettings && !settings.inheritScoreStyle
    }

    val content = settings.content ?: """
        &b&m----------------------------------
        &b> &3&lPlayer Name:
        &b%{name}
        &r
        &b> &3&lOnline:
        &b%{online} players
        &r&r
        &b> &3&lServer Time:
        &b%{server-time}
        &b&m----------------------------------&r
    """.trimIndent()

    internal val layout = SidebarLayout(
        Sidebar.Formatted(title),
        rows?.asReversed()?.map {
            Sidebar.Row(
                Sidebar.Formatted(it.text.orEmpty()),
                it.value?.let(Sidebar::Formatted),
                it.showScore,
                it.scoreStyle,
                it.fallback?.let(Sidebar::Formatted),
            )
        } ?: content.lines().map { Sidebar.Row(Sidebar.Formatted(it)) },
        textFormat,
        showScores,
        namedStyles,
        scoreStyle,
        path = path,
    )
}

class ScoreboardConfiguration internal constructor(file: ScoreboardFile, global: TextFormat, styles: NamedStyles) : ScoreboardConfigurationPart(file, file.textFormat ?: global, styles) {
    private val inherited = if (rows != null) this else null
    val worlds = file.worlds?.mapValues { (world, settings) ->
        ScoreboardConfigurationPart(settings, textFormat, styles, inherited, "worlds.$world.")
    }
        ?: if (rows != null) emptyMap() else mapOf("world_nether" to ScoreboardConfigurationPart(WorldSidebarSettings(), textFormat, styles))
}
