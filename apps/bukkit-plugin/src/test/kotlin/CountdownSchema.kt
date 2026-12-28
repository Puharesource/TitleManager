package dev.tarkan.titlemanager.bukkit.configuration

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
class CountdownFile(
    private val countdowns: Map<String, CountdownSettings> = emptyMap(),
    @TimeUnit("ticks or elapsed") val adHocRetention: String = "5m",
    val textFormat: TextFormat? = null,
)

@Serializable
class CountdownSettings(
    @TimeUnit("ticks or elapsed") val duration: String? = null,
    val deadline: String? = null,
    val startsAt: String? = null,
    val timezone: String? = null,
    val start: String? = null,
    val scope: String = "global",
    val onDisconnect: String? = null,
    val persistent: Boolean = false,
    val format: String = "mm:ss",
    val inactiveText: String = "",
    val completedText: String? = null,
    val milestones: Map<String, JsonElement> = emptyMap(),
    val onComplete: JsonElement? = null,
    val onCancel: JsonElement? = null,
)
