package dev.tarkan.titlemanager.minecraft.authoring

import dev.tarkan.titlemanager.time.TitleManagerDuration

class WorldBossBarConfiguration(
    val enabled: Boolean? = null,
    val order: Int? = null,
    val mandatory: Boolean? = null,
    val text: String? = null,
    val color: String? = null,
    val style: String? = null,
    val progress: BossBarProgress? = null,
    val effects: WorldBossBarEffects? = null,
) {
    internal fun resolve(base: BossBarDefinition) = base.copy(
        enabled = enabled ?: base.enabled,
        order = order ?: base.order,
        mandatory = mandatory ?: base.mandatory,
        text = text ?: base.text,
        color = color ?: base.color,
        style = style ?: base.style,
        progress = progress ?: base.progress,
        effects = BossBarEffects(
            effects?.darkenSky ?: base.effects.darkenSky,
            effects?.playMusic ?: base.effects.playMusic,
            effects?.fog ?: base.effects.fog,
        ),
    )
}

class WorldBossBarEffects(
    val darkenSky: Boolean? = null,
    val playMusic: Boolean? = null,
    val fog: Boolean? = null,
)

class BossBarProgress(
    val value: String? = null,
    val current: String? = null,
    val max: String? = null,
    val countdown: String? = null,
    val follow: Boolean = false,
    val inverted: Boolean = false,
    val transition: TitleManagerDuration? = null,
)

enum class BossBarType { PERSISTENT, TIMED, CONTROLLED }

data class BossBarDefinition(
    val enabled: Boolean = true,
    val type: BossBarType = BossBarType.PERSISTENT,
    val duration: TitleManagerDuration? = null,
    val order: Int = 0,
    val mandatory: Boolean = false,
    val text: String,
    val color: String = "white",
    val style: String = "solid",
    val progress: BossBarProgress? = null,
    val effects: BossBarEffects = BossBarEffects(),
    val worlds: Map<String, WorldBossBarConfiguration> = emptyMap(),
) {
    fun inWorld(name: String): BossBarDefinition = worlds[name]?.resolve(this) ?: this

    val enabledAnywhere get() = enabled || worlds.values.any { it.enabled == true }
}

class BossBarEffects(
    val darkenSky: Boolean = false,
    val playMusic: Boolean = false,
    val fog: Boolean = false,
)

private val colors = setOf("pink", "blue", "red", "green", "yellow", "purple", "white")
private val styles = setOf("solid", "segmented-6", "segmented-10", "segmented-12", "segmented-20")

private fun String.dynamic() = "%{" in this || "${'$'}{" in this

internal val BossBarDefinition.followedCountdown get() = progress?.takeIf { it.follow }?.countdown

fun BossBarDefinition.validate(path: String) = checkSettings { field, message -> throw IllegalArgumentException("$path.$field $message") }

internal fun BossBarDefinition.checkSettings(invalid: (String, String) -> Nothing) {
    if (text.isBlank()) invalid("text", "must not be blank")
    if ((type == BossBarType.TIMED) != (duration != null) || duration?.quantity == 0L) {
        invalid("duration", "is required for timed bars and must be omitted for other types")
    }
    if (!color.dynamic() && color.lowercase() !in colors) invalid("color", "must be one of ${colors.joinToString()}")
    if (!style.dynamic() && style.lowercase().replace('_', '-') !in styles) invalid("style", "must be one of ${styles.joinToString()}")
    progress?.check(type, invalid)
}

private fun BossBarProgress.check(type: BossBarType, invalid: (String, String) -> Nothing) {
    if (follow && (countdown == null || type != BossBarType.CONTROLLED)) invalid("progress.follow", "requires a Countdown and a controlled bar without a duration")
    if (countdown != null) {
        if (!validCountdownId(countdown)) invalid("progress.countdown", "requires a Countdown identifier")
        if (value != null || current != null || max != null) invalid("progress.countdown", "cannot be combined with value, current or max")
    } else if (value != null) {
        checkValue(value, type, invalid)
    } else {
        checkRatio(invalid)
    }
}

private fun BossBarProgress.checkValue(value: String, type: BossBarType, invalid: (String, String) -> Nothing) {
    if (current != null || max != null) invalid("progress", "uses either value or current and max")
    when (value) {
        "remaining", "elapsed" -> if (type != BossBarType.TIMED) invalid("progress", "requires a timed bar for $value")
        else -> if (!value.dynamic() && value.toDoubleOrNull()?.let { it in 0.0..100.0 } != true) invalid("progress", "must be between 0 and 100")
    }
}

private fun BossBarProgress.checkRatio(invalid: (String, String) -> Nothing) {
    if (current == null || max == null) invalid("progress", "requires current and max")
    if (!current.dynamic() && current.toDoubleOrNull()?.isFinite() != true) invalid("progress.current", "must be a number")
    if (!max.dynamic() && max.toDoubleOrNull()?.let { it.isFinite() && it > 0 } != true) invalid("progress.max", "must be a positive number")
}
