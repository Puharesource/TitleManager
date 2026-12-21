package dev.tarkan.titlemanager.time

import kotlin.jvm.JvmField
import kotlin.jvm.JvmOverloads
import kotlin.jvm.JvmStatic

/**
 * Reusable player-facing text for either clock. Tick displays assume 20 TPS, even under lag.
 * [formatRemaining] rounds up and [formatElapsed] rounds down unless the caller overrides [Rounding].
 * Neither operation changes the duration or the clock used to schedule it.
 */
class DurationFormatter private constructor(private val render: (TitleManagerDuration, Rounding) -> String) {
    enum class Rounding { UP, DOWN }

    @JvmOverloads
    fun formatElapsed(duration: TitleManagerDuration, rounding: Rounding = Rounding.DOWN) = render(duration, rounding)

    @JvmOverloads
    fun formatRemaining(duration: TitleManagerDuration, rounding: Rounding = Rounding.UP) = render(duration, rounding)

    enum class Unit(internal val symbol: Char, internal val seconds: Long, internal val suffix: String) {
        WEEK('w', 604_800, "w"),
        DAY('d', 86_400, "d"),
        HOUR('H', 3_600, "h"),
        MINUTE('m', 60, "m"),
        SECOND('s', 1, "s"),
        MILLISECOND('S', 0, "ms"),
    }

    data class Label(val singular: String, val plural: String)

    private class Part(val text: String, val unit: Unit?)

    companion object {
        @JvmField val CLOCK = pattern("HH:mm:ss")

        @JvmField val SHORT_CLOCK = pattern("H:mm:ss")

        @JvmField val SECONDS = pattern("s")

        @JvmField val COMPACT = automatic(Unit.entries.size)

        @JvmField val VERBOSE = verbose()

        @JvmField val RAW_TICKS = DurationFormatter { duration, _ ->
            require(duration.clock == TitleManagerDuration.Clock.TICKS) { "Use a tick duration for raw ticks" }
            "${duration.quantity}t"
        }

        private fun TitleManagerDuration.millisecondPart(): Long = if (clock == TitleManagerDuration.Clock.TICKS) quantity % 20 * 50 else quantity % 1000

        private fun TitleManagerDuration.roundedSeconds(precision: Unit, rounding: Rounding): Long {
            // Divide before scaling so even Long.MAX_VALUE ticks can be displayed.
            val perSecond = if (clock == TitleManagerDuration.Clock.TICKS) 20 else 1000
            if (precision == Unit.MILLISECOND) return quantity / perSecond
            val divisor = precision.seconds * perSecond
            val extra = if (rounding == Rounding.UP && quantity % divisor != 0L) 1 else 0
            return (quantity / divisor + extra) * precision.seconds
        }

        /** Round at [precision], then show up to [maxComponents] nonzero units, largest first. */
        @JvmStatic
        @JvmOverloads
        fun automatic(maxComponents: Int = 2, precision: Unit = Unit.SECOND): DurationFormatter = components(maxComponents, precision, null)

        /** Use the supplied [labels] for one and many. Missing units keep their English names. */
        @JvmStatic
        @JvmOverloads
        fun verbose(
            labels: Map<Unit, Label> = emptyMap(),
            maxComponents: Int = Unit.entries.size,
            precision: Unit = Unit.SECOND,
        ): DurationFormatter {
            val names = Unit.entries.associateWith { unit ->
                val name = unit.name.lowercase()
                labels[unit] ?: Label(name, name + "s")
            }
            return components(maxComponents, precision, names)
        }

        private fun components(maxComponents: Int, precision: Unit, names: Map<Unit, Label>?): DurationFormatter {
            require(maxComponents > 0) { "Show at least one duration component" }
            return DurationFormatter { duration, rounding ->
                var seconds = duration.roundedSeconds(precision, rounding)
                buildString {
                    var shown = 0
                    for (unit in Unit.entries) {
                        val count = if (unit == Unit.MILLISECOND) duration.millisecondPart() else seconds / unit.seconds
                        if (unit != Unit.MILLISECOND) seconds %= unit.seconds
                        if (count > 0 || (unit == precision && shown == 0)) {
                            if (shown > 0) append(if (names == null) " " else ", ")
                            append(count)
                            val label = names?.get(unit)
                            if (label == null) {
                                append(unit.suffix)
                            } else {
                                append(' ').append(if (count == 1L) label.singular else label.plural)
                            }
                            shown++
                        }
                        if (shown == maxComponents || unit == precision) break
                    }
                }
            }
        }

        /**
         * Compile a pattern once. Use w, d, H, m, s and S for weeks through milliseconds.
         * Repeat a symbol to pad with zeros. Quote literal letters with single quotes and double
         * a quote to display it. The smallest unit sets precision. For example, `mm:ss` formats
         * 1 hour, 5 minutes and 9 seconds as `65:09`.
         */
        @JvmStatic
        fun pattern(pattern: String): DurationFormatter {
            val parts = parsePattern(pattern)
            val units = parts.mapNotNull { it.unit }.distinct().sorted()
            require(units.isNotEmpty()) { "Include a duration unit such as H, m or s" }
            return DurationFormatter { duration, rounding ->
                val seconds = duration.roundedSeconds(units.last(), rounding)
                buildString {
                    for (part in parts) {
                        val unit = part.unit
                        if (unit == null) {
                            append(part.text)
                        } else {
                            val larger = units.getOrNull(units.indexOf(unit) - 1)
                            val remainder = if (larger == null) seconds else seconds % larger.seconds
                            val digits = if (unit == Unit.MILLISECOND) {
                                // Total nominal milliseconds may exceed Long.MAX_VALUE for a tick duration.
                                val tail = duration.millisecondPart().toString()
                                if (remainder == 0L) tail else remainder.toString() + tail.padStart(3, '0')
                            } else {
                                (remainder / unit.seconds).toString()
                            }
                            append(digits.padStart(part.text.length, '0'))
                        }
                    }
                }
            }
        }

        private fun parsePattern(pattern: String): List<Part> = buildList {
            var quoted = false
            var start = 0
            while (start < pattern.length) {
                val symbol = pattern[start++]
                if (symbol == '\'') {
                    if (pattern.getOrNull(start) == '\'') {
                        add(Part("'", null))
                        start++
                    } else {
                        quoted = !quoted
                    }
                } else {
                    val unit = if (quoted) null else Unit.entries.find { it.symbol == symbol }
                    require(quoted || unit != null || !symbol.isLetter()) {
                        "Unknown duration unit '$symbol'. Enclose literal text in single quotes"
                    }
                    val from = start - 1
                    while (pattern.getOrNull(start) == symbol) start++
                    add(Part(pattern.substring(from, start), unit))
                }
            }
            require(!quoted) { "Close the single quote in the duration pattern" }
        }
    }
}
