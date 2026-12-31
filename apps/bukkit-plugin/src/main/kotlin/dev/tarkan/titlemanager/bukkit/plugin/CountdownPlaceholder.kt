package dev.tarkan.titlemanager.bukkit.plugin

import dev.tarkan.titlemanager.bukkit.configuration.validCountdownId
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.parser.placeholder.variable.StringDataVariablePlaceholder
import dev.tarkan.titlemanager.time.CountdownState
import dev.tarkan.titlemanager.time.DurationFormatter
import java.math.BigDecimal
import java.math.RoundingMode

private val defaultClock = DurationFormatter.pattern("mm:ss")

internal class CountdownPlaceholder(data: String) : StringDataVariablePlaceholder<PlayerContext>("countdown") {
    override val refreshWhileVisible = true
    val name = data.substringBefore(':').also {
        require(validCountdownId(it)) { "Use %{countdown:name} with a Countdown identifier." }
    }
    private val field = data.substringAfter(':', "remaining")
    private val pattern = when (field) {
        "remaining", "elapsed", "seconds", "percentage", "state" -> null
        "compact" -> DurationFormatter.COMPACT
        "verbose" -> DurationFormatter.VERBOSE
        else -> DurationFormatter.pattern(field)
    }

    override fun processReplace(data: String?, context: PlayerContext) = value(context).display

    fun value(context: PlayerContext): PlaceholderValue {
        val service = context.countdowns
        val reading = service?.snapshot(name, context.player.uniqueId)
        val state = reading?.state ?: CountdownState.IDLE
        if (field == "state") return PlaceholderValue(state.name.lowercase())
        val definition = context.countdownDefinition(name)
        val formatter = pattern ?: definition?.formatter ?: defaultClock
        if (reading == null || !reading.active) {
            if (field == "seconds" || field == "percentage") return PlaceholderValue("0", BigDecimal.ZERO)
            if (reading == null || state != CountdownState.COMPLETED) {
                return PlaceholderValue(definition?.inactiveText.orEmpty(), configuredText = true)
            }
            definition?.completedText?.let { return PlaceholderValue(it, configuredText = true) }
            return PlaceholderValue(formatter.formatRemaining(reading.remaining))
        }
        return when (field) {
            "seconds" -> DurationFormatter.SECONDS.formatRemaining(reading.remaining).let { PlaceholderValue(it, it.toBigDecimal()) }

            "percentage" -> {
                val percent = reading.progress.toBigDecimal().movePointRight(2)
                PlaceholderValue(percent.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(), percent)
            }

            "elapsed" -> PlaceholderValue(formatter.formatElapsed(reading.elapsed))

            else -> PlaceholderValue(formatter.formatRemaining(reading.remaining))
        }
    }
}
