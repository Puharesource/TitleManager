import dev.tarkan.titlemanager.engine.animation.AnimationDefinition
import dev.tarkan.titlemanager.engine.animation.AnimationEffect
import dev.tarkan.titlemanager.engine.animation.AnimationEngine
import dev.tarkan.titlemanager.engine.animation.gradient
import dev.tarkan.titlemanager.engine.animation.marquee
import dev.tarkan.titlemanager.engine.animation.shine
import dev.tarkan.titlemanager.engine.animation.typewriter
import dev.tarkan.titlemanager.engine.color.Gradient
import dev.tarkan.titlemanager.engine.text.InlineElement
import dev.tarkan.titlemanager.engine.text.RichStyle
import dev.tarkan.titlemanager.engine.text.RichText

private object Key : InlineElement {
    override val fallback = "[key]"
}

fun main() {
    val stops = Gradient(arrayOf("#004400", "#ff4400"), "RGB")
    val color = "#" + stops.sampleRgb(8.0 / 15).toString(16)
    val label = RichText(
        "e",
        RichStyle().withColor(color).withBold(true),
        listOf(
            RichText("\u0301", RichStyle().withBold(false)),
            RichText("👩🏽‍💻"),
            RichText(element = Key),
            RichText("!"),
        ),
    )
    val engine = AnimationEngine()
    val owner = engine.owner()
    owner.effect("quest:reveal", AnimationEffect(::typewriter))
    val reveal = engine.define("quest:reveal", label, stepMillis = 50)
    owner.close()
    engine.close()

    val ribbon = RichText("Go", RichStyle().withBold(true), listOf(RichText(element = Key), RichText("!")))
    replay("typewriter", reveal)
    replay("marquee", marquee(ribbon, 50, 3))
    replay("shine", shine(ribbon, 50, RichStyle().withColor("blue"), RichStyle().withColor("gold")))
    replay("gradient", gradient(ribbon, 50, arrayOf("#004400", color, "#ff4400")))
}

private fun replay(name: String, definition: AnimationDefinition) {
    val prepared = definition.prepare()
    val players = listOf(1000L, 1100L).associateWith { prepared.startAt(it) }

    fun sample(start: Long, now: Long) {
        val frame = players.getValue(start).frameAt(now)
        val content = frame.content
        val spans = content.runs().joinToString(",") { run ->
            val item = if (run.element === Key) "key" else run.text
            "$item:${run.style.color.orEmpty()}:${run.style.bold}"
        }
        val remaining = frame.remainingMillis ?: "done"
        println("$name|$start@$now|$remaining|${content.graphemes().size}|${content.plainText()}|$spans")
    }

    sample(1000, 1000)
    sample(1000, 1173)
    sample(1100, 1173)
    sample(1000, 1100)
    players.getValue(1000).close()
    sample(1100, 1300)
    players.getValue(1100).close()
}
