package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.context.ActionbarAnimationMode
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
class ActionbarConfiguration(
    val textFormat: TextFormat? = null,
    val enabled: Boolean = false,
    @TimeUnit("milliseconds") val updateIntervalMilliseconds: Long = 50,
    val text: String = "%{name} | %{ping}ms",
    val worlds: Map<String, WorldActionbarConfiguration> = emptyMap(),
    val animationMode: ActionbarAnimationMode = ActionbarAnimationMode.LOOP
) {
    @Transient internal val background = resolve(null)
    @Transient internal val worldBackgrounds = worlds.mapValues { resolve(it.key) }

    private fun resolve(world: String?): BackgroundActionbar? {
        val override = world?.let(worlds::get)
        val interval = override?.updateIntervalMilliseconds ?: updateIntervalMilliseconds
        val path = if (override == null) "" else "worlds.$world."
        require(interval > 0) { "${path}updateIntervalMilliseconds must be positive" }
        if (!(override?.enabled ?: enabled)) return null
        val message = override?.text ?: text
        require(message.isNotBlank()) { "${path}text must not be blank for an enabled background" }
        return BackgroundActionbar(message, interval, override?.animationMode ?: animationMode)
    }
}

internal class BackgroundActionbar(val text: String, val updateIntervalMilliseconds: Long, val animationMode: ActionbarAnimationMode)

@Serializable
class WorldActionbarConfiguration(
    val enabled: Boolean? = null,
    @TimeUnit("milliseconds") val updateIntervalMilliseconds: Long? = null,
    val text: String? = null,
    val animationMode: ActionbarAnimationMode? = null
)
