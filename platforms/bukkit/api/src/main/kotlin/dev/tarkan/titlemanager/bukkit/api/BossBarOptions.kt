package dev.tarkan.titlemanager.bukkit.api

import dev.tarkan.titlemanager.time.TitleManagerDuration

/**
 * Programmatic Boss bar. Text uses the configured Boss bar format and placeholders.
 * Omit [duration] to stay active until closed. [progress] is a percentage.
 */
data class BossBarOptions @JvmOverloads constructor(
    val text: String,
    val duration: TitleManagerDuration? = null,
    val progress: Double = 100.0,
    val color: BossBarColor = BossBarColor.WHITE,
    val style: BossBarStyle = BossBarStyle.SOLID,
    val darkenSky: Boolean = false,
    val playMusic: Boolean = false,
    val fog: Boolean = false,
    val mandatory: Boolean = false,
    val order: Int = 0,
) {
    init {
        require(duration == null || duration.quantity > 0) { "Use a positive Boss bar duration" }
        require(progress in 0.0..100.0) { "Boss bar progress must be between 0 and 100" }
    }
}

/** Kotlin factory for installed plugins. Named and omitted arguments work across the plugin's relocated Kotlin runtime. */
fun bossBar(
    text: String,
    duration: TitleManagerDuration? = null,
    progress: Double = 100.0,
    color: BossBarColor = BossBarColor.WHITE,
    style: BossBarStyle = BossBarStyle.SOLID,
    darkenSky: Boolean = false,
    playMusic: Boolean = false,
    fog: Boolean = false,
    mandatory: Boolean = false,
    order: Int = 0,
): BossBarOptions = BossBarOptions(text, duration, progress, color, style, darkenSky, playMusic, fog, mandatory, order)
