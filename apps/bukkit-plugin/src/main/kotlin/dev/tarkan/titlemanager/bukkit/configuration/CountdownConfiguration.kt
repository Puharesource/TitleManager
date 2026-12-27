package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.minecraft.authoring.CountdownSource
import dev.tarkan.titlemanager.minecraft.authoring.SourceException
import dev.tarkan.titlemanager.minecraft.authoring.SourceValue
import dev.tarkan.titlemanager.time.CountdownMilestones
import dev.tarkan.titlemanager.time.TitleManagerDuration
import java.time.DateTimeException
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalQueries

typealias CountdownScope = dev.tarkan.titlemanager.minecraft.authoring.CountdownScope

internal fun validCountdownId(id: String) = dev.tarkan.titlemanager.minecraft.authoring.validCountdownId(id)

class CountdownConfiguration internal constructor(source: CountdownSource) {
    val textFormat = source.textFormat?.let { TextFormat.valueOf(it.name) }
    internal val design = source.resolve { timestamp, zone ->
        val id = try {
            zone?.value?.let(ZoneId::of)
        } catch (failure: DateTimeException) {
            throw SourceException(checkNotNull(zone).location, failure.message.orEmpty(), failure)
        }
        countdownInstant(timestamp, id)
    }
    val retention = design.retention
    val definitions = design.definitions

    internal fun resolveMessages(catalog: AnnouncementCatalog) = definitions.mapValues { (_, settings) ->
        fun resolve(input: SourceValue) = catalog.resolve(input)
        CountdownMessages(
            settings.milestones.mapValues { resolve(it.value) },
            settings.onComplete?.let(::resolve),
            settings.onCancel?.let(::resolve),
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
