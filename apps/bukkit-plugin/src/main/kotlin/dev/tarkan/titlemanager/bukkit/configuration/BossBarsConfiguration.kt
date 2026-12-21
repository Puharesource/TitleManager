package dev.tarkan.titlemanager.bukkit.configuration

import com.charleskorn.kaml.YamlNode
import com.charleskorn.kaml.YamlScalar
import dev.tarkan.titlemanager.bukkit.api.BossBarColor
import dev.tarkan.titlemanager.bukkit.api.BossBarStyle
import dev.tarkan.titlemanager.parser.IntermediaryAnimationPlaceholderNode
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.IntermediaryVariablePlaceholderNode
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.nio.file.Path
import kotlin.io.path.name
import kotlin.io.path.readText

@Serializable
class BossBarsConfiguration(
    val textFormat: TextFormat? = null,
    val enabled: Boolean = false,
    @TimeUnit("milliseconds") val updateIntervalMilliseconds: Long = 50,
    val maxVisibleBars: Int? = null,
    val bars: Map<String, BossBarDefinition> = emptyMap(),
) {
    init {
        require(updateIntervalMilliseconds > 0) { "updateIntervalMilliseconds must be positive" }
        require(maxVisibleBars == null || maxVisibleBars >= 0) { "maxVisibleBars must be non-negative" }
    }

    @Transient internal val positions = bars.keys.withIndex().associate { it.value to it.index }

    @Transient
    internal val displays = bars.mapValues { (id, bar) ->
        val path = "bars.$id"
        require(id.isNotBlank() && id.none(Char::isWhitespace)) { "$path needs a name without spaces" }
        BossBarDisplays(bar, path)
    }

    internal val allDisplays get() = displays.values.flatMap { it.all }
}

internal class BossBarDisplays(bar: BossBarDefinition, path: String) {
    val base = bar.display(path)
    val followedCountdown = base.followedCountdown
    private val worlds = bar.worlds.mapValues { (world, settings) ->
        val display = settings.resolve(bar).display("$path.worlds.$world")
        require(display.followedCountdown == followedCountdown) {
            "${display.path}.progress.follow must preserve the bar's Countdown lifetime"
        }
        display
    }
    val all get() = worlds.values + base
    operator fun get(world: String) = worlds[world] ?: base
}

@Serializable
class WorldBossBarConfiguration(
    val enabled: Boolean? = null,
    val order: Int? = null,
    val mandatory: Boolean? = null,
    val text: String? = null,
    val color: String? = null,
    val style: String? = null,
    val progress: YamlNode? = null,
    val effects: WorldBossBarEffects? = null,
) {
    internal fun resolve(base: BossBarDefinition) = base.copy(
        enabled = enabled ?: base.enabled,
        order = order ?: base.order,
        mandatory = mandatory ?: base.mandatory,
        text = text ?: base.text,
        color = color ?: base.color,
        style = style ?: base.style,
        progress = progress ?: base.progress,
        effects = BossBarEffects(
            effects?.darkenSky ?: base.effects.darkenSky,
            effects?.playMusic ?: base.effects.playMusic,
            effects?.fog ?: base.effects.fog,
        ),
    )
}

@Serializable
class WorldBossBarEffects(
    val darkenSky: Boolean? = null,
    val playMusic: Boolean? = null,
    val fog: Boolean? = null,
)

internal fun BossBarDefinition.display(path: String): BossBarPresentation {
    require(text.isNotBlank()) { "$path.text must not be blank" }
    require((type == BossBarType.TIMED) == (duration != null)) {
        "$path.duration is required for timed bars and must be omitted for other types"
    }
    val fill = when (val input = progress) {
        null -> BossBarProgress(value = "100")
        is YamlScalar -> BossBarProgress(value = input.content)
        else -> input.decodeAt<BossBarProgress>("$path.progress")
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
    val file = when {
        path.startsWith("bars.") -> ConfigurationFiles.BOSS_BARS_CONFIGURATION_FILE_NAME
        path.startsWith("welcome.") -> ConfigurationFiles.WELCOME_CONFIGURATION_FILE_NAME
        path.startsWith("countdowns.") -> ConfigurationFiles.COUNTDOWNS_CONFIGURATION_FILE_NAME
        else -> ConfigurationFiles.ANNOUNCER_CONFIGURATION_FILE_NAME
    }
    val followedCountdown = progress.countdown.takeIf { progress.follow }
    val sources = buildMap {
        put("text", bar.text)
        put("color", bar.color)
        put("style", bar.style)
        progress.value?.let { put("progress", it) }
        progress.current?.let { put("progress.current", it) }
        progress.max?.let { put("progress.max", it) }
    }

    // Aliases, animation files and player values can depend on the viewer.
    val sharedProgress = progress.countdown == null && listOfNotNull(progress.value, progress.current, progress.max).all { input ->
        if (!input.dynamic()) {
            true
        } else {
            val node = IntermediaryParser().parseLine(input).parse().singleOrNull() as? IntermediaryVariablePlaceholderNode
            node?.id?.substringBefore('|')?.lowercase() in setOf("online", "online-players", "max", "max-players")
        }
    }
    val dynamicProgress = progress.countdown != null || progress.value == "remaining" || progress.value == "elapsed" ||
        listOfNotNull(progress.value, progress.current, progress.max).any { it.dynamic() }

    // Only a whole-property reference has a known frame type. A fragment such
    // as the number in segmented-${count} is checked after composition.
    fun validateFrames(files: Map<String, Path>, parser: IntermediaryParser, sourceFile: String) {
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
                    if (!valid) throw ConfigurationException("$sourceFile: $path.$field: $location: invalid value '$input'")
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
    val countdown: String? = null,
    val follow: Boolean = false,
    val inverted: Boolean = false,
    @TimeUnit("ticks or elapsed")
    @Serializable(with = ActionbarDurationSerializer::class)
    val transition: TitleManagerDuration? = null,
) {
    fun validate(path: String, type: BossBarType) {
        require(!follow || (countdown != null && type == BossBarType.CONTROLLED)) {
            "$path.follow requires a Countdown and a controlled bar without a duration"
        }
        if (countdown != null) {
            require(validCountdownId(countdown)) { "$path.countdown requires a Countdown identifier" }
            require(value == null && current == null && max == null) { "$path.countdown cannot be combined with value, current or max" }
        } else if (value != null) {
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
    @SerialName("persistent")
    PERSISTENT,

    @SerialName("timed")
    TIMED,

    @SerialName("controlled")
    CONTROLLED,
}

@Serializable
data class BossBarDefinition(
    val enabled: Boolean = true,
    val type: BossBarType = BossBarType.PERSISTENT,
    @TimeUnit("ticks or elapsed")
    @Serializable(with = ActionbarDurationSerializer::class)
    val duration: TitleManagerDuration? = null,
    val order: Int = 0,
    val mandatory: Boolean = false,
    val text: String,
    val color: String = "white",
    val style: String = "solid",
    val progress: YamlNode? = null,
    val effects: BossBarEffects = BossBarEffects(),
    val worlds: Map<String, WorldBossBarConfiguration> = emptyMap(),
) {
    internal val enabledAnywhere get() = enabled || worlds.values.any { it.enabled == true }
}

@Serializable
class BossBarEffects(
    val darkenSky: Boolean = false,
    val playMusic: Boolean = false,
    val fog: Boolean = false,
)
