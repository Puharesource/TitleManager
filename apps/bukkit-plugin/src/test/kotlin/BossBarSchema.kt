package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
class BossBarsConfigurationFile(
    val textFormat: TextFormat? = null,
    val enabled: Boolean = false,
    @TimeUnit("ticks or elapsed") val updateInterval: String? = null,
    @TimeUnit("milliseconds") val updateIntervalMilliseconds: Long = 50,
    val maxVisibleBars: Int? = null,
    val bars: Map<String, BossBarDefinitionFile> = emptyMap(),
)

@Serializable
class WorldBossBarConfigurationFile(
    val enabled: Boolean? = null,
    val order: Int? = null,
    val mandatory: Boolean? = null,
    val text: String? = null,
    val color: String? = null,
    val style: String? = null,
    val progress: JsonElement? = null,
    val effects: WorldBossBarEffectsFile? = null,
)

@Serializable
class WorldBossBarEffectsFile(
    val darkenSky: Boolean? = null,
    val playMusic: Boolean? = null,
    val fog: Boolean? = null,
)

@Serializable
@SerialName("BossBarType")
enum class BossBarTypeFile {
    @SerialName("persistent")
    PERSISTENT,

    @SerialName("timed")
    TIMED,

    @SerialName("controlled")
    CONTROLLED,
}

@Serializable
data class BossBarDefinitionFile(
    val enabled: Boolean = true,
    val type: BossBarTypeFile = BossBarTypeFile.PERSISTENT,
    @TimeUnit("ticks or elapsed")
    @Serializable(with = ActionbarDurationSerializer::class)
    val duration: TitleManagerDuration? = null,
    val order: Int = 0,
    val mandatory: Boolean = false,
    val text: String,
    val color: String = "white",
    val style: String = "solid",
    val progress: JsonElement? = null,
    val effects: BossBarEffects = BossBarEffects(),
    val worlds: Map<String, WorldBossBarConfigurationFile> = emptyMap(),
)
