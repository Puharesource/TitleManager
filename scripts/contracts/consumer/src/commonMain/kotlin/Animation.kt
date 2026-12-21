import dev.tarkan.titlemanager.animation.MinecraftAnimations
import dev.tarkan.titlemanager.animation.StaticAnimation
import dev.tarkan.titlemanager.engine.animation.AnimationEffect
import dev.tarkan.titlemanager.engine.animation.AnimationEngine
import dev.tarkan.titlemanager.engine.animation.typewriter
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.minecraft.expressions.MinecraftGrammar
import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import dev.tarkan.titlemanager.time.TimedItem
import dev.tarkan.titlemanager.time.Timing
import kotlinx.coroutines.flow.first

suspend fun firstFrame(): String {
    val animation = StaticAnimation<Unit, String>(TimedItem(Timing.never, "Ready"))
    return animation.flow(Unit).first()
}

fun replay() {
    val engine = AnimationEngine()
    val owner = engine.owner()
    owner.effect("demo:write", AnimationEffect(::typewriter))
    val files = MinecraftAnimations(TextMode.MINIMESSAGE, engine)
    files.file("intro", "[4]Ready\n\${demo::write:<gold>%{name}</gold>}", MinecraftGrammar.QUALIFIED)
    val values = Placeholders<Unit>().evaluate(Unit, mapOf("name" to "Alice"))
    val animation = files.compile("\${intro}", true, values)
    owner.close()
    val first = animation.frameAt(1_200).content.runs().single()
    check(first.text == "A" && first.style.color == "gold")
    engine.close()
}
