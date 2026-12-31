package dev.tarkan.titlemanager.minecraft.authoring

import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import dev.tarkan.titlemanager.time.TitleManagerDuration

private val rootFields = setOf("extensions", "textFormat", "enabled", "updateInterval", "updateIntervalMilliseconds", "maxVisibleBars", "bars")
private val worldFields = setOf("enabled", "order", "mandatory", "text", "color", "style", "progress", "effects")
private val barFields = worldFields + setOf("type", "duration", "worlds")
private val effectFields = setOf("darkenSky", "playMusic", "fog")
private val progressFields = setOf("value", "current", "max", "countdown", "follow", "inverted", "transition")

class BossBarSource(val source: SourceValue) {
    private val fields = source.mapping(rootFields)
    val textFormat = fields["textFormat"]?.optional()?.textMode()

    fun resolve(countdowns: ResolvedCountdowns): ResolvedBossBars = resolve(countdowns, namedRequests = false)

    /** Versioned installations can request bars independently of automatic starts. */
    fun resolve(countdowns: ResolvedCountdowns, namedRequests: Boolean): ResolvedBossBars {
        val active = mutableSetOf<SourceValue.Scalar>()
        val enabled = fields["enabled"]?.boolean() ?: false
        val interval = fields.updateInterval() ?: defaultInterval
        val limit = fields["maxVisibleBars"]?.optional()?.let {
            val value = it.integer()
            if (value < 0) it.fail("maxVisibleBars must be non-negative")
            value
        }
        val bars = fields["bars"]?.mapping().orEmpty().mapValues { (id, value) ->
            if (id.isBlank() || id.any(Char::isWhitespace)) value.fail("Use a name without spaces")
            value.definition(countdowns, if (enabled || namedRequests) active else null, includePersistent = enabled)
        }
        return ResolvedBossBars(enabled, interval, limit, bars, active.toList(), fields["enabled"]?.location ?: source.location, namedRequests)
    }

    private fun SourceValue.definition(
        countdowns: ResolvedCountdowns,
        requestedFields: MutableSet<SourceValue.Scalar>?,
        includePersistent: Boolean,
    ): BossBarDefinition {
        val base = mapping(barFields)
        val type = base["type"]?.let { input ->
            BossBarType.entries.find { it.name.lowercase() == input.text() } ?: input.fail("Expected persistent, timed or controlled")
        } ?: BossBarType.PERSISTENT
        val active = requestedFields.takeIf { includePersistent || type != BossBarType.PERSISTENT }
        val overrides = base["worlds"]?.mapping().orEmpty().mapValues { (_, value) ->
            value.mapping(worldFields).filterValues { it !is SourceValue.Null }
        }
        val bar = BossBarDefinition(
            enabled = base["enabled"]?.boolean() ?: true,
            type = type,
            duration = base["duration"]?.optional()?.duration(),
            order = base["order"]?.integer() ?: 0,
            mandatory = base["mandatory"]?.boolean() ?: false,
            text = base["text"]?.text() ?: location.defaultField("text", "").fail("Bar text is required"),
            color = base["color"]?.text() ?: "white",
            style = base["style"]?.text() ?: "solid",
            progress = base["progress"]?.optional()?.bossBarProgress(),
            effects = base["effects"]?.bossBarEffects() ?: BossBarEffects(),
            worlds = overrides.mapValues { (_, world) -> world.override() },
        )
        bar.check(base, countdowns, active)
        for ((world, changes) in overrides) {
            val display = bar.inWorld(world)
            display.check(base + changes, countdowns, active)
            if (display.followedCountdown != bar.followedCountdown) {
                changes.getValue("progress").conflict("bossbar.lifetime", "World overrides must preserve the Countdown lifetime")
            }
        }
        return bar
    }
}

class ResolvedBossBars internal constructor(
    val enabled: Boolean,
    val updateInterval: TitleManagerDuration,
    val maxVisibleBars: Int?,
    val bars: Map<String, BossBarDefinition>,
    val activeFields: List<SourceValue.Scalar>,
    private val location: SourceLocation,
    private val namedRequests: Boolean,
) {
    val updateIntervalMilliseconds get() = updateInterval.toElapsed(50).quantity

    /** Unsupported servers skip optional bars and continue to deliver other displays. */
    fun delivery(support: Support): Diagnostic? {
        if (!enabled && !namedRequests) return null
        val fallback = if (support.level == SupportLevel.UNAVAILABLE) Support(SupportLevel.DEGRADED, support.reason) else support
        return requirement(Stage.PLATFORM, "boss-bar", fallback, location)
    }
}

private fun Map<String, SourceValue>.override(): WorldBossBarConfiguration {
    val effects = get("effects")?.mapping(effectFields)
    return WorldBossBarConfiguration(
        get("enabled")?.boolean(),
        get("order")?.integer(),
        get("mandatory")?.boolean(),
        get("text")?.text(),
        get("color")?.text(),
        get("style")?.text(),
        get("progress")?.bossBarProgress(),
        effects?.let {
            WorldBossBarEffects(it["darkenSky"]?.optional()?.boolean(), it["playMusic"]?.optional()?.boolean(), it["fog"]?.optional()?.boolean())
        },
    )
}

private fun SourceValue.percent() = if (this is SourceValue.Scalar && kind == SourceValue.Scalar.Kind.NUMBER) value else text()

internal fun SourceValue.bossBarEffects(): BossBarEffects {
    val effects = mapping(effectFields)
    return BossBarEffects(
        effects["darkenSky"]?.boolean() ?: false,
        effects["playMusic"]?.boolean() ?: false,
        effects["fog"]?.boolean() ?: false,
    )
}

internal fun SourceValue.bossBarProgress(): BossBarProgress {
    if (this is SourceValue.Scalar) return BossBarProgress(value = percent())
    val fields = mapping(progressFields)
    return BossBarProgress(
        fields["value"]?.optional()?.percent(),
        fields["current"]?.optional()?.percent(),
        fields["max"]?.optional()?.percent(),
        fields["countdown"]?.optional()?.text(),
        fields["follow"]?.boolean() ?: false,
        fields["inverted"]?.boolean() ?: false,
        fields["transition"]?.optional()?.duration(),
    )
}

private fun BossBarDefinition.check(
    fields: Map<String, SourceValue>,
    countdowns: ResolvedCountdowns,
    active: MutableSet<SourceValue.Scalar>?,
) {
    val fill = fields["progress"]
    val properties = (fill as? SourceValue.Mapping)?.entries.orEmpty()
    val link = properties["countdown"]?.optional()
    if (link != null && link.text() !in countdowns.definitions) {
        link.conflict("countdown.missing", "Unknown Countdown '${link.text()}'. Define it in countdowns.yml")
    }
    checkSettings { key, message ->
        val input = when {
            key.startsWith("progress.") -> properties[key.substringAfter('.')] ?: fill
            else -> fields[key]
        }
        val parent = fields.getValue("text").location
        val path = "${parent.path.substringBeforeLast('.')}.$key"
        val at = input ?: SourceValue.Scalar(SourceLocation(parent.name, path, parent.line, parent.column), "")
        at.conflict("bossbar.invalid", message)
    }
    if (enabled && active != null) {
        listOfNotNull(fields["text"], fields["color"], fields["style"], fill, properties["value"], properties["current"], properties["max"])
            .filterIsInstanceTo<SourceValue.Scalar, MutableSet<SourceValue.Scalar>>(active)
    }
}
