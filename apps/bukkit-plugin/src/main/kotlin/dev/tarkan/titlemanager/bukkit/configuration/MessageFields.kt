package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.time.TitleManagerDuration
import dev.tarkan.titlemanager.time.Timing
import kotlinx.serialization.Serializable

/** Shared settings for a Welcome, an Announcement or a Countdown message. */
@Serializable
open class MessageFields(
    val title: String? = null,
    val subtitle: String? = null,
    val timings: MessageTimings? = null
) {
    internal fun resolve(path: String, base: DisplayMessage = DisplayMessage()): DisplayMessage =
        DisplayMessage(
            title ?: base.title,
            subtitle ?: base.subtitle,
            timings?.resolve("$path.timings", base.timings) ?: base.timings
        )
}

@Serializable
class MessageTimings(
    val fadeIn: String? = null,
    val stay: String? = null,
    val fadeOut: String? = null
) {
    internal fun resolve(path: String, base: TitleTimings) = TitleTimings(
        fadeIn?.phase("$path.fadeIn") ?: base.fadeIn,
        stay?.phase("$path.stay") ?: base.stay,
        fadeOut?.phase("$path.fadeOut") ?: base.fadeOut
    )

    private fun String.phase(path: String) = durationAt(path).also {
        require(it.quantity <= UInt.MAX_VALUE.toLong() / if (it.clock == TitleManagerDuration.Clock.TICKS) 50 else 1) {
            "$path exceeds the Title duration limit"
        }
    }
}

internal fun String.durationAt(path: String): TitleManagerDuration = try {
    TitleManagerDuration.parse(this)
} catch (error: IllegalArgumentException) {
    throw IllegalArgumentException("$path '$this': ${error.message}", error)
}

internal class DisplayMessage(
    val title: String? = null,
    val subtitle: String? = null,
    val timings: TitleTimings = TitleTimings()
)

internal class TitleTimings(
    val fadeIn: TitleManagerDuration = TitleManagerDuration.ticks(20),
    val stay: TitleManagerDuration = TitleManagerDuration.ticks(40),
    val fadeOut: TitleManagerDuration = TitleManagerDuration.ticks(20)
) {
    // The client advances Title phases at a nominal 20 ticks per second.
    fun clientTiming() = Timing(
        fadeIn.toElapsed(50).quantity.toUInt(),
        stay.toElapsed(50).quantity.toUInt(),
        fadeOut.toElapsed(50).quantity.toUInt()
    )
}
