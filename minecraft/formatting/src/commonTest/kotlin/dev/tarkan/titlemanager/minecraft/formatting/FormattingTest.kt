package dev.tarkan.titlemanager.minecraft.formatting

import dev.tarkan.titlemanager.engine.text.RichStyle
import dev.tarkan.titlemanager.engine.text.RichText
import dev.tarkan.titlemanager.text.InlineObject
import kotlin.test.Test
import kotlin.test.assertEquals

internal val examples = mapOf(
    "<gold><b>A<green><!b>B</!b></green>C<reset>!" to listOf(
        RichText("A", RichStyle().withColor("gold").withBold(true)),
        RichText("B", RichStyle().withColor("green").withBold(false)),
        RichText("C", RichStyle().withColor("gold").withBold(true)),
        RichText("!"),
    ),
    "<font:hud:logo><shadow:#12345680>✦<!shadow>\\<i></!shadow>!" to listOf(
        RichText("✦", RichStyle().withFont("hud:logo").withShadow(0x80123456.toInt())),
        RichText("<i>", RichStyle().withFont("hud:logo").withShadow(0)),
        RichText("!", RichStyle().withFont("hud:logo").withShadow(0x80123456.toInt())),
    ),
    "<shadow:red:0.5><c:#abcdef><u><i><st><obf>Hi" to listOf(
        RichText(
            "Hi",
            RichStyle().withShadow(0x7fff5555).withColor("#ABCDEF").withUnderlined(true)
                .withItalic(true).withStrikethrough(true).withObfuscated(true),
        ),
    ),
    "<shadow:red:2>oops<unknown><#badhex>" to listOf(RichText("<shadow:red:2>oops<unknown><#badhex>")),
    "<gold><head:Alex:false><sprite:items:'hud:item/ruby'><icon:coin>" to listOf(
        RichText(style = RichStyle().withColor("gold"), element = InlineObject.PlayerHead("Alex", false)),
        RichText(style = RichStyle().withColor("gold"), element = InlineObject.Sprite("hud:item/ruby", "items")),
        RichText(style = RichStyle().withColor("gold"), element = InlineObject.NamedIcon("coin")),
    ),
    "<head:bad name><sprite:INVALID><icon:>" to listOf(RichText("<head:bad name><sprite:INVALID><icon:>")),
    "<gradient:#ff0000:#0000ff>A<b>😀</b>C</gradient>" to listOf(
        RichText("A", RichStyle().withColor("#FF0000")),
        RichText("😀", RichStyle().withColor("#800080").withBold(true)),
        RichText("C", RichStyle().withColor("#0000FF")),
    ),
    "<gradient:red:blue:0.5>AB" to listOf(
        RichText("AB", RichStyle().withColor("#AA55AA")),
    ),
    "<rainbow>ABC" to listOf(
        RichText("A", RichStyle().withColor("#FF0000")),
        RichText("B", RichStyle().withColor("#00FF00")),
        RichText("C", RichStyle().withColor("#0000FF")),
    ),
    "<gradient:red>X" to listOf(RichText("<gradient:red>X")),
    "<head:%{player}:false><sprite:item/%{papi:hud_rank}>" to listOf(
        RichText(element = InlineObject.PlayerHead("%{player}", false)),
        RichText(element = InlineObject.Sprite("item/%{papi:hud_rank}")),
    ),
    "<gradient:red:blue>e\u0301x</gradient><icon:sun>" to listOf(
        RichText("e", RichStyle().withColor("red")),
        RichText("\u0301", RichStyle().withColor("#AA55AA")),
        RichText("x", RichStyle().withColor("blue")),
        RichText(element = InlineObject.NamedIcon("sun")),
    ),
    "<gradient:#ff0000:#0000ff>A<icon:key>B</gradient>" to listOf(
        RichText("A", RichStyle().withColor("#FF0000")),
        RichText(style = RichStyle().withColor("#800080"), element = InlineObject.NamedIcon("key")),
        RichText("B", RichStyle().withColor("#0000FF")),
    ),
)

class FormattingTest {
    @Test
    fun portableExamples() {
        for ((source, expected) in examples) {
            assertEquals(expected, MinecraftText.parse(source).runs(), source)
        }
    }
}

internal const val GREETING = "<gold><b>A<tm_0>!</b>"
internal val value = RichText("<reset>&a", RichStyle().withColor("blue").withBold(false))

class InsertionTest {
    @Test
    fun insertionsNeverReopenMarkupOrChangeFollowingStyles() {
        val heading = RichStyle().withColor("gold").withBold(true)
        val message = MinecraftText.parse(GREETING, values = arrayOf(value))
        assertEquals(listOf(RichText("A", heading), value, RichText("!", heading)), message.runs())
    }
}

class RevealTest {
    @Test
    fun aCombiningMarkKeepsItsOwnColorInOneRevealStep() {
        val message = MinecraftText.parse("<gradient:red:blue>e\u0301x</gradient><icon:sun>")
        val units = message.graphemes()
        assertEquals(3, units.size)
        assertEquals("e\u0301", units.first().plainText())
        assertEquals(listOf("red", "#AA55AA"), units.first().runs().map { it.style.color })
    }
}
