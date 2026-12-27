import dev.tarkan.titlemanager.engine.text.InlineElement
import dev.tarkan.titlemanager.engine.text.RichStyle
import dev.tarkan.titlemanager.engine.text.RichText

private data class Crest(val guild: Int, override val fallback: String) : InlineElement

fun main() {
    val crest = Crest(27, "[Sun]")
    val style = RichStyle().withFont("Guild Hall 12pt")
    val label = RichText("e", style, listOf(RichText("\u0301"), RichText(element = crest), RichText("!")))
    val frame = label.truncate(2).styleGraphemes { index, inherited -> inherited.withBold(index == 1) }
    check(frame.plainText() == "e\u0301[Sun]")
    val badge = frame.runs().last()
    check(badge.element === crest && badge.style == style.withBold(true))
}
