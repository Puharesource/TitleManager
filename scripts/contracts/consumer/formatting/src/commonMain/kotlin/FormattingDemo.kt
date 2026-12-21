import dev.tarkan.titlemanager.engine.text.RichText
import dev.tarkan.titlemanager.minecraft.formatting.MinecraftText
import dev.tarkan.titlemanager.text.InlineObject

fun main() {
    val message = MinecraftText.parse("<gold><tm_0><icon:key>!", values = arrayOf(RichText("e\u0301")))
    val frame = message.truncate(2)
    check(frame.plainText() == "e\u0301")
    check(frame.runs().last().element == InlineObject.NamedIcon("key"))
    check(frame.runs().all { it.style.color == "gold" })
}
