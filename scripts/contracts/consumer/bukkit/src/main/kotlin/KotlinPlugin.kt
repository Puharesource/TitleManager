package consumer

import dev.tarkan.titlemanager.bukkit.api.HudText
import dev.tarkan.titlemanager.text.InlineObject
import dev.tarkan.titlemanager.text.richText

fun checkIcon() {
    val label = richText("Coins", children = listOf(HudText.icon("coin")))
    check(label.runs().last().inlineObject == InlineObject.NamedIcon("coin"))
}
