package dev.tarkan.titlemanager.bukkit.animation

import dev.tarkan.titlemanager.animation.AnimationTimeline
import dev.tarkan.titlemanager.animation.TimelineAnimation
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.time.TimedItem
import dev.tarkan.titlemanager.time.Timing
import dev.tarkan.titlemanager.time.TitleManagerDuration
import net.kyori.adventure.text.Component

/** Only a sampling display owns a previous value. The parsed template is shared across players. */
internal class LiveNumberAnimation(
    private val once: CharacterAnimation,
    private val timing: Timing,
    private val resolve: (PlayerContext) -> Int?,
    private val interval: TitleManagerDuration,
    private val boundId: String?,
    private val data: String?,
    private val suffix: String,
    private val frames: (List<Component>, Int?) -> List<TimedItem<() -> HudFrame>>,
) : TimelineAnimation<PlayerContext, HudFrame> by once {
    override val refreshWhileVisible = true

    private fun refreshClock(context: PlayerContext, now: Long) =
        if (interval.clock == TitleManagerDuration.Clock.TICKS) context.player.ticksLived.toLong() else now

    override fun singleIterationRenderers(context: PlayerContext, loop: Boolean): List<TimedItem<() -> HudFrame>> {
        if (!loop) return once.singleIterationRenderers(context, false)
        var previous: Int? = null
        var checkAt = Long.MIN_VALUE
        var start = 0L
        var track: AnimationTimeline<() -> HudFrame>? = null
        var shown: (() -> HudFrame)? = null
        var current = HudFrame(Component.text("—"))
        fun sample(): HudFrame {
            val now = context.elapsedMilliseconds()
            val bound = boundId?.let { context.currentInput(it, data) }
            val clock = refreshClock(context, now)
            if (bound != null || clock >= checkAt) {
                val value = if (bound != null) bound.trim().toIntOrNull() else resolve(context)
                checkAt = clock + interval.quantity
                if (previous != value) {
                    if (value == null) {
                        current = HudFrame(Component.text("—"))
                        track = null
                    } else {
                        val input = Component.text("$value$suffix").characters()
                        val next = frames(input, previous ?: value)
                        track = AnimationTimeline.fromTimedItems(next)
                        start = if (previous == null) now - (track?.totalMilliseconds ?: 0L) else now
                    }
                    previous = value
                }
            }
            val frame = track?.latestFrameAtOrBefore(now - start)?.item
            if (frame != null && frame !== shown) {
                shown = frame
                current = frame()
            }
            return current
        }
        return listOf(TimedItem(timing, ::sample))
    }
}
