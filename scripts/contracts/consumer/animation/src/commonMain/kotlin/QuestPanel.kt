import dev.tarkan.titlemanager.engine.animation.typewriter
import dev.tarkan.titlemanager.engine.text.InlineElement
import dev.tarkan.titlemanager.engine.text.RichText

private object Gem : InlineElement {
    override val fallback = "[ruby]"
}

// This game draws one text row at the top right of a fixed-width console.
private class QuestPanel(private val columns: Int) {
    fun topRow(content: RichText): String {
        val label = content.runs().joinToString("") { run ->
            if (run.element === Gem) "♦" else run.plainText()
        }
        return "[Quest | ${label.padEnd(8)}]".padStart(columns)
    }
}

fun main() {
    val quest = RichText("Find ", children = listOf(RichText(element = Gem), RichText("!")))
    val reveal = typewriter(quest, stepMillis = 50)
    val panel = QuestPanel(columns = 32)
    val first = reveal.startAt(1000)
    val second = reveal.prepare().startAt(1100)

    fun draw(time: Long, expected: String) {
        val frame = first.frameAt(time)
        val row = panel.topRow(frame.content)
        check(row == expected)
        println("$time |$row|")
    }

    draw(1000, "              [Quest |         ]")
    draw(1050, "              [Quest | F       ]")
    draw(1320, "              [Quest | Find ♦  ]")
    draw(1250, "              [Quest | Find    ]")
    draw(1350, "              [Quest | Find ♦! ]")
    check(first.frameAt(1350).content == second.frameAt(1450).content)
    first.close()
    check(second.frameAt(1350).content.plainText() == "Find ")
    second.close()
}
