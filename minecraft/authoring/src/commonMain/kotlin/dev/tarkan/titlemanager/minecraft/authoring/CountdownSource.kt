package dev.tarkan.titlemanager.minecraft.authoring

import dev.tarkan.titlemanager.time.CountdownSnapshot
import dev.tarkan.titlemanager.time.CountdownState
import dev.tarkan.titlemanager.time.CountdownTiming
import dev.tarkan.titlemanager.time.DisconnectPolicy
import dev.tarkan.titlemanager.time.DurationFormatter
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlin.time.Instant

/** A host can supply named time zones. Reject missing or ambiguous local times instead of guessing. */
fun interface CountdownDates {
    fun epochMillis(timestamp: String, zone: SourceValue.Scalar?): Long
}

class CountdownSource(val source: SourceValue) {
    private val fields = source.mapping(setOf("extensions", "textFormat", "adHocRetention", "countdowns"))
    val textFormat = fields["textFormat"]?.optional()?.textMode()

    fun resolve() = resolve { timestamp, zone ->
        zone?.fail("Supply a CountdownDates resolver for named time zones")
        val instant = Instant.parse(timestamp)
        require(instant.nanosecondsOfSecond % 1_000_000 == 0) { "Use whole milliseconds" }
        instant.toEpochMilliseconds()
    }

    fun resolve(dates: CountdownDates): ResolvedCountdowns {
        val definitions = fields["countdowns"]?.mapping().orEmpty().mapValues { (id, value) ->
            if (!validCountdownId(id)) value.fail("Use a name without whitespace or placeholder delimiters")
            value.countdown(dates)
        }
        val retention = fields["adHocRetention"]?.duration(positive = false) ?: TitleManagerDuration.minutes(5)
        return ResolvedCountdowns(definitions, retention)
    }
}

class ResolvedCountdowns internal constructor(
    val definitions: Map<String, CountdownDefinition>,
    val retention: TitleManagerDuration,
)

fun validCountdownId(id: String) = id.isNotBlank() && id.none { it.isWhitespace() || it in ":|{}" }

private val countdownFields = setOf(
    "duration", "deadline", "startsAt", "timezone", "start", "scope", "onDisconnect", "persistent",
    "format", "inactiveText", "completedText", "milestones", "onComplete", "onCancel",
)

private fun SourceValue.countdown(dates: CountdownDates): CountdownDefinition {
    val fields = mapping(countdownFields)
    val timing = timing(fields, dates)
    val absolute = timing is CountdownTiming.Absolute
    val automatic = when (fields["start"]?.optional()?.text()) {
        null -> absolute
        "automatic" -> true
        "manual" -> false
        else -> fields.getValue("start").fail("Expected automatic or manual")
    }
    val scope = when (fields["scope"]?.text()) {
        null, "global" -> CountdownScope.GLOBAL
        "player" -> CountdownScope.PLAYER
        else -> fields.getValue("scope").fail("Expected global or player")
    }
    val policy = fields["onDisconnect"]?.optional()?.disconnectPolicy(scope, absolute) ?: DisconnectPolicy.CONTINUE

    val milestones = fields["milestones"]?.milestones(timing).orEmpty()
    return CountdownDefinition(
        timing,
        automatic,
        scope,
        policy,
        fields["persistent"]?.boolean() == true || absolute,
        fields["format"]?.formatter() ?: DurationFormatter.pattern("mm:ss"),
        fields["inactiveText"]?.text() ?: "",
        fields["completedText"]?.optional()?.text(),
        milestones,
        fields["onComplete"]?.optional(),
        fields["onCancel"]?.optional(),
    )
}

private fun SourceValue.disconnectPolicy(scope: CountdownScope, absolute: Boolean): DisconnectPolicy {
    if (scope != CountdownScope.PLAYER) fail("onDisconnect requires player scope")
    val value = DisconnectPolicy.entries.find { it.name.lowercase() == text() } ?: fail("Expected continue, pause or cancel")
    if (absolute && value == DisconnectPolicy.PAUSE) fail("Cannot pause an absolute Countdown")
    return value
}

private fun SourceValue.milestones(timing: CountdownTiming): Map<TitleManagerDuration, SourceValue> {
    val clock = (timing as? CountdownTiming.Relative)?.duration?.clock ?: TitleManagerDuration.Clock.ELAPSED
    return buildMap {
        for ((key, message) in mapping()) {
            val threshold = SourceValue.Scalar(message.location, key).duration()
            if (threshold.clock != clock) message.conflict("countdown.clock", "Use the Countdown's $clock clock")
            if (put(threshold, message) != null) message.conflict("countdown.duplicate", "Use distinct Milestone thresholds")
        }
    }
}

private fun SourceValue.formatter() = when (val format = text()) {
    "compact" -> DurationFormatter.COMPACT
    "verbose" -> DurationFormatter.VERBOSE
    else -> try {
        DurationFormatter.pattern(format)
    } catch (failure: IllegalArgumentException) {
        fail("countdown.format", failure.message.orEmpty(), "Use mm:ss, compact or verbose")
    }
}

private fun SourceValue.timing(fields: Map<String, SourceValue>, dates: CountdownDates): CountdownTiming {
    val duration = fields["duration"]?.optional()
    val deadline = fields["deadline"]?.optional()
    val zone = fields["timezone"]?.optional()
    val origin = fields["startsAt"]?.optional()
    if ((duration == null) == (deadline == null)) {
        (duration ?: location.defaultField("duration", "")).conflict("settings.conflict", "Supply exactly one of duration or deadline")
    }
    if (deadline == null) {
        (zone ?: origin)?.fail("This setting requires a deadline")
        return CountdownTiming.Relative(checkNotNull(duration).duration())
    }
    val timezone = zone?.textField()
    fun SourceValue.instant(): Long {
        val timestamp = text()
        return try {
            dates.epochMillis(timestamp, timezone)
        } catch (failure: SourceException) {
            throw failure
        } catch (failure: RuntimeException) {
            fail("countdown.date", "Invalid deadline or timezone. ${failure.message}", "Use an ISO date and time with an explicit offset")
        }
    }
    val end = deadline.instant()
    val start = origin?.instant()
    if (start != null && (start >= end || end - start <= 0)) origin.fail("Use an origin before the deadline within range")
    return CountdownTiming.Absolute(end, start)
}

internal fun SourceValue.conflict(code: String, message: String): Nothing =
    throw SourceException(Diagnostic(code, Stage.SEMANTIC, Severity.ERROR, location, location.path, message, null), null)

enum class CountdownScope { GLOBAL, PLAYER }

class CountdownDefinition(
    val timing: CountdownTiming,
    val automatic: Boolean,
    val scope: CountdownScope,
    val onDisconnect: DisconnectPolicy,
    val persistent: Boolean,
    val formatter: DurationFormatter,
    val inactiveText: String,
    val completedText: String?,
    val milestones: Map<TitleManagerDuration, SourceValue>,
    val onComplete: SourceValue?,
    val onCancel: SourceValue?,
) {
    fun remainingText(reading: CountdownSnapshot): String = when (reading.state) {
        CountdownState.IDLE, CountdownState.CANCELLED -> inactiveText
        CountdownState.COMPLETED -> completedText ?: formatter.formatRemaining(reading.remaining)
        CountdownState.RUNNING, CountdownState.PAUSED -> formatter.formatRemaining(reading.remaining)
    }
}
