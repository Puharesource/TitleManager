import dev.tarkan.titlemanager.animation.StaticAnimation
import dev.tarkan.titlemanager.time.TimedItem
import dev.tarkan.titlemanager.time.Timing
import kotlinx.coroutines.flow.first

suspend fun firstFrame(): String {
    val animation = StaticAnimation<Unit, String>(TimedItem(Timing.never, "Ready"))
    return animation.flow(Unit).first()
}
