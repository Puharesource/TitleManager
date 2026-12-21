package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.context.ActionbarAnimationMode
import dev.tarkan.titlemanager.bukkit.context.ActionbarLifetime
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
class ActionbarConfiguration(
    val textFormat: TextFormat? = null,
    val enabled: Boolean = false,
    @TimeUnit("milliseconds") val updateIntervalMilliseconds: Long = 50,
    val text: String = "%{name} | %{ping}ms",
    val worlds: Map<String, WorldActionbarConfiguration> = emptyMap(),
    val animationMode: ActionbarAnimationMode = ActionbarAnimationMode.LOOP,
    val messages: Map<String, ActionbarMessageConfiguration> = emptyMap(),
) {
    init {
        for ((id, message) in messages) {
            require(id.isNotBlank() && id.none(Char::isWhitespace)) { "messages.$id needs a name without spaces" }
            message.validate("messages.$id")
        }
    }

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
    val animationMode: ActionbarAnimationMode? = null,
)

@Serializable
class ActionbarMessageConfiguration(
    val text: String,
    @TimeUnit("ticks or elapsed")
    @Serializable(with = ActionbarDurationSerializer::class)
    val duration: TitleManagerDuration? = null,
    val persistent: Boolean = false,
    val expiration: ActionbarLifetime.Expiration? = null,
    val animationMode: ActionbarAnimationMode? = null,
) {
    internal fun validate(path: String, allowBlank: Boolean = false) {
        require(allowBlank || text.isNotBlank()) { "$path.text must not be blank" }
        require(!persistent || duration == null) { "$path needs either persistent or duration" }
        require(expiration == null || duration != null) { "$path.expiration requires duration" }
        require(animationMode == null || duration != null || persistent) {
            "$path.animationMode requires duration or persistent"
        }
    }

    val lifetime: ActionbarLifetime
        get() = when {
            persistent -> ActionbarLifetime.Persistent
            duration != null -> ActionbarLifetime.Timed(duration, expiration ?: ActionbarLifetime.Expiration.CLEAR)
            else -> ActionbarLifetime.Native
        }
}
