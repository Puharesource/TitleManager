package dev.tarkan.titlemanager.animation.internal

import dev.tarkan.titlemanager.time.Timing

/** The existing gradient family uses literal milliseconds for its optional phase triple. */
class GradientArgument(source: String?, cycle: Boolean) {
    val timing: Timing?
    val name: String
    val separator: String
    val text: String

    init {
        val (duration, argument) = Timing.splitTimingsAndText(requireNotNull(source) { "No gradient found" })
        timing = duration
        if (cycle) {
            name = argument
            separator = ""
            text = ""
        } else {
            val match = requireNotNull(pattern.matchEntire(argument)) { "Invalid syntax for gradient" }
            name = match.groupValues[1]
            separator = match.groupValues[2]
            text = match.groupValues[3]
        }
    }

    private companion object {
        val pattern = Regex("""^\[(.+?)(?:;(.+))?\](.+)$""")
    }
}
