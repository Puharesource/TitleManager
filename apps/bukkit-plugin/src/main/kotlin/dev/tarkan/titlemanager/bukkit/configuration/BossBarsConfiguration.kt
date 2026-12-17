package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.api.BossBarColor
import dev.tarkan.titlemanager.bukkit.api.BossBarDisplay
import dev.tarkan.titlemanager.bukkit.api.BossBarStyle
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
class BossBarsConfiguration(
    val textFormat: TextFormat? = null,
    val enabled: Boolean = false,
    val bars: Map<String, BossBarDefinition> = emptyMap()
) {
    @Transient
    internal val displays = bars.mapValues { (id, bar) ->
        val path = "bars.$id"
        require(id.isNotBlank() && id.none(Char::isWhitespace)) { "$path needs a name without spaces" }
        bar.display(path)
    }

    @Transient
    internal val persistent = displays.filterKeys { id ->
        val bar = bars.getValue(id)
        enabled && bar.enabled && bar.type == BossBarType.PERSISTENT
    }
}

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
    val progress: String = "100",
    val effects: BossBarEffects = BossBarEffects()
) {
    internal fun display(path: String): BossBarDisplay {
        val bar = this
        require(bar.text.isNotBlank()) { "$path.text must not be blank" }
        require((bar.type == BossBarType.TIMED) == (bar.duration != null)) {
            "$path.duration is required for timed bars and must be omitted for other types"
        }
        val progress = when (bar.progress) {
            "remaining" -> {
                require(bar.type == BossBarType.TIMED) { "$path.progress requires a timed bar for remaining" }
                100.0
            }
            else -> requireNotNull(bar.progress.toDoubleOrNull()?.takeIf { it in 0.0..100.0 }) {
                "$path.progress must be between 0 and 100"
            }
        }
        val color = requireNotNull(BossBarColor.entries.find { it.name.equals(bar.color, ignoreCase = true) }) {
            "$path.color must be one of ${BossBarColor.entries.joinToString { it.name.lowercase() }}"
        }
        val style = requireNotNull(BossBarStyle.entries.find { it.name.equals(bar.style.replace('-', '_'), ignoreCase = true) }) {
            "$path.style must be one of ${BossBarStyle.entries.joinToString { it.name.lowercase().replace('_', '-') }}"
        }
        return BossBarDisplay(bar.text, progress, color, style, bar.effects.darkenSky, bar.effects.playMusic, bar.effects.fog)
    }
}

@Serializable
class BossBarEffects(
    val darkenSky: Boolean = false,
    val playMusic: Boolean = false,
    val fog: Boolean = false
)
