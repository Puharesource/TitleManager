package dev.tarkan.titlemanager.bukkit.context

import java.text.SimpleDateFormat
import java.time.Clock
import java.util.Calendar
import java.util.Date

/** Compare only the fields displayed by the configured pattern, even after a clock jump. */
internal class ServerTime(private val clock: Clock, private val format: SimpleDateFormat) {
    fun sameFormat(other: ServerTime) = format == other.format

    private val calendar = format.calendar.clone() as Calendar
    val mayContainPercent = '%' in format.toPattern()
    private val pattern = format.toPattern().replace(Regex("'[^']*'"), "")
    private val fields = buildSet {
        for (c in pattern) {
            when (c) {
                'S' -> add(Calendar.MILLISECOND)

                's' -> add(Calendar.SECOND)

                'm' -> add(Calendar.MINUTE)

                'H', 'k' -> add(Calendar.HOUR_OF_DAY)

                'h', 'K' -> add(Calendar.HOUR)

                'a' -> add(Calendar.AM_PM)

                'd' -> add(Calendar.DAY_OF_MONTH)

                'D' -> add(Calendar.DAY_OF_YEAR)

                'E', 'u' -> add(Calendar.DAY_OF_WEEK)

                'F' -> add(Calendar.DAY_OF_WEEK_IN_MONTH)

                'w' -> add(Calendar.WEEK_OF_YEAR)

                'W' -> add(Calendar.WEEK_OF_MONTH)

                'M', 'L' -> add(Calendar.MONTH)

                'y' -> add(Calendar.YEAR)

                'G' -> add(Calendar.ERA)

                'z', 'Z', 'X' -> {
                    add(Calendar.ZONE_OFFSET)
                    add(Calendar.DST_OFFSET)
                }
            }
        }
    }.toIntArray()
    private val weekYear = 'Y' in pattern
    private var previousWeekYear = 0
    private val previous = IntArray(fields.size)
    private var displayedAt: Long? = null

    /** Main thread only. Reuse the timestamp while its representation is current. */
    fun sample(): Long {
        val now = clock.millis()
        calendar.timeInMillis = now
        var changed = displayedAt == null
        for (i in fields.indices) {
            val value = calendar[fields[i]]
            if (value != previous[i]) {
                changed = true
                previous[i] = value
            }
        }
        if (weekYear) {
            val year = if (calendar.isWeekDateSupported) calendar.weekYear else calendar[Calendar.YEAR]
            if (previousWeekYear != year) {
                changed = true
                previousWeekYear = year
            }
        }
        if (changed) displayedAt = now
        return displayedAt!!
    }

    fun render(millis: Long = clock.millis()) = synchronized(format) { format.format(Date(millis)) }
}
