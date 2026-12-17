package dev.tarkan.titlemanager.bukkit.configuration

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlNode
import com.charleskorn.kaml.YamlScalar
import dev.tarkan.titlemanager.bukkit.api.BossBarColor
import dev.tarkan.titlemanager.bukkit.api.BossBarStyle
import dev.tarkan.titlemanager.parser.IntermediaryAnimationPlaceholderNode
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.IntermediaryVariablePlaceholderNode
import dev.tarkan.titlemanager.time.TitleManagerDuration
import java.nio.file.Path
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
class BossBarsConfiguration(
    val textFormat: TextFormat? = null,
    val enabled: Boolean = false,
    @TimeUnit("milliseconds") val updateIntervalMilliseconds: Long = 50,
    val bars: Map<String, BossBarDefinition> = emptyMap()
) {
    init {
        require(updateIntervalMilliseconds > 0) { "updateIntervalMilliseconds must be positive" }
    }

    @Transient
    internal val displays = bars.mapValues { (id, bar) ->
        val path = "bars.$id"
        require(id.isNotBlank() && id.none(Char::isWhitespace)) { "$path needs a name without spaces" }
        bar.display(path)
    }
}

internal fun BossBarDefinition.display(path: String): BossBarPresentation {
    require(text.isNotBlank()) { "$path.text must not be blank" }
    require((type == BossBarType.TIMED) == (duration != null)) {
        "$path.duration is required for timed bars and must be omitted for other types"
    }
    val fill = try {
        when (val input = progress) {
            null -> BossBarProgress(value = "100")
            is YamlScalar -> BossBarProgress(value = input.content)
            else -> Yaml.default.decodeFromYamlNode<BossBarProgress>(input)
        }
    } catch (failure: IllegalArgumentException) {
        throw IllegalArgumentException("$path.progress: ${failure.message}", failure)
    }
    fill.validate("$path.progress", type)
    require(color.dynamic() || bossBarColor(color) != null) {
        "$path.color must be one of ${BossBarColor.entries.joinToString { it.name.lowercase() }}"
    }
    require(style.dynamic() || bossBarStyle(style) != null) {
        "$path.style must be one of ${BossBarStyle.entries.joinToString { it.name.lowercase().replace('_', '-') }}"
    }
    return BossBarPresentation(path, this, fill)
}

internal fun bossBarColor(input: String) = BossBarColor.entries.find { it.name.equals(input, ignoreCase = true) }
internal fun bossBarStyle(input: String) = BossBarStyle.entries.find { it.name.equals(input.replace('-', '_'), ignoreCase = true) }

internal class BossBarPresentation(val path: String, val bar: BossBarDefinition, val progress: BossBarProgress) {
    val sources = buildMap {
        put("text", bar.text)
        put("color", bar.color)
        put("style", bar.style)
        progress.value?.let { put("progress", it) }
        progress.current?.let { put("progress.current", it) }
        progress.max?.let { put("progress.max", it) }
    }
    // Aliases, animation files and player values can depend on the viewer.
    val sharedProgress = listOfNotNull(progress.value, progress.current, progress.max).all { input ->
        if (!input.dynamic()) true else {
            val node = IntermediaryParser().parseLine(input).parse().singleOrNull() as? IntermediaryVariablePlaceholderNode
            node?.id?.substringBefore('|')?.lowercase() in setOf("online", "online-players", "max", "max-players")
        }
    }
    val dynamic = progress.value == "remaining" || progress.value == "elapsed" || sources.values.any { it.dynamic() }

    // Only a whole-property reference has a known frame type. A fragment such
    // as the number in segmented-${count} is checked after composition.
    fun validateFrames(files: Map<String, Path>, parser: IntermediaryParser) {
        for ((field, source) in sources) {
            val visited = mutableSetOf<Path>()
            fun check(input: String, location: String) {
                val reference = parser.parseLine(input).parse().singleOrNull() as? IntermediaryAnimationPlaceholderNode
                val file = reference?.let { files[it.id.lowercase()] }
                if (file != null && visited.add(file)) {
                    parser.parseText(file.readText()).forEachIndexed { index, frame ->
                        check(frame.text, "animations/${file.name}: frame ${index + 1}")
                    }
                } else if (!input.dynamic()) {
                    val number = input.toDoubleOrNull()?.takeIf(Double::isFinite)
                    val valid = when (field) {
                        "color" -> bossBarColor(input) != null
                        "style" -> bossBarStyle(input) != null
                        "progress" -> number != null && number in 0.0..100.0
                        "progress.current" -> number != null
                        "progress.max" -> number != null && number > 0
                        else -> true
                    }
                    if (!valid) throw ConfigurationException("boss-bars.yml: $path.$field: $location: invalid value '$input'")
                }
            }
            if (source.dynamic()) check(source, path)
        }
    }
}

@Serializable
internal class BossBarProgress(
    val value: String? = null,
    val current: String? = null,
    val max: String? = null,
    val inverted: Boolean = false,
    @TimeUnit("ticks or elapsed")
    @Serializable(with = ActionbarDurationSerializer::class)
    val transition: TitleManagerDuration? = null
) {
    fun validate(path: String, type: BossBarType) {
        if (value != null) {
            require(current == null && max == null) { "$path uses either value or current and max" }
            when (value) {
                "remaining", "elapsed" -> require(type == BossBarType.TIMED) { "$path requires a timed bar for $value" }
                else -> require(value.dynamic() || value.toDoubleOrNull()?.let { it in 0.0..100.0 } == true) {
                    "$path must be between 0 and 100"
                }
            }
        } else {
            require(current != null && max != null) { "$path requires current and max" }
            require(current.dynamic() || current.toDoubleOrNull()?.isFinite() == true) { "$path.current must be a number" }
            require(max.dynamic() || max.toDoubleOrNull()?.let { it.isFinite() && it > 0 } == true) {
                "$path.max must be a positive number"
            }
        }
    }
}

internal fun String.dynamic() = "%{" in this || "${'$'}{" in this

@Serializable
enum class BossBarType {
    @SerialName("persistent") PERSISTENT,
    @SerialName("timed") TIMED,
    @SerialName("controlled") CONTROLLED
}

@Serializable
class BossBarDefinition(
    val enabled: Boolean = true,
    val type: BossBarType = BossBarType.PERSISTENT,
    @TimeUnit("ticks or elapsed")
    @Serializable(with = ActionbarDurationSerializer::class)
    val duration: TitleManagerDuration? = null,
    val text: String,
    val color: String = "white",
    val style: String = "solid",
    val progress: YamlNode? = null,
    val effects: BossBarEffects = BossBarEffects()
)

@Serializable
class BossBarEffects(
    val darkenSky: Boolean = false,
    val playMusic: Boolean = false,
    val fog: Boolean = false
)
