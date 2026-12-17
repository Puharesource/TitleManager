package dev.tarkan.titlemanager.bukkit.configuration

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlNode
import com.charleskorn.kaml.YamlScalar
import dev.tarkan.titlemanager.api.TitleManagerCoreApi
import dev.tarkan.titlemanager.bukkit.text.parseComponent
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.format.Style

private val rgb = Regex("""%\{(?:color|colour|c):(#[0-9a-fA-F]{6})}""")

private fun TextFormat.parseScoreStyle(style: String): Style {
    val codes = rgb.replace(style) { TitleManagerCoreApi.legacyColorCode(it.groupValues[1]) }
    // Legacy serializers attach formatting to the next visible character.
    val sample = parseComponent(codes + "0").compact()
    require(sample is TextComponent && sample.content() == "0" && sample.children().isEmpty()) {
        "Sidebar scoreStyle '$style' must contain only formatting. Use value for visible text."
    }
    return sample.style()
}

@Serializable
data class SidebarRow(
    val text: String? = null,
    val value: String? = null,
    val showScore: Boolean? = null,
    val scoreStyle: String? = null,
    val fallback: String? = null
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
    val scoreStyle: String? = null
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
    val textFormat: TextFormat? = null,
    val worlds: Map<String, WorldSidebarSettings>? = null
) : SidebarSettings()

@Serializable
internal class WorldSidebarSettings(val inheritScoreStyle: Boolean = true) : SidebarSettings()

open class ScoreboardConfigurationPart internal constructor(settings: SidebarSettings, val textFormat: TextFormat, parent: ScoreboardConfigurationPart? = null) {
    val enabled: Boolean = settings.enabled ?: parent?.enabled ?: true
    val updateIntervalMilliseconds: Long = settings.updateIntervalMilliseconds ?: parent?.updateIntervalMilliseconds ?: 50L
    val title: String = settings.title ?: parent?.title ?: "\${shine:[0;2;0][0;25;0][0;25;0][&3;&b]My Server}"
    val rows: List<SidebarRow>? = settings.parsedRows ?: parent?.rows?.takeIf { settings.content == null }
    val showScores: Boolean = settings.showScores ?: parent?.showScores ?: (rows == null)

    val scoreStyle: String? = settings.scoreStyle ?: parent?.scoreStyle?.takeUnless {
        settings is WorldSidebarSettings && !settings.inheritScoreStyle
    }
    internal val parsedScoreStyle = scoreStyle?.let(textFormat::parseScoreStyle)
    internal val rowStyles = rows.orEmpty().mapNotNull { it.scoreStyle }.distinct()
        .associateWith(textFormat::parseScoreStyle)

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
}

class ScoreboardConfiguration internal constructor(file: ScoreboardFile, global: TextFormat) :
    ScoreboardConfigurationPart(file, file.textFormat ?: global) {
    private val inherited = if (rows != null) this else null
    val worlds = file.worlds?.mapValues { (_, settings) -> ScoreboardConfigurationPart(settings, textFormat, inherited) }
        ?: if (rows != null) emptyMap() else mapOf("world_nether" to ScoreboardConfigurationPart(WorldSidebarSettings(), textFormat))
}
