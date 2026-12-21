import dev.tarkan.titlemanager.engine.animation.AnimationFrame
import dev.tarkan.titlemanager.engine.placeholder.placeholder
import dev.tarkan.titlemanager.engine.playback.Content

fun score(): Content {
    val points = placeholder("score").map { it as Int }.map { "Score $it" }
    return Content { _, inputs -> AnimationFrame(checkNotNull(inputs.display(points)), null) }
}
