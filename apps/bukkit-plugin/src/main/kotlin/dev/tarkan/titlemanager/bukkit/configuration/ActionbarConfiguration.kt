package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.context.ActionbarAnimationMode
import dev.tarkan.titlemanager.bukkit.context.ActionbarLifetime
import dev.tarkan.titlemanager.minecraft.authoring.ActionbarSource
import dev.tarkan.titlemanager.minecraft.authoring.ResolvedActionbars
import dev.tarkan.titlemanager.minecraft.authoring.ResolvedBackground
import dev.tarkan.titlemanager.minecraft.authoring.SourceLocation
import dev.tarkan.titlemanager.minecraft.authoring.SourceValue
import dev.tarkan.titlemanager.minecraft.expressions.MinecraftDuration
import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlinx.serialization.Serializable

class ActionbarConfiguration internal constructor(internal val design: ResolvedActionbars) {
    constructor() : this(ActionbarSource(SourceValue.Mapping(SourceLocation("actionbar.yml", "", null, null), emptyMap())).resolve(TextMode.LEGACY))

    val textFormat = TextFormat.valueOf(design.mode.name)
    val enabled = design.main.enabled
    val updateIntervalMilliseconds = design.main.updateIntervalMilliseconds
    val text = design.main.text.value
    val messages = design.messages.mapValues { (_, message) ->
        ActionbarMessageConfiguration(
            message.text.value,
            message.duration?.let {
                when (it.clock) {
                    MinecraftDuration.Clock.TICKS -> TitleManagerDuration.ticks(it.quantity)
                    MinecraftDuration.Clock.ELAPSED -> TitleManagerDuration.milliseconds(it.quantity)
                }
            },
            message.persistent,
            message.expiration?.let { ActionbarLifetime.Expiration.valueOf(it.name) },
            message.animationMode?.let { ActionbarAnimationMode.valueOf(it.name) },
        )
    }

    internal val background = design.main.background()
    internal val worldBackgrounds = design.worlds.mapValues { it.value.background() }
}

private fun ResolvedBackground.background() = if (enabled) BackgroundActionbar(text.value, updateIntervalMilliseconds, ActionbarAnimationMode.valueOf(animationMode.name)) else null

internal class BackgroundActionbar(val text: String, val updateIntervalMilliseconds: Long, val animationMode: ActionbarAnimationMode)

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
