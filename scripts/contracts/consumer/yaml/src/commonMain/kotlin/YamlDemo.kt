@file:OptIn(dev.tarkan.titlemanager.ExperimentalTitleManagerApi::class)

import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.minecraft.authoring.DesignValidator
import dev.tarkan.titlemanager.minecraft.authoring.PlayerListSource
import dev.tarkan.titlemanager.minecraft.authoring.Severity
import dev.tarkan.titlemanager.minecraft.authoring.SidebarSource
import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarDefinition
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarLine
import dev.tarkan.titlemanager.minecraft.hud.sidebar.literal
import dev.tarkan.titlemanager.minecraft.yaml.YamlReader

fun main() {
    shopMessages()
    shopExtensions()
    val lists = PlayerListSource(YamlReader.read("player-list.yml", "footer: Info\nworlds: {shop: {header: Shop}}"))
    val shop = lists.resolve(TextMode.MINIMESSAGE, inheritWorlds = true).worlds.getValue("shop")
    check(shop.header.value == "Shop" && shop.footer.value == "Info")

    val source = """
        schemaVersion: 1
        configVersion: 7
        textFormat: minimessage
        title: "<aqua>Shop"
        rows: [Coins, "", Coins, {text: Price, value: "25", fallback: Price 25}]
        showScores: true
        worlds:
          lobby: {showScores: false}
    """.trimIndent()
    val design = SidebarSource(YamlReader.read("example.yml", source))
    check(design.configVersion == 7 && design.schemaVersion == 1)
    check(DesignValidator().sidebar { design }.none { it.severity == Severity.ERROR })
    val validator = DesignValidator().animation("animations/offer.txt", "[2]%{balance}")
    val findings = validator.sidebar { YamlReader.sidebar("example.yml", "rows: ['\${offer}']") }
    val provider = findings.single { it.code == "provider.unknown" }
    check(provider.severity == Severity.UNCHECKED && provider.location.name == "animations/offer.txt")
    val resolved = design.resolve()
    val inputs = Placeholders<String>().evaluate("Alex")
    val expected = SidebarDefinition.builder()
        .row("Coins").row("").row("Coins")
        .row(SidebarLine(literal("Price"), literal("25"), null, null, literal("Price 25")))
        .build()
    val lobby = resolved.worlds.getValue("lobby").definition
    for (custom in listOf(true, false)) {
        fun SidebarDefinition.rows() = frameAt(0, inputs, custom).rows.map {
            Triple(it.text.plainText(), it.score, it.value?.plainText())
        }
        check(lobby.rows() == expected.rows())
    }
    check(lobby.frameAt(0, inputs, false).row(3).text.plainText() == "Price 25")
    val main = resolved.main.definition.frameAt(0, inputs, true)
    check(main.heading.plainText() == "Shop")
    check(main.row(0).value?.plainText() == "3")
}
