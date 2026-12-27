package dev.tarkan.titlemanager.minecraft.hud.title

import dev.tarkan.titlemanager.engine.text.RichText

/** Both lines of a Title, with nonnegative client timings in ticks. */
class Title(
    val text: RichText,
    val subtitle: RichText?,
    val fadeIn: Int,
    val stay: Int,
    val fadeOut: Int,
) {
    constructor(text: RichText) : this(text, null, 10, 70, 20)

    init {
        require(fadeIn >= 0 && stay >= 0 && fadeOut >= 0) { "Title timings cannot be negative." }
    }

    internal val duration = fadeIn.toLong() + stay + fadeOut
}

/** One timed presentation. The start tick is inclusive and the expiry tick exclusive. */
class ActiveTitle(val title: Title, val startedAt: Long) {
    fun at(tick: Long): Title? = title.takeIf { tick >= startedAt && tick - startedAt in 0 until title.duration }

    /** Opacity of both lines, from transparent (0) to opaque (1). */
    fun opacityAt(tick: Long): Double {
        if (at(tick) == null) return 0.0
        val elapsed = tick - startedAt
        val remaining = title.duration - elapsed
        return when {
            elapsed < title.fadeIn -> elapsed.toDouble() / title.fadeIn
            remaining < title.fadeOut -> remaining.toDouble() / title.fadeOut
            else -> 1.0
        }
    }
}
