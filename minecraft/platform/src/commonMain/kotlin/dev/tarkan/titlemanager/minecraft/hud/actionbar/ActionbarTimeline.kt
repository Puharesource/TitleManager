package dev.tarkan.titlemanager.minecraft.hud.actionbar

/**
 * One Actionbar starting at its first due frame. Supply elapsed milliseconds from that point.
 * A new native frame extends the foreground. Refreshing or resuming only restarts the client's fade.
 */
class ActionbarTimeline {
    private var lastFrame = 0L
    private var lastDelivery = -1L

    /** For a native animation, supply the last scheduled frame start even while output is suspended. */
    fun nativeFrame(elapsedMillis: Long) {
        require(elapsedMillis >= 0)
        lastFrame = elapsedMillis
    }

    /** Milliseconds of foreground ownership left, including the final three-second fade. */
    fun nativeRemaining(elapsedMillis: Long): Long {
        require(elapsedMillis >= 0)
        val untilFrame = lastFrame - elapsedMillis
        if (untilFrame > Long.MAX_VALUE - VISIBLE_MILLIS) return Long.MAX_VALUE
        return (untilFrame + VISIBLE_MILLIS).coerceAtLeast(0)
    }

    /** Record a successful write, including a refresh with unchanged bytes. */
    fun delivered(elapsedMillis: Long) {
        require(elapsedMillis >= 0)
        lastDelivery = elapsedMillis
    }

    /** Does a timed or persistent display need a keepalive even when its text is unchanged? */
    fun refreshDue(elapsedMillis: Long): Boolean = lastDelivery < 0 || elapsedMillis - lastDelivery >= 1000

    /** The last write can still be visible after a logical deadline. */
    fun visible(elapsedMillis: Long): Boolean = lastDelivery >= 0 && elapsedMillis - lastDelivery in 0 until VISIBLE_MILLIS

    private companion object {
        const val VISIBLE_MILLIS = 3000L
    }
}
