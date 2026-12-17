package dev.tarkan.titlemanager.bukkit.configuration

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlNode
import com.charleskorn.kaml.YamlScalar
import dev.tarkan.titlemanager.bukkit.api.BossBarDisplay
import dev.tarkan.titlemanager.time.TitleManagerDuration
import dev.tarkan.titlemanager.time.Timing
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
    val bossBar: YamlNode? = null
) {
    internal fun resolve(path: String, bars: BossBarsConfiguration, base: DisplayMessage = DisplayMessage()): DisplayMessage {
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
            title ?: base.title,
            subtitle ?: base.subtitle,
            timings?.resolve("$path.timings", base.timings) ?: base.timings,
            delay?.durationAt("$path.delay") ?: base.delay,
            action?.resolve("$path.actionbar", base.actionbar) ?: base.actionbar,
            boss?.resolve("$path.bossBar", bars, base.bossBar) ?: base.bossBar
        )
    }
}

@Serializable
private class ActionFields(val text: String? = null, val delay: String? = null, val duration: String? = null) {
    fun resolve(path: String, base: MessageActionbar?) = MessageActionbar(
        requireNotNull((text ?: base?.text)?.takeIf(String::isNotBlank)) { "$path.text must not be blank" },
        delay?.durationAt("$path.delay") ?: base?.delay,
        duration?.durationAt("$path.duration", positive = true) ?: base?.duration
    )
}

@Serializable
private class BarFields(
    val reference: String? = null,
    val text: String? = null,
    @TimeUnit("ticks or elapsed") val delay: String? = null,
    val duration: String? = null,
    val color: String? = null,
    val style: String? = null,
    val progress: String? = null,
    val effects: BossBarEffects? = null
) {
    fun resolve(path: String, bars: BossBarsConfiguration, base: MessageBossBar?): MessageBossBar {
        val source = if (reference == null) base?.definition
            else requireNotNull(bars.bars[reference]) { "$path.reference: unknown Boss bar '$reference'" }
        val lifetime = duration?.durationAt("$path.duration", positive = true) ?: source?.duration
        val definition = BossBarDefinition(
            type = if (lifetime != null) BossBarType.TIMED else source?.type ?: BossBarType.PERSISTENT,
            duration = lifetime,
            text = requireNotNull(text ?: source?.text) { "$path.text is required" },
            color = color ?: source?.color ?: "white",
            style = style ?: source?.style ?: "solid",
            progress = progress ?: source?.progress ?: "100",
            effects = effects ?: source?.effects ?: BossBarEffects()
        )
        return MessageBossBar(definition, definition.display(path), delay?.durationAt("$path.delay") ?: base?.delay)
    }
}

@Serializable
class MessageTimings(
    @TimeUnit("ticks or elapsed") val fadeIn: String? = null,
    @TimeUnit("ticks or elapsed") val stay: String? = null,
    @TimeUnit("ticks or elapsed") val fadeOut: String? = null
) {
    internal fun resolve(path: String, base: TitleTimings) = TitleTimings(
        fadeIn?.phase("$path.fadeIn") ?: base.fadeIn,
        stay?.phase("$path.stay") ?: base.stay,
        fadeOut?.phase("$path.fadeOut") ?: base.fadeOut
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
    val bossBar: MessageBossBar? = null
) {
    val actionbarDelay get() = actionbar?.delay ?: delay
    val bossBarDelay get() = bossBar?.delay ?: delay
}

internal class MessageActionbar(val text: String, val delay: TitleManagerDuration?, val duration: TitleManagerDuration?)

internal class MessageBossBar(val definition: BossBarDefinition, val display: BossBarDisplay, val delay: TitleManagerDuration?)

internal class TitleTimings(
    val fadeIn: TitleManagerDuration = TitleManagerDuration.ticks(20),
    val stay: TitleManagerDuration = TitleManagerDuration.ticks(40),
    val fadeOut: TitleManagerDuration = TitleManagerDuration.ticks(20)
) {
    // The client advances Title phases at a nominal 20 ticks per second.
    fun clientTiming() = Timing(
        fadeIn.toElapsed(50).quantity.toUInt(),
        stay.toElapsed(50).quantity.toUInt(),
        fadeOut.toElapsed(50).quantity.toUInt()
    )
}
