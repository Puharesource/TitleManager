package dev.tarkan.titlemanager.minecraft.formatting

import dev.tarkan.titlemanager.engine.text.RichStyle
import dev.tarkan.titlemanager.engine.text.RichText
import kotlin.test.Test
import kotlin.test.assertEquals

internal val legacyExamples = mapOf(
    "&aGreen &lbold &zliteral" to listOf(
        RichText("Green ", RichStyle().withColor("green")),
        RichText("bold &zliteral", RichStyle().withColor("green").withBold(true)),
    ),
    "&x&1&2&3&a&b&cHex" to listOf(RichText("Hex", RichStyle().withColor("#123ABC"))),
    "§lA§aB§r<red>" to listOf(
        RichText("A", RichStyle().withBold(true)),
        RichText("B", RichStyle().withColor("green")),
        RichText("<red>"),
    ),
)

class TextModeTest {
    @Test
    fun legacyColorsClearDecorationsAndLeaveTagsLiteral() {
        for ((source, expected) in legacyExamples) {
            assertEquals(expected, MinecraftText.parse(source, TextMode.LEGACY).runs())
        }
    }

    @Test
    fun mixedLegacyColorsClearDecorationsButPreserveClosingTags() {
        val gold = RichStyle().withColor("gold")
        val green = RichStyle().withColor("green").withBold(false).withItalic(false)
            .withStrikethrough(false).withUnderlined(false).withObfuscated(false)
        val message = MinecraftText.parse("<gold><bold>A&aB</bold>C</gold>!", TextMode.MIXED)
        assertEquals(
            listOf(RichText("A", gold.withBold(true)), RichText("B", green), RichText("C", gold), RichText("!")),
            message.runs(),
        )
        assertEquals("&a", MinecraftText.parse("<bold>&a").plainText())
    }
}
