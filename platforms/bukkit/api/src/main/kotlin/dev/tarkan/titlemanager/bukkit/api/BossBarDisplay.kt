package dev.tarkan.titlemanager.bukkit.api

/** Resolved text uses section-sign formatting. Progress is a percentage from 0 to 100. */
data class BossBarDisplay @JvmOverloads constructor(
    val text: String,
    val progress: Double = 100.0,
    val color: BossBarColor = BossBarColor.WHITE,
    val style: BossBarStyle = BossBarStyle.SOLID,
    val darkenSky: Boolean = false,
    val playMusic: Boolean = false,
    val fog: Boolean = false,
) {
    init {
        require(progress in 0.0..100.0) { "Boss bar progress must be between 0 and 100" }
    }
}

/** Kotlin factory for named and omitted arguments across the installed plugin's relocated Kotlin runtime. */
fun bossBarDisplay(
    text: String,
    progress: Double = 100.0,
    color: BossBarColor = BossBarColor.WHITE,
    style: BossBarStyle = BossBarStyle.SOLID,
    darkenSky: Boolean = false,
    playMusic: Boolean = false,
    fog: Boolean = false,
) = BossBarDisplay(text, progress, color, style, darkenSky, playMusic, fog)

interface BossBarSession : TitleManagerSession {
    /** Applies changes in place. Closed sessions ignore updates. */
    fun update(display: BossBarDisplay)
}

enum class BossBarColor { PINK, BLUE, RED, GREEN, YELLOW, PURPLE, WHITE }
enum class BossBarStyle { SOLID, SEGMENTED_6, SEGMENTED_10, SEGMENTED_12, SEGMENTED_20 }
