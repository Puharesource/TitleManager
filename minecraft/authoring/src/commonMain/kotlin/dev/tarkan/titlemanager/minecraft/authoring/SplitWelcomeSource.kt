package dev.tarkan.titlemanager.minecraft.authoring

import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import dev.tarkan.titlemanager.time.TitleManagerDuration

private val splitFields = setOf("enabled", "delay", "delayMilliseconds", "title")
private val rootFields = setOf("firstJoin", "textFormat", "worlds", "extensions")

/** The older files have independent first-visit and world defaults, including an implicit Nether world. */
class SplitWelcomeSource(val source: SourceValue) {
    fun titles() = resolve(splitFields + setOf("subtitle", "fadeIn", "stay", "fadeOut"), ::SplitTitle)

    fun actionbars() = resolve(splitFields + "duration", ::SplitActionbar)

    private fun <T> resolve(keys: Set<String>, decode: (Map<String, SourceValue>) -> T): SplitWelcomes<T> {
        val fields = source.mapping(keys + rootFields)
        return SplitWelcomes(
            fields["textFormat"]?.optional()?.textMode(),
            decode(fields),
            decode(fields["firstJoin"]?.mapping(keys).orEmpty()),
            fields["worlds"]?.mapping()?.mapValues { decode(it.value.mapping(keys)) }
                ?: mapOf("nether-world" to decode(emptyMap())),
        )
    }
}

class SplitWelcomes<T> internal constructor(
    val textFormat: TextMode?,
    val main: T,
    val firstJoin: T,
    val worlds: Map<String, T>,
) {
    fun onJoin(world: String): T = worlds[world] ?: main
}

class SplitTitle internal constructor(fields: Map<String, SourceValue>) {
    val enabled = fields["enabled"]?.boolean() ?: true
    val delay = fields.durationSetting("delay", positive = false) { milliseconds("title") } ?: TitleManagerDuration.seconds(1)
    val delayMilliseconds get() = delay.toElapsed(50).quantity
    val title = fields["title"]?.text() ?: "Welcome to My Server"
    val subtitle = fields["subtitle"]?.text() ?: "Hope you enjoy your stay"
    val fadeIn = fields["fadeIn"]?.legacyTicks() ?: 20
    val stay = fields["stay"]?.legacyTicks() ?: 40
    val fadeOut = fields["fadeOut"]?.legacyTicks() ?: 20
}

class SplitActionbar internal constructor(fields: Map<String, SourceValue>) {
    val enabled = fields["enabled"]?.boolean() ?: true
    val delay = fields.durationSetting("delay", positive = false) { milliseconds("actionbar") } ?: TitleManagerDuration.seconds(1)
    val delayMilliseconds get() = delay.toElapsed(50).quantity
    val title = fields["title"]?.text() ?: "Welcome to My Server"
    val duration = fields["duration"]?.optional()?.duration()
    val durationSource = fields["duration"] as? SourceValue.Scalar
}

private fun SourceValue.milliseconds(part: String) = long().also {
    if (it < 0) fail("duration.invalid", "Welcome $part delay must not be negative", "Use milliseconds")
}

internal fun SourceValue.legacyTicks(name: String = "Title timing"): Int {
    if (this is SourceValue.Scalar && value.toIntOrNull() != null) {
        return integer().also {
            if (it < 0) fail("duration.invalid", "$name must not be negative", "Use a whole number of ticks")
        }
    }
    val phase = duration(positive = false)
    val milliseconds = phase.clock == TitleManagerDuration.Clock.ELAPSED
    val ticks = if (milliseconds) phase.quantity / 50 else phase.quantity
    if ((milliseconds && phase.quantity % 50 != 0L) || ticks > UInt.MAX_VALUE.toLong() / 50) {
        fail("duration.invalid", "$name must fit a whole number of client ticks", "Use 20t or 1s")
    }
    return ticks.toInt()
}
