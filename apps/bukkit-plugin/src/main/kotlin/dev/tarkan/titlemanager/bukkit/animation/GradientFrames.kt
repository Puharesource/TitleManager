package dev.tarkan.titlemanager.bukkit.animation

import dev.tarkan.titlemanager.animation.PlaybackClock
import dev.tarkan.titlemanager.time.TimedItem
import dev.tarkan.titlemanager.time.Timing
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow

// Large gradients must stay lazy. Seek by their uniform frame spacing
// without constructing the text of any skipped offsets.
internal fun playColors(
    context: Any?,
    repeat: Boolean,
    size: Int,
    timing: Timing?,
    frame: (Int) -> String,
) = flow {
    val step = timing?.totalMilliseconds?.toLong() ?: 50L
    val clock = context as? PlaybackClock
    val start = clock?.elapsedMilliseconds() ?: 0L
    var index = 0L
    while (repeat || index < size) {
        emit(TimedItem(Timing.createStatic(50u), frame((index % size).toInt())))
        if (clock == null || step == 0L) {
            delay(step)
            index++
        } else {
            delay((index + 1) * step - (clock.elapsedMilliseconds() - start))
            index = (clock.elapsedMilliseconds() - start) / step
        }
    }
}
