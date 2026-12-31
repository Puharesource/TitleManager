package dev.tarkan.titlemanager.bukkit.integration

import dev.tarkan.titlemanager.engine.placeholder.Literal
import dev.tarkan.titlemanager.parser.IntermediaryParsedAnimationLine
import dev.tarkan.titlemanager.parser.animation.AnimationParser

// Legacy animations concatenate strings before resolving raw requests and & codes.
// Restore data only after both passes. Section-sign styles are already formatted.
private const val ESCAPE = '\uFDD0'
private val escaped = Regex("$ESCAPE[${ESCAPE}pa]")

internal fun String.legacyInsertion(): String {
    if ('%' !in this && '&' !in this && ESCAPE !in this) return this
    return replace("$ESCAPE", "$ESCAPE$ESCAPE").replace("%", "${ESCAPE}p").replace("&", "${ESCAPE}a")
}

internal fun String.restoreInsertions(): String {
    if (ESCAPE !in this) return this
    return escaped.replace(this) {
        when (it.value.last()) {
            'p' -> "%"
            'a' -> "&"
            else -> "$ESCAPE"
        }
    }
}

// Mark incomplete delimiters once, while the parser still knows the author's literal boundaries.
// This keeps %hud_%{nick}% and &%{nick} from forming a request or colour code after substitution.
private val delimiters = Regex(ExternalRefresh.token.pattern + "|%|&(?=%|$)|$ESCAPE")

internal fun String.legacySource(): String {
    if ('%' !in this && !endsWith('&') && ESCAPE !in this) return this
    return delimiters.replace(this) { if (it.value.length == 1) it.value.legacyInsertion() else it.value }
}

internal fun <C> AnimationParser<C>.legacyAnimation(line: IntermediaryParsedAnimationLine) = if ('%' !in line.text && '&' !in line.text && ESCAPE !in line.text) {
    parseAnimation(line)
} else {
    compile(line.parse().map { if (it is Literal) Literal(it.text.legacySource()) else it }, line.timing)
}
