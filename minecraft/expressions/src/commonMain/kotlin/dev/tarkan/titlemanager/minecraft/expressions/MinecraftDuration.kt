package dev.tarkan.titlemanager.minecraft.expressions

/** A Minecraft duration expression. Bare integers count server ticks. Elapsed units resolve to whole milliseconds. */
class MinecraftDuration private constructor(val clock: Clock, val quantity: Long) {
    enum class Clock { TICKS, ELAPSED }

    companion object {
        fun parse(input: String): MinecraftDuration = parseDuration(input)

        internal fun ticks(value: Long) = MinecraftDuration(Clock.TICKS, value)
        internal fun elapsed(value: Long) = MinecraftDuration(Clock.ELAPSED, value)
    }
}

private val component = Regex("""([0-9]+)(?:\.([0-9]+))?([a-zA-Z]*)\s*""")
private val elapsedUnits = mapOf(
    "w" to 604_800_000L,
    "d" to 86_400_000L,
    "h" to 3_600_000L,
    "m" to 60_000L,
    "s" to 1_000L,
    "ms" to 1L,
)

private fun parseDuration(input: String): MinecraftDuration {
    val text = input.trim()
    var index = 0
    var previousUnit: Long? = null
    var result = 0L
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
            return MinecraftDuration.ticks(count)
        }
        val elapsed = requireNotNull(elapsedUnits[unit]) { "Unknown unit '$suffix'. Use t, w, d, h, m, s or ms" }
        require(previousUnit == null || elapsed < previousUnit) { "Use each elapsed unit once in descending order: w, d, h, m, s, ms" }
        require(count <= (Long.MAX_VALUE - result) / elapsed) { "Duration exceeds the signed 64-bit range" }
        result += elapsed * count
        if (fraction.isNotEmpty()) {
            require(index == text.length) { "Use a fraction only on the final elapsed component" }
            val millis = fractionalMilliseconds(fraction, elapsed)
            require(result <= Long.MAX_VALUE - millis) { "Duration exceeds the signed 64-bit range" }
            result += millis
        }
        previousUnit = elapsed
    } while (index < text.length)
    return MinecraftDuration.elapsed(result)
}

private fun fractionalMilliseconds(fraction: String, unitMillis: Long): Long {
    // Multiply the fractional digits from right to left. Every digit after the decimal
    // point must be zero, and the carry stays smaller than one unit even for long inputs.
    var carry = 0L
    for (index in fraction.indices.reversed()) {
        val product = fraction[index].digitToInt() * unitMillis + carry
        require(product % 10 == 0L) { "Use a duration that gives whole milliseconds" }
        carry = product / 10
    }
    return carry
}
