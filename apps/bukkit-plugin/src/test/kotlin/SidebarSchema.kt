package dev.tarkan.titlemanager.bukkit.configuration

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

// Metadata for the editor and generated guide only. Runtime decoding belongs to SidebarSource.
@Serializable
internal abstract class SidebarSettings(
    val enabled: Boolean? = null,
    @TimeUnit("ticks or elapsed") val updateInterval: String? = null,
    @TimeUnit("milliseconds") val updateIntervalMilliseconds: Long? = null,
    val title: String? = null,
    val content: String? = null,
    val rows: List<JsonElement>? = null,
    val showScores: Boolean? = null,
    val scoreStyle: String? = null,
)

@Serializable
internal class ScoreboardFile(
    val schemaVersion: Int = 1,
    val configVersion: Int = 0,
    val textFormat: TextFormat? = null,
    val worlds: Map<String, WorldSidebarSettings>? = null,
) : SidebarSettings()

@Serializable
internal class WorldSidebarSettings(val inheritScoreStyle: Boolean = true) : SidebarSettings()
