package dev.tarkan.titlemanager.bukkit.configuration

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlNode
import dev.tarkan.titlemanager.bukkit.context.ActionbarAnimationMode
import dev.tarkan.titlemanager.bukkit.context.ActionbarLifetime
import dev.tarkan.titlemanager.bukkit.context.BossBarActivations.Reference
import dev.tarkan.titlemanager.minecraft.authoring.ResolvedMessage
import dev.tarkan.titlemanager.minecraft.authoring.SourceLocation
import dev.tarkan.titlemanager.minecraft.authoring.SourceValue
import dev.tarkan.titlemanager.time.Timing
import dev.tarkan.titlemanager.time.TitleManagerDuration

internal inline fun <reified T> YamlNode.decodeAt(path: String): T = try {
    Yaml.default.decodeFromYamlNode<T>(this)
} catch (error: Exception) {
    throw IllegalArgumentException("$path: ${error.message}", error)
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

internal class MessageAdapter(private val bars: BossBarsConfiguration, private val actionbars: ActionbarConfiguration) {
    fun display(message: ResolvedMessage) = DisplayMessage(
        message.title,
        message.subtitle,
        TitleTimings(message.fadeIn, message.stay, message.fadeOut),
        message.delay,
        message.actionbar?.let {
            val config = ActionbarMessageConfiguration(
                it.text,
                it.duration,
                it.persistent,
                it.expiration?.let { value -> ActionbarLifetime.Expiration.valueOf(value.name) },
                it.animationMode?.let { value -> ActionbarAnimationMode.valueOf(value.name) },
            )
            MessageActionbar(config, it.delay, it.reference, actionbars.textFormat)
        },
        message.bossBar?.let { bar ->
            val reference = bar.reference?.let { Reference(it, bars.bars.getValue(it).type, bar::applyTo) }
            val displays = BossBarDisplays(bar.definition, "${message.path}.bossBar")
            MessageBossBar(bar.id, bar.definition, displays, bar.delay, reference, bar.localText)
        },
    )

    fun namedBar(id: String, base: MessageBossBar?): MessageBossBar {
        val source = requireNotNull(bars.bars[id]) { "Announcement.bossBar.reference: unknown Boss bar '$id'" }
        fun apply(bar: BossBarDefinition) = bar.copy(type = if (bar.duration == null) BossBarType.CONTROLLED else BossBarType.TIMED)
        val definition = apply(source)
        return MessageBossBar(id, definition, BossBarDisplays(definition, "Announcement.bossBar"), base?.delay, Reference(id, source.type, ::apply), false)
    }
}

// Diagnose a text field at the layer that declared it, even when many schedules share a definition.
internal fun ResolvedMessage.configuredText() = buildList {
    fun addText(key: String, node: SourceValue?, usage: ConfiguredText.Usage = ConfiguredText.Usage.DISPLAY) {
        if (node !is SourceValue.Scalar) return
        val at = node.location
        val setting = "$path.$key"
        add(ConfiguredText(at.name, setting, node.value, usage, SourceLocation(at.name, setting, at.line, at.column)))
    }
    addText("title", fields["title"])
    addText("subtitle", fields["subtitle"])
    val action = fields["actionbar"]
    addText("actionbar.text", if (action is SourceValue.Mapping) action.entries["text"] else action)
    val bar = fields["bossBar"] as? SourceValue.Mapping
    if (bar != null) {
        for (key in listOf("text", "color", "style")) addText("bossBar.$key", bar.entries[key])
        val fill = bar.entries["progress"]
        if (fill is SourceValue.Mapping) {
            addText("bossBar.progress", fill.entries["value"])
            addText("bossBar.progress.current", fill.entries["current"])
            addText("bossBar.progress.max", fill.entries["max"])
        } else {
            addText("bossBar.progress", fill)
        }
    }
    fields["chat"]?.sequence()?.forEachIndexed { index, line ->
        val values = (line as? SourceValue.Mapping)?.entries.orEmpty()
        addText("chat[$index].text", values["text"] ?: line, ConfiguredText.Usage.CHAT)
        addText("chat[$index].hover", values["hover"], ConfiguredText.Usage.CHAT)
        addText("chat[$index].click.value", (values["click"] as? SourceValue.Mapping)?.entries?.get("value"), ConfiguredText.Usage.CLICK_VALUE)
    }
}
