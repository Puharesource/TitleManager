package dev.tarkan.titlemanager.minecraft.authoring

import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel

enum class Stage { STRUCTURAL, SEMANTIC, PLATFORM, LIVE }

/** UNCHECKED means the host did not supply the evidence to decide this requirement. */
enum class Severity { ERROR, WARNING, UNCHECKED }

/** Branch on [code], never the display text. [context] identifies the affected setting or reference. */
class Diagnostic(
    val code: String,
    val stage: Stage,
    val severity: Severity,
    val location: SourceLocation,
    val context: String,
    val message: String,
    val correction: String?,
)

/** One shared decision for local tools and hosts with live evidence. */
fun requirement(
    stage: Stage,
    name: String,
    support: Support,
    location: SourceLocation,
): Diagnostic? {
    require(stage == Stage.PLATFORM || stage == Stage.LIVE)
    val prefix = if (stage == Stage.PLATFORM) "platform" else "provider"
    val (status, severity) = when (support.level) {
        SupportLevel.FULL -> return null
        SupportLevel.DEGRADED -> "degraded" to Severity.WARNING
        SupportLevel.UNKNOWN -> "unknown" to Severity.UNCHECKED
        SupportLevel.UNAVAILABLE -> "unavailable" to Severity.ERROR
    }
    return Diagnostic("$prefix.$status", stage, severity, location, name, support.reason, null)
}
