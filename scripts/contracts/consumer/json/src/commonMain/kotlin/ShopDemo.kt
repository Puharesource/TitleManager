import dev.tarkan.titlemanager.engine.animation.AnimationEngine
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.minecraft.authoring.ActionbarSource
import dev.tarkan.titlemanager.minecraft.authoring.AnnouncementSource
import dev.tarkan.titlemanager.minecraft.authoring.BossBarSource
import dev.tarkan.titlemanager.minecraft.authoring.CountdownSource
import dev.tarkan.titlemanager.minecraft.authoring.ExtensionField
import dev.tarkan.titlemanager.minecraft.authoring.ExtensionSection
import dev.tarkan.titlemanager.minecraft.authoring.ExtensionSettings
import dev.tarkan.titlemanager.minecraft.authoring.MessageLibrary
import dev.tarkan.titlemanager.minecraft.authoring.PlayerListSource
import dev.tarkan.titlemanager.minecraft.authoring.SourceValue
import dev.tarkan.titlemanager.minecraft.authoring.WelcomeSource
import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import dev.tarkan.titlemanager.minecraft.json.JsonReader
import dev.tarkan.titlemanager.minecraft.json.JsonWriter
import dev.tarkan.titlemanager.time.TitleManagerDuration

fun main() {
    val countdowns = CountdownSource(JsonReader.read("events.json", """{"countdowns":{"race":{"duration":80}}}""")).resolve()
    val linked = JsonReader.read("bars.json", """{"bars":{"round":{"type":"controlled","text":"Race","progress":{"countdown":"race","follow":true}}}}""")
    check(BossBarSource(linked).resolve(countdowns).bars.getValue("round").inWorld("arena").progress?.countdown == "race")

    val bars = JsonReader.read("actionbar.json", """{"messages":{"offer":{"text":"Deal","duration":"5s"}}}""")
    val actions = ActionbarSource(bars).resolve(TextMode.MIXED)
    val library = MessageLibrary(actions, BossBarSource(linked).resolve(countdowns), countdowns)
    val welcome = JsonReader.read("welcome.json", """{"firstJoin":{"actionbar":{"reference":"offer","delay":4}}}""")
    val first = WelcomeSource(welcome).resolve(library).firstJoin.variants.getValue("default").message
    check(first.actionbar?.text == "Deal" && first.actionbar?.delay == TitleManagerDuration.ticks(4))
    val news = JsonReader.read("news.json", """{"messages":{"start":{"bossBar":"round"}}}""")
    val manual = AnnouncementSource(news).resolve(library).messages.getValue("start")
    check(manual.message.bossBar?.definition?.progress?.countdown == "race")
    val offer = actions.messages.getValue("offer")
    check(offer.duration?.clock == TitleManagerDuration.Clock.ELAPSED && offer.duration?.quantity == 5000L)
    val lists = JsonReader.read("player-list.json", """{"header":"Shop","footer":"","worlds":{}}""")
    check(PlayerListSource(lists).resolve(TextMode.LEGACY).main.header.value == "Shop")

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

    val engine = AnimationEngine()
    val owner = engine.owner()
    val speed = ExtensionField("speed", ExtensionField.Kind.INTEGER, true, "Steps per second")
    val wave = ExtensionSection("shop:wave", listOf(speed)) {
        val value = it.mapping().getValue("speed")
        if (value.integer() < 1) value.fail("shop.slow", "Speed must be positive", "Use 1")
        value.integer()
    }
    wave.register(owner)
    val draft = JsonReader.read("shop.json", """{"extensions":{"shop:wave":{"speed":2}}}""")
    check(ExtensionSettings.schema(engine).getValue("shop:wave").single().name == "speed")
    check(ExtensionSettings(draft, engine)[wave] == 2)
    owner.close()
    val saved = JsonWriter.write(draft)
    val reopened = ExtensionSettings(JsonReader.read("shop.json", saved), engine)
    check(reopened.diagnostics.single().code == "extension.unavailable")
    engine.close()
}
