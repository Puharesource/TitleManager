package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.context.ActionbarAnimationMode
import dev.tarkan.titlemanager.bukkit.context.ActionbarLifetime
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
open class MessageFields(
    val title: String? = null,
    val subtitle: String? = null,
    val timings: MessageTimings? = null,
    @TimeUnit("ticks or elapsed") val delay: String? = null,
    val actionbar: JsonElement? = null,
    val bossBar: JsonElement? = null,
)

@Serializable
internal class ActionFields(
    val reference: String? = null,
    val text: String? = null,
    @TimeUnit("ticks or elapsed") val delay: String? = null,
    @TimeUnit("ticks or elapsed") val duration: String? = null,
    val persistent: Boolean? = null,
    val expiration: ActionbarLifetime.Expiration? = null,
    val animationMode: ActionbarAnimationMode? = null,
)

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
)

@Serializable
class BossBarEffects(
    val darkenSky: Boolean = false,
    val playMusic: Boolean = false,
    val fog: Boolean = false,
)

@Serializable
internal class BarFields(
    val reference: String? = null,
    val text: String? = null,
    @TimeUnit("ticks or elapsed") val delay: String? = null,
    @TimeUnit("ticks or elapsed") val duration: String? = null,
    val color: String? = null,
    val style: String? = null,
    val progress: JsonElement? = null,
    val effects: BossBarEffects? = null,
)

@Serializable
class MessageTimings(
    @TimeUnit("ticks or elapsed") val fadeIn: String? = null,
    @TimeUnit("ticks or elapsed") val stay: String? = null,
    @TimeUnit("ticks or elapsed") val fadeOut: String? = null,
)
