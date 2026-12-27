import dev.tarkan.titlemanager.time.DurationFormatter
import dev.tarkan.titlemanager.time.TitleManagerDuration

fun main() {
    val ticks = TitleManagerDuration.parse("40")
    val seconds = TitleManagerDuration.parse("2s")
    check(ticks != seconds)
    check(DurationFormatter.COMPACT.formatRemaining(ticks) == "2s")
    check(DurationFormatter.COMPACT.formatRemaining(seconds) == "2s")
}
