package dev.tarkan.titlemanager.bukkit.configuration

import com.charleskorn.kaml.YamlNode
import dev.tarkan.titlemanager.time.CountdownMilestones
import dev.tarkan.titlemanager.time.CountdownSnapshot
import dev.tarkan.titlemanager.time.CountdownState
import dev.tarkan.titlemanager.time.CountdownTiming
import dev.tarkan.titlemanager.time.DisconnectPolicy
import dev.tarkan.titlemanager.time.DurationFormatter
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalQueries

internal fun validCountdownId(id: String) = id.isNotBlank() && id.none { it.isWhitespace() || it in ":|{}" }

@Serializable
class CountdownConfiguration(
    private val countdowns: Map<String, CountdownSettings> = emptyMap(),
    @TimeUnit("ticks or elapsed") val adHocRetention: String = "5m",
    val textFormat: TextFormat? = null,
) {
    @Transient
    val retention = try {
        TitleManagerDuration.parse(adHocRetention)
    } catch (error: IllegalArgumentException) {
        throw IllegalArgumentException("adHocRetention: ${error.message}", error)
    }

    @Transient
    val definitions = countdowns.mapValues { (id, settings) ->
        require(validCountdownId(id)) {
            "countdowns.$id needs a name without whitespace or placeholder delimiters"
        }
        settings.resolve("countdowns.$id")
    }

    internal fun resolveMessages(catalog: AnnouncementCatalog) = countdowns.mapValues { (id, settings) ->
        val path = "countdowns.$id"
        val timing = definitions.getValue(id).timing
        val clock = (timing as? CountdownTiming.Relative)?.duration?.clock ?: TitleManagerDuration.Clock.ELAPSED
        CountdownMessages(
            buildMap {
                for ((key, node) in settings.milestones) {
                    val location = "$path.milestones.$key"
                    val threshold = key.durationAt(location, positive = true)
                    require(threshold.clock == clock) { "$location must use the Countdown's $clock clock" }
                    require(threshold !in this) { "$location duplicates another Milestone" }
                    put(threshold, catalog.resolve(node, location))
                }
            },
            settings.onComplete?.let { catalog.resolve(it, "$path.onComplete") },
            settings.onCancel?.let { catalog.resolve(it, "$path.onCancel") },
        )
    }
}

internal class CountdownMessages(
    val milestones: Map<TitleManagerDuration, AnnouncementEntry>,
    val onComplete: AnnouncementEntry?,
    val onCancel: AnnouncementEntry?,
) {
    val thresholds = CountdownMilestones(milestones.keys)
}

@Serializable
class CountdownSettings(
    @TimeUnit("ticks or elapsed") val duration: String? = null,
    val deadline: String? = null,
    val startsAt: String? = null,
    val timezone: String? = null,
    val start: String? = null,
    val scope: String = "global",
    val onDisconnect: String? = null,
    val persistent: Boolean = false,
    val format: String = "mm:ss",
    val inactiveText: String = "",
    val completedText: String? = null,
    val milestones: Map<String, YamlNode> = emptyMap(),
    val onComplete: YamlNode? = null,
    val onCancel: YamlNode? = null,
) {
    fun resolve(path: String): CountdownDefinition {
        require((deadline == null) != (duration == null)) { "Supply exactly one of $path.duration or $path.deadline" }
        val timing = if (deadline == null) {
            require(timezone == null) { "$path.timezone requires a deadline" }
            require(startsAt == null) { "$path.startsAt requires a deadline" }
            val span = setting("$path.duration") { TitleManagerDuration.parse(requireNotNull(duration)) }
            require(span.quantity > 0) { "$path.duration must be positive" }
            CountdownTiming.Relative(span)
        } else {
            val zone = timezone?.let { setting("$path.timezone") { ZoneId.of(it) } }
            val end = setting("$path.deadline") { countdownInstant(deadline, zone) }
            val origin = startsAt?.let {
                setting("$path.startsAt") {
                    val time = countdownInstant(it, zone)
                    require(time < end) { "Use an origin before the deadline" }
                    Math.subtractExact(end, time)
                    time
                }
            }
            CountdownTiming.Absolute(end, origin)
        }
        val automatic = when (start) {
            null -> deadline != null
            "automatic" -> true
            "manual" -> false
            else -> throw IllegalArgumentException("$path.start must be automatic or manual")
        }
        val audience = when (scope) {
            "global" -> CountdownScope.GLOBAL
            "player" -> CountdownScope.PLAYER
            else -> throw IllegalArgumentException("$path.scope must be global or player")
        }
        require(onDisconnect == null || audience == CountdownScope.PLAYER) { "$path.onDisconnect requires player scope" }
        val disconnect = when (onDisconnect) {
            null, "continue" -> DisconnectPolicy.CONTINUE

            "pause" -> {
                require(deadline == null) { "$path.onDisconnect cannot pause an absolute Countdown" }
                DisconnectPolicy.PAUSE
            }

            "cancel" -> DisconnectPolicy.CANCEL

            else -> throw IllegalArgumentException("$path.onDisconnect must be continue, pause or cancel")
        }
        val formatter = when (format) {
            "compact" -> DurationFormatter.COMPACT
            "verbose" -> DurationFormatter.VERBOSE
            else -> setting("$path.format") { DurationFormatter.pattern(format) }
        }
        return CountdownDefinition(
            timing,
            automatic,
            audience,
            disconnect,
            persistent || deadline != null,
            formatter,
            inactiveText,
            completedText,
        )
    }

    private inline fun <T> setting(path: String, read: () -> T): T = try {
        read()
    } catch (error: RuntimeException) {
        throw IllegalArgumentException("$path: ${error.message}", error)
    }
}

internal fun countdownInstant(timestamp: String, zone: ZoneId?): Long {
    val parsed = DateTimeFormatter.ISO_DATE_TIME.parse(timestamp)
    val local = LocalDateTime.from(parsed)
    require(parsed.query(TemporalQueries.zoneId()) == null) { "Specify a named zone in timezone" }
    require(local.nano % 1_000_000 == 0) { "Use whole milliseconds" }
    val offset = parsed.query(TemporalQueries.offset())
    val valid = zone?.rules?.getValidOffsets(local)
    if (offset != null) {
        require(valid == null || offset in valid) { "Offset $offset conflicts with $zone at $local" }
        return local.toInstant(offset).toEpochMilli()
    }
    requireNotNull(valid) { "Supply an explicit offset or a named timezone" }
    require(valid.isNotEmpty()) { "$local does not exist in $zone" }
    require(valid.size == 1) { "$local is ambiguous in $zone. Supply an explicit offset" }
    return local.toInstant(valid.single()).toEpochMilli()
}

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
) {
    fun remainingText(reading: CountdownSnapshot): String = when (reading.state) {
        CountdownState.IDLE, CountdownState.CANCELLED -> inactiveText
        CountdownState.COMPLETED -> completedText ?: formatter.formatRemaining(reading.remaining)
        CountdownState.RUNNING, CountdownState.PAUSED -> formatter.formatRemaining(reading.remaining)
    }
}
