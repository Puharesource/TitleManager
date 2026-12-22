import dev.tarkan.titlemanager.engine.animation.AnimationDefinition
import dev.tarkan.titlemanager.engine.animation.AnimationEffect
import dev.tarkan.titlemanager.engine.animation.AnimationEngine
import dev.tarkan.titlemanager.engine.animation.AnimationFrame
import dev.tarkan.titlemanager.engine.animation.ExtensionPoint
import dev.tarkan.titlemanager.engine.animation.ManualAnimationScheduler
import dev.tarkan.titlemanager.engine.animation.PreparedAnimation
import dev.tarkan.titlemanager.engine.animation.typewriter
import dev.tarkan.titlemanager.engine.text.RichText

private val delayed = AnimationEffect { content, step ->
    AnimationDefinition {
        val hidden = RichText()
        val shown = AnimationFrame(content, null)
        PreparedAnimation { elapsed ->
            if (elapsed < step) AnimationFrame(hidden, step - elapsed) else shown
        }
    }
}

private fun interface Renderer {
    fun draw(content: RichText): String
}

fun checkEffects() {
    val clock = ManualAnimationScheduler()
    val preview = AnimationEngine(clock)
    val game = AnimationEngine(clock)
    val renderers = ExtensionPoint<Renderer>()
    val quest = game.owner()
    quest.effect("quest:show", delayed, "show")
    quest.register(renderers, "quest:panel", Renderer { "[${it.plainText()}]" })
    game.owner().effect("map:show", AnimationEffect(::typewriter))
    preview.owner().effect("quest:show", AnimationEffect(::typewriter))

    val label = RichText("Go")
    val rows = mutableListOf<String>()
    preview.play("quest:show", label, 20, 0) { rows.add(it.plainText()) }
    game.play("show", label, 20, 0) { rows.add(checkNotNull(game.find(renderers, "quest:panel")).draw(it)) }
    clock.advanceTo(20)
    check(rows == listOf("", "[]", "G", "[Go]"))
    quest.close()
    check(game.effect("show") == null && game.effect("quest:show") == null)
    check(game.find(renderers, "quest:panel") == null)
    check(game.define("map:show", label, 20).frameAt(20).content.plainText() == "G")
    game.close()
    game.close()
    clock.advanceTo(40)
    check(rows.last() == "Go")
    preview.close()
    preview.close()
    check(clock.pendingCount == 0)
}
