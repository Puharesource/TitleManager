package dev.tarkan.titlemanager.bukkit.extensions

import org.bukkit.World

fun World.getFormattedTime(is24HourFormat: Boolean = false): String =
    formatWorldMinute(worldMinute(time), is24HourFormat)

internal fun worldMinute(ticks: Long): Int = (ticks * 60 / 1000).toInt()

internal fun formatWorldMinute(minute: Int, is24HourFormat: Boolean): String {
    val hour = minute / 60 + 6
    val hours = if (is24HourFormat) hour % 24 else (hour - 1) % 12 + 1
    val suffix = when {
        is24HourFormat -> ""
        // Retain the existing 12-hour placeholder's AM/PM boundaries.
        minute in (7 * 60) until (19 * 60) -> " PM"
        else -> " AM"
    }
    return String.format("%02d:%02d%s", hours, minute % 60, suffix)
}
