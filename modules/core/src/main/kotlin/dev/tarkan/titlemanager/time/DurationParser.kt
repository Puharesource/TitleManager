package dev.tarkan.titlemanager.time

private val component = Regex("""([0-9]+)(?:\.([0-9]+))?([a-zA-Z]*)\s*""")
private val elapsedUnits = mapOf(
    "w" to TitleManagerDuration.weeks(1),
    "d" to TitleManagerDuration.days(1),
    "h" to TitleManagerDuration.hours(1),
    "m" to TitleManagerDuration.minutes(1),
    "s" to TitleManagerDuration.seconds(1),
    "ms" to TitleManagerDuration.milliseconds(1),
)

internal fun parseDuration(input: String): TitleManagerDuration {
    val text = input.trim()
    var index = 0
    var previousUnit: TitleManagerDuration? = null
    var result = TitleManagerDuration.milliseconds(0)
    do {
        require(text.getOrNull(index) != '-') { "Use nonnegative durations" }
        val match = requireNotNull(component.matchAt(text, index)) { "Use a duration such as 20t or 1h30m" }
        val (digits, fraction, suffix) = match.destructured
        val count = requireNotNull(digits.toLongOrNull()) { "Duration exceeds the signed 64-bit range" }
        val unit = suffix.lowercase()
        index = match.range.last + 1
        val single = previousUnit == null && index == text.length
        require(single || unit.isNotEmpty()) { "Give each component a unit, as in 20t or 1h30m" }
        if (unit == "t" || unit.isEmpty()) {
            require(single) { "Use a single count of ticks or elapsed units, such as 20t or 1h30m" }
            require(fraction.isEmpty()) { "Use whole ticks, such as 20t, or specify an elapsed unit, such as 1.5s" }
            return TitleManagerDuration.ticks(count)
        }
        val elapsed = requireNotNull(elapsedUnits[unit]) { "Unknown unit '$suffix'. Use t, w, d, h, m, s or ms" }
        require(previousUnit == null || elapsed < previousUnit) { "Use each elapsed unit once in descending order: w, d, h, m, s, ms" }
        result += elapsed * count
        if (fraction.isNotEmpty()) {
            require(index == text.length) { "Use a fraction only on the final elapsed component" }
            result += fractionalMilliseconds(fraction, elapsed.quantity)
        }
        previousUnit = elapsed
    } while (index < text.length)
    return result
}

private fun fractionalMilliseconds(fraction: String, unitMillis: Long): TitleManagerDuration {
    // Multiply the fractional digits from right to left. Every digit after the decimal
    // point must be zero, and the carry stays smaller than one unit even for long inputs.
    var carry = 0L
    for (index in fraction.indices.reversed()) {
        val product = fraction[index].digitToInt() * unitMillis + carry
        require(product % 10 == 0L) { "Use a duration that gives whole milliseconds" }
        carry = product / 10
    }
    return TitleManagerDuration.milliseconds(carry)
}
