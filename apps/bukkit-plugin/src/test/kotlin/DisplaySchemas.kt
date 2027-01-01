package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.context.ActionbarAnimationMode
import dev.tarkan.titlemanager.bukkit.context.ActionbarLifetime
import dev.tarkan.titlemanager.minecraft.authoring.PlayerListSource
import dev.tarkan.titlemanager.minecraft.authoring.SourceLocation
import dev.tarkan.titlemanager.minecraft.authoring.SourceValue
import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import kotlinx.serialization.Serializable

// Serialization descriptors for the editor and generated reference only.
private val listDefaults = PlayerListSource(SourceValue.Mapping(SourceLocation("", "", null, null), emptyMap())).resolve(TextMode.MINIMESSAGE, inheritWorlds = true).main

@Serializable
internal class PlayerListFile(
    val enabled: Boolean = listDefaults.enabled,
    @TimeUnit("ticks or elapsed") val updateInterval: String? = null,
    @TimeUnit("milliseconds") val updateIntervalMilliseconds: Long = listDefaults.updateIntervalMilliseconds,
    val header: String = listDefaults.header.value,
    val footer: String = listDefaults.footer.value,
    val textFormat: TextFormat? = null,
    val worlds: Map<String, WorldPlayerListFile> = emptyMap(),
)

@Serializable
internal class WorldPlayerListFile(
    val enabled: Boolean? = null,
    @TimeUnit("ticks or elapsed") val updateInterval: String? = null,
    @TimeUnit("milliseconds") val updateIntervalMilliseconds: Long? = null,
    val header: String? = null,
    val footer: String? = null,
)

@Serializable
internal class ActionbarFile(
    val textFormat: TextFormat? = null,
    val enabled: Boolean = false,
    @TimeUnit("ticks or elapsed") val updateInterval: String? = null,
    @TimeUnit("milliseconds") val updateIntervalMilliseconds: Long = 50,
    val text: String = "%{name} | %{ping}ms",
    val worlds: Map<String, WorldActionbarConfiguration> = emptyMap(),
    val animationMode: ActionbarAnimationMode = ActionbarAnimationMode.LOOP,
    val messages: Map<String, ActionbarMessageConfiguration> = emptyMap(),
)

@Serializable
internal class WorldActionbarConfiguration(
    val enabled: Boolean? = null,
    @TimeUnit("ticks or elapsed") val updateInterval: String? = null,
    @TimeUnit("milliseconds") val updateIntervalMilliseconds: Long? = null,
    val text: String? = null,
    val animationMode: ActionbarAnimationMode? = null,
)
