import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.minecraft.authoring.SourceValue
import dev.tarkan.titlemanager.minecraft.json.JsonReader

fun main() {
    val source = """
        {
          "schemaVersion": 1,
          "title": "<gold>Shop",
          "textFormat": "mixed",
          "rows": ["Items", {"text": "Price", "value": "25", "fallback": "Price 25"}],
          "showScores": true,
          "worlds": {"lobby": {"showScores": false}}
        }
    """.trimIndent()
    val shop = JsonReader.sidebar("shop.json", source).resolve()
    val lobby = shop.worlds.getValue("lobby").definition
    val inputs = Placeholders<Unit>().evaluate(Unit)
    check(lobby.frameAt(0, inputs, true).row(0).value == null)
    check(lobby.frameAt(0, inputs, true).row(1).value?.plainText() == "25")
    check(lobby.frameAt(0, inputs, false).row(1).text.plainText() == "Price 25")

    val fields = JsonReader.read("draft.json", """[null, "false", false, 9.01234567890123456789e20]""").sequence()
    check(fields[0] is SourceValue.Null)
    check(fields[1].text() == "false" && !fields[2].boolean())
    val number = fields[3] as SourceValue.Scalar
    check(number.kind == SourceValue.Scalar.Kind.NUMBER && number.value == "9.01234567890123456789e20")
}
