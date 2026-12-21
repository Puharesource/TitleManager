package dev.tarkan.titlemanager.minecraft.authoring

import dev.tarkan.titlemanager.time.TitleManagerDuration

internal val displayKeys = setOf("title", "subtitle", "actionbar", "bossBar")
internal val messageKeys = displayKeys + setOf("timings", "delay")
private val phaseKeys = setOf("fadeIn", "stay", "fadeOut")
private val sharedKeys = setOf("reference", "text", "delay", "duration")
private val actionKeys = sharedKeys + setOf("persistent", "expiration", "animationMode")
private val barKeys = sharedKeys + setOf("color", "style", "progress", "effects")

enum class MessageSelection { RANDOM, SEQUENTIAL, SHUFFLE, WEIGHTED }

internal fun SourceValue.selection(): MessageSelection = MessageSelection.entries.find { it.name.equals(text(), true) }
    ?: fail("${if (location.path == "selection") "welcome.selection" else location.path} has unknown strategy '${text()}'")

internal fun SourceValue.weight(): Double {
    if (this is SourceValue.Scalar && (kind == SourceValue.Scalar.Kind.NUMBER || kind == SourceValue.Scalar.Kind.UNTYPED)) {
        value.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }?.let { return it }
    }
    fail("${if (location.path == "weight") "welcome.weight" else location.path} must be positive and finite")
}

internal fun SourceValue.field(key: String): SourceValue {
    val path = if (location.path.isEmpty()) key else "${location.path}.$key"
    return SourceValue.Scalar(SourceLocation(location.name, path, location.line, location.column), "")
}

internal fun SourceValue.settings(keys: Set<String>) = mapping(keys).filterValues { it !is SourceValue.Null }

class ResolvedMessage internal constructor(
    val path: String,
    val fields: Map<String, SourceValue>,
    val title: String?,
    val subtitle: String?,
    val fadeIn: TitleManagerDuration,
    val stay: TitleManagerDuration,
    val fadeOut: TitleManagerDuration,
    val delay: TitleManagerDuration,
    val actionbar: MessageActionbar?,
    val bossBar: MessageBossBar?,
)

class MessageActionbar internal constructor(
    val reference: String?,
    val text: String,
    val delay: TitleManagerDuration?,
    val duration: TitleManagerDuration?,
    val persistent: Boolean,
    val expiration: ActionbarExpiration?,
    val animationMode: ActionbarMode?,
)

class MessageBossBar internal constructor(
    val id: String,
    val reference: String?,
    val definition: BossBarDefinition,
    val delay: TitleManagerDuration?,
    val localText: Boolean,
    private val overrides: (BossBarDefinition) -> BossBarDefinition,
) {
    /** Reapply all local layers when a named library bar changes during playback. */
    fun applyTo(bar: BossBarDefinition) = overrides(bar)
}

/** The libraries for one candidate configuration. No live server lookups. */
class MessageLibrary private constructor(
    private val actions: Map<String, ResolvedActionbarMessage>,
    private val bars: Map<String, BossBarDefinition>,
    private val countdowns: Set<String>,
) {
    constructor() : this(emptyMap(), emptyMap(), emptySet())
    constructor(actions: ResolvedActionbars, bars: ResolvedBossBars, countdowns: ResolvedCountdowns) :
        this(actions.messages, bars.bars, countdowns.definitions.keys)

    internal fun resolve(
        path: String,
        fields: Map<String, SourceValue>,
        base: ResolvedMessage? = null,
        welcome: Boolean = false,
        rotation: Boolean = false,
    ): ResolvedMessage {
        val timing = fields["timings"]?.settings(phaseKeys).orEmpty()
        fun phase(key: String, inherited: TitleManagerDuration?, ticks: Long): TitleManagerDuration {
            val value = timing[key] ?: return inherited ?: TitleManagerDuration.ticks(ticks)
            val duration = value.duration(false)
            val factor = if (duration.clock == TitleManagerDuration.Clock.TICKS) 50 else 1
            if (duration.quantity > UInt.MAX_VALUE.toLong() / factor) value.fail("Exceeds the Title duration limit")
            return duration
        }
        return ResolvedMessage(
            path,
            fields,
            (fields["title"]?.text() ?: base?.title)?.takeUnless { rotation && it.isEmpty() },
            (fields["subtitle"]?.text() ?: base?.subtitle)?.takeUnless { rotation && it.isEmpty() },
            phase("fadeIn", base?.fadeIn, 20),
            phase("stay", base?.stay, 40),
            phase("fadeOut", base?.fadeOut, 20),
            fields["delay"]?.duration(false) ?: base?.delay ?: TitleManagerDuration.ticks(0),
            fields["actionbar"]?.action(base?.actionbar, welcome, rotation) ?: base?.actionbar,
            fields["bossBar"]?.bar("$path.bossBar", base?.bossBar) ?: base?.bossBar,
        )
    }

    private fun SourceValue.action(base: MessageActionbar?, welcome: Boolean, rotation: Boolean): MessageActionbar {
        val fields = if (this is SourceValue.Scalar) mapOf("text" to this) else settings(actionKeys)
        val source = actionSource(fields, base)
        val text = actionText(fields, source, welcome, rotation)
        val persistent = fields["persistent"]?.boolean() ?: ("duration" !in fields && source?.persistent == true)
        val duration = fields["duration"]?.duration() ?: source?.duration.takeUnless { persistent }
        val expiration = fields["expiration"]?.let { value ->
            ActionbarExpiration.entries.find { it.name.lowercase() == value.text() } ?: value.fail("Expected clear or fade")
        } ?: source?.expiration.takeUnless { persistent }
        val mode = fields["animationMode"]?.mode() ?: source?.animationMode
        checkLifetime(persistent, duration, expiration, mode)
        return MessageActionbar(
            source?.reference.takeUnless { "text" in fields },
            text,
            fields["delay"]?.duration(false) ?: base?.delay,
            duration,
            persistent,
            expiration,
            mode,
        )
    }

    private fun actionSource(fields: Map<String, SourceValue>, base: MessageActionbar?): MessageActionbar? {
        val name = fields["reference"]?.text() ?: return base
        val action = actions[name] ?: fields.getValue("reference").conflict("actionbar.missing", "Unknown Actionbar '$name'")
        return MessageActionbar(name, action.text.value, null, action.duration, action.persistent, action.expiration, action.animationMode)
    }

    private fun SourceValue.actionText(fields: Map<String, SourceValue>, source: MessageActionbar?, welcome: Boolean, rotation: Boolean): String {
        val text = fields["text"]?.text() ?: source?.text ?: field("text").fail("Actionbar text is required")
        if (text.isBlank() && !(rotation && this is SourceValue.Scalar) && !(welcome && fields["text"]?.text() == "")) {
            field("text").fail("Actionbar text must not be blank")
        }
        return text
    }

    private fun SourceValue.checkLifetime(
        persistent: Boolean,
        duration: TitleManagerDuration?,
        expiration: ActionbarExpiration?,
        mode: ActionbarMode?,
    ) {
        if (persistent && duration != null) fail("Choose either persistent or duration")
        if (expiration != null && duration == null) field("expiration").fail("Expiration requires duration")
        if (mode != null && duration == null && !persistent) field("animationMode").fail("Animation mode requires duration or persistent")
    }

    private fun SourceValue.bar(path: String, base: MessageBossBar?): MessageBossBar {
        val fields = if (this is SourceValue.Scalar) mapOf("reference" to this) else settings(barKeys)
        val name = fields["reference"]?.text()
        val parent = base.takeIf { name == null }
        val text = fields["text"]?.text()
        val source = if (name != null) {
            bars[name] ?: field("reference").conflict("bossbar.missing", "Unknown Boss bar '$name'")
        } else {
            parent?.definition ?: BossBarDefinition(text = text ?: field("text").fail("Boss bar text is required"))
        }
        val overrides = BarOverrides(text, fields)
        val definition = overrides.apply(source)
        validateBar(definition, fields)
        return MessageBossBar(
            name ?: parent?.id ?: "announcement:$path",
            name ?: parent?.reference,
            definition,
            fields["delay"]?.duration(false) ?: base?.delay,
            text != null || parent?.localText == true,
        ) { overrides.apply(parent?.applyTo(it) ?: it) }
    }

    private fun SourceValue.validateBar(definition: BossBarDefinition, fields: Map<String, SourceValue>) {
        definition.progress?.countdown?.let {
            if (it !in countdowns) field("progress.countdown").conflict("countdown.missing", "Unknown Countdown '$it'")
        }
        definition.checkSettings { key, issue -> (fields[key] ?: field(key)).conflict("bossbar.invalid", issue) }
        for (world in definition.worlds.keys) {
            val display = definition.inWorld(world)
            display.checkSettings { key, issue -> field(key).conflict("bossbar.invalid", "$world $issue") }
            if (display.followedCountdown != definition.followedCountdown) {
                field("progress.follow").conflict("bossbar.lifetime", "World overrides must preserve the Countdown lifetime")
            }
        }
    }

    private class BarOverrides(private val text: String?, fields: Map<String, SourceValue>) {
        private val duration = fields["duration"]?.duration()
        private val color = fields["color"]?.text()
        private val style = fields["style"]?.text()
        private val progress = fields["progress"]?.bossBarProgress()
        private val effects = fields["effects"]?.bossBarEffects()

        fun apply(bar: BossBarDefinition): BossBarDefinition {
            val lifetime = duration ?: bar.duration
            return bar.copy(
                type = if (lifetime != null) BossBarType.TIMED else BossBarType.CONTROLLED,
                duration = lifetime,
                text = text ?: bar.text,
                color = color ?: bar.color,
                style = style ?: bar.style,
                progress = progress ?: bar.progress,
                effects = effects ?: bar.effects,
            )
        }
    }
}
