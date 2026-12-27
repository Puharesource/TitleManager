package dev.tarkan.titlemanager.engine.animation

/** Immutable elapsed deadlines for a host's frames. A single index may serve many independent runs. */
class FrameTimes(durationsMillis: LongArray) {
    private val ends = LongArray(durationsMillis.size)
    val periodMillis: Long

    init {
        require(ends.isNotEmpty()) { "An animation needs at least one frame." }
        var end = 0L
        durationsMillis.forEachIndexed { index, duration ->
            require(duration in 0..Long.MAX_VALUE - end) { "Invalid duration for frame $index." }
            end += duration
            ends[index] = end
        }
        periodMillis = end
    }

    /** At coincident starts use the last frame. A completed pass holds its final value. */
    fun indexAt(elapsedMillis: Long, loop: Boolean): Int {
        require(elapsedMillis >= 0)
        val offset = offset(elapsedMillis, loop)
        var low = 0
        var high = ends.lastIndex
        while (low < high) {
            val middle = low + (high - low) / 2
            if (ends[middle] <= offset) low = middle + 1 else high = middle
        }
        return low
    }

    /** Time to the end of the current frame. No wake is needed for an indefinite final hold. */
    fun remainingMillis(elapsedMillis: Long, loop: Boolean): Long? {
        val index = indexAt(elapsedMillis, loop)
        if (periodMillis == 0L || (!loop && index == ends.lastIndex)) return null
        return ends[index] - offset(elapsedMillis, loop)
    }

    private fun offset(elapsed: Long, loop: Boolean) = if (loop && periodMillis > 0) elapsed % periodMillis else elapsed
}
