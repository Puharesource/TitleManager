package dev.tarkan.titlemanager.minecraft.authoring

import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import dev.tarkan.titlemanager.time.TitleManagerDuration

private val backgroundFields = setOf("enabled", "updateInterval", "updateIntervalMilliseconds", "text", "animationMode")
private val rootFields = backgroundFields + setOf("worlds", "messages", "textFormat", "extensions")
private val messageFields = setOf("text", "duration", "persistent", "expiration", "animationMode")

class ActionbarSource(val source: SourceValue) {
    private val fields = source.mapping(rootFields)
    val textFormat = fields["textFormat"]?.optional()?.textMode()

    fun resolve(global: TextMode): ResolvedActionbars {
        val main = ResolvedBackground(source.location, fields, null)
        val worlds = fields["worlds"]?.mapping().orEmpty().mapValues { (_, world) ->
            val layout = world.mapping(backgroundFields)
            layout.checkDurationKeys("updateInterval")
            ResolvedBackground(world.location, layout.filterValues { it !is SourceValue.Null }, main)
        }
        val messages = fields["messages"]?.mapping().orEmpty().mapValues { (id, value) ->
            if (id.isBlank() || id.any(Char::isWhitespace)) value.fail("Use a message name without spaces")
            ResolvedActionbarMessage(value)
        }
        return ResolvedActionbars(textFormat ?: global, main, worlds, messages)
    }
}

class ResolvedActionbars internal constructor(
    val mode: TextMode,
    val main: ResolvedBackground,
    val worlds: Map<String, ResolvedBackground>,
    val messages: Map<String, ResolvedActionbarMessage>,
) {
    val activeFields = messages.values.map { it.text } + (listOf(main) + worlds.values).filter { it.enabled }.map { it.text }.distinct()
}

enum class ActionbarMode { LOOP, HOLD }

enum class ActionbarExpiration { CLEAR, FADE }

class ResolvedBackground internal constructor(at: SourceLocation, fields: Map<String, SourceValue>, parent: ResolvedBackground?) {
    val enabled: Boolean = fields["enabled"]?.boolean() ?: parent?.enabled ?: false
    val updateInterval: TitleManagerDuration = fields.updateInterval() ?: parent?.updateInterval ?: defaultInterval
    val updateIntervalMilliseconds get() = updateInterval.toElapsed(50).quantity
    val text: SourceValue.Scalar = fields["text"]?.textField() ?: parent?.text ?: at.defaultField("text", "%{name} | %{ping}ms")
    val animationMode: ActionbarMode = fields["animationMode"]?.mode() ?: parent?.animationMode ?: ActionbarMode.LOOP

    init {
        if (enabled && text.value.isBlank()) text.fail("text must not be blank for an enabled background")
    }
}

class ResolvedActionbarMessage internal constructor(source: SourceValue) {
    private val fields = source.mapping(messageFields)
    val text = fields["text"]?.textField() ?: source.fail("Message text is required")
    val duration = fields["duration"]?.optional()?.duration()
    val persistent = fields["persistent"]?.boolean() ?: false
    val expiration = fields["expiration"]?.optional()?.let { value ->
        ActionbarExpiration.entries.find { it.name.lowercase() == value.text() } ?: value.fail("Expected clear or fade")
    }
    val animationMode = fields["animationMode"]?.optional()?.mode()

    init {
        if (text.value.isBlank()) text.fail("Message text must not be blank")
        if (persistent && duration != null) fields.getValue("persistent").fail("Choose either persistent or duration")
        if (expiration != null && duration == null) fields.getValue("expiration").fail("expiration requires duration")
        if (animationMode != null && duration == null && !persistent) fields.getValue("animationMode").fail("animationMode requires duration or persistent")
    }
}

internal fun SourceValue.mode() = ActionbarMode.entries.find { it.name.lowercase() == text() } ?: fail("Unknown animationMode '${text()}'. Use loop or hold")

internal fun SourceValue.duration(positive: Boolean = true): TitleManagerDuration {
    val raw = if (this is SourceValue.Scalar && kind == SourceValue.Scalar.Kind.NUMBER) value else text()
    return try {
        TitleManagerDuration.parse(raw).also { require(!positive || it.quantity > 0) { "Use a positive lifetime" } }
    } catch (failure: IllegalArgumentException) {
        fail("duration.invalid", "Invalid duration '$raw'. ${failure.message}", "Use a positive duration such as 20t or 1s")
    }
}
