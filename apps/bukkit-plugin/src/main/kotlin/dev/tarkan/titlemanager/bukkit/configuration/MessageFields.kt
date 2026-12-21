package dev.tarkan.titlemanager.bukkit.configuration

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlNode
import com.charleskorn.kaml.YamlScalar
import dev.tarkan.titlemanager.bukkit.context.ActionbarAnimationMode
import dev.tarkan.titlemanager.bukkit.context.ActionbarLifetime
import dev.tarkan.titlemanager.bukkit.context.BossBarActivations.Reference
import dev.tarkan.titlemanager.time.Timing
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlinx.serialization.Serializable

internal inline fun <reified T> YamlNode.decodeAt(path: String): T = try {
    Yaml.default.decodeFromYamlNode<T>(this)
} catch (error: Exception) {
    throw IllegalArgumentException("$path: ${error.message}", error)
}

/** Shared settings for a Welcome, an Announcement or a Countdown message. */
@Serializable
open class MessageFields(
    val title: String? = null,
    val subtitle: String? = null,
    val timings: MessageTimings? = null,
    @TimeUnit("ticks or elapsed") val delay: String? = null,
    val actionbar: YamlNode? = null,
    val bossBar: YamlNode? = null,
) {
    internal fun resolve(
        path: String,
        bars: BossBarsConfiguration,
        actionbars: ActionbarConfiguration,
        base: DisplayMessage = DisplayMessage(),
        rotationSlot: Boolean = false,
        allowEmptyActionbar: Boolean = false,
    ): DisplayMessage {
        val action = when (actionbar) {
            null -> null
            is YamlScalar -> ActionFields(text = actionbar.content)
            else -> actionbar.decodeAt<ActionFields>("$path.actionbar")
        }
        val boss = when (bossBar) {
            null -> null
            is YamlScalar -> BarFields(reference = bossBar.content)
            else -> bossBar.decodeAt<BarFields>("$path.bossBar")
        }
        return DisplayMessage(
            (title ?: base.title)?.takeUnless { rotationSlot && it.isEmpty() },
            (subtitle ?: base.subtitle)?.takeUnless { rotationSlot && it.isEmpty() },
            timings?.resolve("$path.timings", base.timings) ?: base.timings,
            delay?.durationAt("$path.delay") ?: base.delay,
            action?.resolve(
                "$path.actionbar",
                actionbars,
                base.actionbar,
                allowBlank = (rotationSlot && actionbar is YamlScalar) || (allowEmptyActionbar && action.text == ""),
            ) ?: base.actionbar,
            boss?.resolve("$path.bossBar", bars, base.bossBar) ?: base.bossBar,
        )
    }
}

@Serializable
internal class ActionFields(
    val reference: String? = null,
    val text: String? = null,
    @TimeUnit("ticks or elapsed") val delay: String? = null,
    @TimeUnit("ticks or elapsed") val duration: String? = null,
    val persistent: Boolean? = null,
    val expiration: ActionbarLifetime.Expiration? = null,
    val animationMode: ActionbarAnimationMode? = null,
) {
    fun resolve(path: String, actionbars: ActionbarConfiguration, base: MessageActionbar?, allowBlank: Boolean): MessageActionbar {
        val source = if (reference == null) {
            base?.definition
        } else {
            requireNotNull(actionbars.messages[reference]) { "$path.reference: unknown Actionbar '$reference'" }
        }
        val definition = ActionbarMessageConfiguration(
            text = requireNotNull(text ?: source?.text) { "$path.text is required" },
            duration = duration?.durationAt("$path.duration", positive = true) ?: source?.duration.takeUnless { persistent == true },
            persistent = persistent ?: (duration == null && source?.persistent == true),
            expiration = expiration ?: source?.expiration.takeUnless { persistent == true },
            animationMode = animationMode ?: source?.animationMode,
        )
        definition.validate(path, allowBlank)
        val id = if (text == null) reference ?: base?.reference else null
        return MessageActionbar(definition, delay?.durationAt("$path.delay") ?: base?.delay, id, actionbars.textFormat)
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
    fun resolve() = dev.tarkan.titlemanager.minecraft.authoring.BossBarProgress(value, current, max, countdown, follow, inverted, transition)
}

@Serializable
class BossBarEffects(
    val darkenSky: Boolean = false,
    val playMusic: Boolean = false,
    val fog: Boolean = false,
) {
    fun resolve() = dev.tarkan.titlemanager.minecraft.authoring.BossBarEffects(darkenSky, playMusic, fog)
}

@Serializable
internal class BarFields(
    val reference: String? = null,
    val text: String? = null,
    @TimeUnit("ticks or elapsed") val delay: String? = null,
    @TimeUnit("ticks or elapsed") val duration: String? = null,
    val color: String? = null,
    val style: String? = null,
    val progress: YamlNode? = null,
    val effects: BossBarEffects? = null,
) {
    fun resolve(path: String, bars: BossBarsConfiguration, base: MessageBossBar?): MessageBossBar {
        val source = if (reference == null) {
            base?.definition
        } else {
            requireNotNull(bars.bars[reference]) { "$path.reference: unknown Boss bar '$reference'" }
        }
        val localDuration = duration?.durationAt("$path.duration", positive = true)
        val fill = when (progress) {
            null -> null
            is YamlScalar -> BossBarProgress(value = progress.content)
            else -> progress.decodeAt<BossBarProgress>("$path.progress")
        }?.resolve()
        val flags = effects?.resolve()
        fun applyTo(bar: BossBarDefinition): BossBarDefinition {
            val lifetime = localDuration ?: bar.duration
            return bar.copy(
                type = if (lifetime != null) BossBarType.TIMED else BossBarType.CONTROLLED,
                duration = lifetime,
                text = text ?: bar.text,
                color = color ?: bar.color,
                style = style ?: bar.style,
                progress = fill ?: bar.progress,
                effects = flags ?: bar.effects,
            )
        }
        val definition = applyTo(source ?: BossBarDefinition(text = requireNotNull(text) { "$path.text is required" }))
        // Reapply each layer of overrides to the library definition on reload.
        val named = if (reference != null) {
            Reference(reference, checkNotNull(source).type, ::applyTo)
        } else {
            base?.reference?.let { prior -> Reference(prior.id, prior.type) { applyTo(prior.apply(it)) } }
        }
        return MessageBossBar(
            named?.id ?: base?.id ?: "announcement:$path",
            definition,
            BossBarDisplays(definition, path),
            delay?.durationAt("$path.delay") ?: base?.delay,
            named,
            text != null || (reference == null && base?.localText == true),
        )
    }
}

@Serializable
class MessageTimings(
    @TimeUnit("ticks or elapsed") val fadeIn: String? = null,
    @TimeUnit("ticks or elapsed") val stay: String? = null,
    @TimeUnit("ticks or elapsed") val fadeOut: String? = null,
) {
    internal fun resolve(path: String, base: TitleTimings) = TitleTimings(
        fadeIn?.phase("$path.fadeIn") ?: base.fadeIn,
        stay?.phase("$path.stay") ?: base.stay,
        fadeOut?.phase("$path.fadeOut") ?: base.fadeOut,
    )

    private fun String.phase(path: String) = durationAt(path).also {
        require(it.quantity <= UInt.MAX_VALUE.toLong() / if (it.clock == TitleManagerDuration.Clock.TICKS) 50 else 1) {
            "$path exceeds the Title duration limit"
        }
    }
}

internal fun String.durationAt(path: String, positive: Boolean = false): TitleManagerDuration = try {
    TitleManagerDuration.parse(this).also {
        require(!positive || it.quantity > 0) { "Use a positive duration" }
    }
} catch (error: IllegalArgumentException) {
    throw IllegalArgumentException("$path '$this': ${error.message}", error)
}

internal class DisplayMessage(
    val title: String? = null,
    val subtitle: String? = null,
    val timings: TitleTimings = TitleTimings(),
    val delay: TitleManagerDuration = TitleManagerDuration.ticks(0),
    val actionbar: MessageActionbar? = null,
    val bossBar: MessageBossBar? = null,
) {
    val actionbarDelay get() = actionbar?.delay ?: delay
    val bossBarDelay get() = bossBar?.delay ?: delay
}

internal class MessageActionbar(
    val definition: ActionbarMessageConfiguration,
    val delay: TitleManagerDuration?,
    val reference: String?,
    val namedFormat: TextFormat?,
) {
    val text get() = definition.text
}

internal class MessageBossBar(
    val id: String,
    val definition: BossBarDefinition,
    val displays: BossBarDisplays,
    val delay: TitleManagerDuration?,
    val reference: Reference?,
    val localText: Boolean,
)

internal class TitleTimings(
    val fadeIn: TitleManagerDuration = TitleManagerDuration.ticks(20),
    val stay: TitleManagerDuration = TitleManagerDuration.ticks(40),
    val fadeOut: TitleManagerDuration = TitleManagerDuration.ticks(20),
) {
    // The client advances Title phases at a nominal 20 ticks per second.
    fun clientTiming() = Timing(
        fadeIn.toElapsed(50).quantity.toUInt(),
        stay.toElapsed(50).quantity.toUInt(),
        fadeOut.toElapsed(50).quantity.toUInt(),
    )
}
