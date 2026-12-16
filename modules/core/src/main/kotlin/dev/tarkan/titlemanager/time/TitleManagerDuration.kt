package dev.tarkan.titlemanager.time

import kotlin.jvm.JvmStatic

/**
 * A duration on a single [clock]. Its [quantity] counts whole server ticks for [Clock.TICKS]
 * or whole milliseconds for [Clock.ELAPSED]. Even at zero, the two clocks are distinct.
 *
 * Build elapsed durations from milliseconds, seconds, minutes, hours, 24-hour days or seven-day weeks.
 * For example, `(TitleManagerDuration.hours(1) + TitleManagerDuration.minutes(30)) / 2` is 45 minutes.
 * A duration of 20 ticks may take longer than one second when the server slows down.
 *
 * Arithmetic and ordering require the same clock. Multipliers must be nonnegative and divisors
 * must be positive. Factories and operators throw [IllegalArgumentException] for invalid inputs,
 * mixed clocks, or results outside the whole numbers from zero through [Long.MAX_VALUE].
 */
@ConsistentCopyVisibility
data class TitleManagerDuration private constructor(val clock: Clock, val quantity: Long) :
    Comparable<TitleManagerDuration> {
    enum class Clock { TICKS, ELAPSED }

    init {
        require(quantity >= 0) { "Duration must be nonnegative" }
    }

    private fun requireSameClock(other: TitleManagerDuration) {
        require(clock == other.clock) { "Use two tick durations or two elapsed durations" }
    }

    operator fun plus(other: TitleManagerDuration): TitleManagerDuration {
        requireSameClock(other)
        require(quantity <= Long.MAX_VALUE - other.quantity) { "Duration exceeds the signed 64-bit range" }
        return copy(quantity = quantity + other.quantity)
    }

    operator fun minus(other: TitleManagerDuration): TitleManagerDuration {
        requireSameClock(other)
        return copy(quantity = quantity - other.quantity)
    }

    override fun compareTo(other: TitleManagerDuration): Int {
        requireSameClock(other)
        return quantity.compareTo(other.quantity)
    }

    operator fun times(factor: Long): TitleManagerDuration = copy(quantity = checkedProduct(quantity, factor))

    operator fun div(divisor: Long): TitleManagerDuration {
        require(divisor > 0) { "Duration divisor must be positive" }
        require(quantity % divisor == 0L) { "Division must yield whole server ticks or milliseconds" }
        return copy(quantity = quantity / divisor)
    }

    /**
     * Convert ticks using a caller-chosen, positive [millisecondsPerTick]. Elapsed values pass through.
     * For example, 20 ticks take 1 second at 50 ms per tick or 2 seconds at 100 ms per tick.
     * This is a fixed conversion, independent of the current server speed.
     */
    fun toElapsed(millisecondsPerTick: Long): TitleManagerDuration {
        require(millisecondsPerTick > 0) { "Milliseconds per tick must be positive" }
        return if (clock == Clock.TICKS) milliseconds(checkedProduct(quantity, millisecondsPerTick)) else this
    }

    companion object {
        /**
         * Reads a whole tick count (`20` or `20t`) or an elapsed duration (`1h30m` or `1m0.25s`).
         * Use each elapsed unit at most once in descending order (w, d, h, m, s, ms).
         * Units ignore case and components can be separated by whitespace. Only the last
         * elapsed component may have a fraction, which must resolve to whole milliseconds.
         * Both clocks allow zero. Consumers can require a positive [quantity] where needed.
         *
         * @throws IllegalArgumentException for invalid syntax, inexact values or overflow.
         */
        @JvmStatic
        fun parse(input: String): TitleManagerDuration = parseDuration(input)

        @JvmStatic
        fun ticks(value: Long) = TitleManagerDuration(Clock.TICKS, value)

        @JvmStatic
        fun milliseconds(value: Long) = TitleManagerDuration(Clock.ELAPSED, value)

        @JvmStatic
        fun seconds(value: Long) = elapsed(value, 1_000)

        @JvmStatic
        fun minutes(value: Long) = elapsed(value, 60_000)

        @JvmStatic
        fun hours(value: Long) = elapsed(value, 3_600_000)

        @JvmStatic
        fun days(value: Long) = elapsed(value, 86_400_000)

        @JvmStatic
        fun weeks(value: Long) = elapsed(value, 604_800_000)

        private fun elapsed(value: Long, unitMillis: Long) = milliseconds(checkedProduct(value, unitMillis))

        private fun checkedProduct(value: Long, factor: Long): Long {
            require(value >= 0 && factor >= 0) { "Duration and multiplier must be nonnegative" }
            require(factor == 0L || value <= Long.MAX_VALUE / factor) { "Duration exceeds the signed 64-bit range" }
            return value * factor
        }
    }
}
