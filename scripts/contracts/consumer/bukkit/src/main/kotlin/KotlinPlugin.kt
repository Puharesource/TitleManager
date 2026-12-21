package consumer

import dev.tarkan.titlemanager.api.TitleManagerCoreApi
import dev.tarkan.titlemanager.bukkit.api.HudText
import dev.tarkan.titlemanager.minecraft.formatting.MinecraftText
import dev.tarkan.titlemanager.text.InlineObject
import dev.tarkan.titlemanager.text.richText
import dev.tarkan.titlemanager.text.toMinecraft
import dev.tarkan.titlemanager.text.toPortable
import dev.tarkan.titlemanager.engine.text.richText as portableText

fun checkIcon() {
    val label = richText("Coins", children = listOf(HudText.icon("coin")))
    check(MinecraftText.parse("Coins<icon:coin>").toMinecraft().runs() == label.runs())
    check(label.runs().last().inlineObject == InlineObject.NamedIcon("coin"))
    val frame = label.toPortable().styleGraphemes { _, style -> style.withBold(true) }.toMinecraft()
    check(frame.runs().last().style.bold == true)
    check(portableText("Coins").truncate(2).plainText() == "Co")
}

fun checkGradient() {
    val gradient = TitleManagerCoreApi.createGradient(arrayOf("#000000", "#ffffff"), "OKLCH Long")
    check(gradient.sampleRgb(.5) == 0x636363)
}
