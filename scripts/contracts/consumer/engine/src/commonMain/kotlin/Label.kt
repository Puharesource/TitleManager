import dev.tarkan.titlemanager.engine.animation.typewriter
import dev.tarkan.titlemanager.engine.color.Gradient

fun main() {
    val gradient = Gradient(arrayOf("#004400", "#ff4400"), "RGB")
    val label = "Key " + gradient.sampleRgb(8.0 / 15).toString(16)
    val frame = typewriter(label, 50).frameAt(473)
    check(frame.content.plainText() == "Key 88440" && frame.remainingMillis == 27L)
}
