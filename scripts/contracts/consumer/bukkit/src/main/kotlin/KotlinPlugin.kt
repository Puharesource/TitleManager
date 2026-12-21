package consumer

import dev.tarkan.titlemanager.api.TitleManagerCoreApi
import dev.tarkan.titlemanager.bukkit.api.HudText
import dev.tarkan.titlemanager.text.InlineObject
import dev.tarkan.titlemanager.text.richText

fun checkIcon() {
    val label = richText("Coins", children = listOf(HudText.icon("coin")))
    check(label.runs().last().inlineObject == InlineObject.NamedIcon("coin"))
}

fun checkGradient() {
    val gradient = TitleManagerCoreApi.createGradient(arrayOf("#000000", "#ffffff"), "OKLCH Long")
    check(gradient.sampleRgb(.5) == 0x636363)
}
