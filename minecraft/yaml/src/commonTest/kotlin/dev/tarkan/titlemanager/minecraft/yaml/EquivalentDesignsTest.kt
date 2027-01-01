@file:OptIn(dev.tarkan.titlemanager.ExperimentalTitleManagerApi::class)

package dev.tarkan.titlemanager.minecraft.yaml

import dev.tarkan.titlemanager.engine.animation.AnimationFrame
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.engine.placeholder.placeholder
import dev.tarkan.titlemanager.engine.playback.Content
import dev.tarkan.titlemanager.engine.text.RichStyle
import dev.tarkan.titlemanager.engine.text.RichText
import dev.tarkan.titlemanager.minecraft.authoring.DesignValidator
import dev.tarkan.titlemanager.minecraft.formatting.MinecraftText
import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarDefinition
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarLine
import dev.tarkan.titlemanager.minecraft.hud.sidebar.Sidebars
import dev.tarkan.titlemanager.minecraft.hud.sidebar.literal
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class EquivalentDesignsTest {
    @Test
    fun yamlAndDirectDefinitionsRejectASixteenthRow() {
        val rows = List(16) { "Line $it" }
        val builder = SidebarDefinition.builder()
        rows.forEach { builder.row(it) }
        assertFailsWith<IllegalArgumentException> { builder.build() }

        val finding = DesignValidator().sidebar {
            YamlReader.sidebar("shop.yml", "rows: [${rows.joinToString()}]")
        }.single()
        assertEquals("sidebar.limit", finding.code)
        assertEquals("rows", finding.location.path)
        assertEquals("shop.yml", finding.location.name)
    }

    @Test
    fun shopFramesMatchCodeWithAndWithoutCustomValues() {
        val design = YamlReader.sidebar(
            "shop.yml",
            """
            title: '<gold>Shop'
            textFormat: mixed
            rows: [Items, {text: Coins, value: '%{balance}', fallback: '&lVisit bank'}, '']
            worlds: {market: {showScores: true}}
            """.trimIndent(),
        )
        val balance = Content { elapsed, inputs ->
            val coins = checkNotNull(inputs.display(placeholder("balance")))
            val color = if (elapsed < 100) "aqua" else "green"
            AnimationFrame(RichText(coins.plainText(), RichStyle().withColor(color)), null)
        }
        val fallback = literal(RichText("Visit bank", RichStyle().withBold(true)))
        val code = SidebarDefinition.builder()
            .heading(literal(RichText("Shop", RichStyle().withColor("gold"))))
            .showScores(true)
            .row("Items")
            .row(SidebarLine(literal("Coins"), balance, null, null, fallback))
            .row("")
            .build()
        val data = Placeholders<Int>().provider("balance") { coins, _ -> coins }
        val layouts = design.resolve(TextMode.LEGACY) { text, mode, _ ->
            if (text == "%{balance}") balance else literal(MinecraftText.parse(text, mode))
        }
        val market = layouts.worlds.getValue("market").definition
        for (custom in listOf(true, false)) {
            val validator = DesignValidator()
                .support(Sidebars.delivery.name, Support(SupportLevel.FULL, "Sidebar"))
                .support(Sidebars.customValues.name, Support(if (custom) SupportLevel.FULL else SupportLevel.UNAVAILABLE, "Scores"))
            val findings = validator.sidebar { design }
            assertEquals(if (custom) "provider.unknown" else "platform.degraded", findings.single().code)
            assertEquals(if (custom) "rows[1].value" else "", findings.single().location.path)
            for ((time, coins) in listOf(0L to 12, 150L to 9)) {
                val inputs = data.evaluate(coins)
                val expected = code.frameAt(time, inputs, custom)
                val actual = market.frameAt(time, inputs, custom)
                assertEquals(expected.heading.runs(), actual.heading.runs())
                assertEquals(expected.warning, actual.warning)
                assertEquals(expected.rows.map { it.score }, actual.rows.map { it.score })
                assertEquals(expected.rows.map { it.text.runs() }, actual.rows.map { it.text.runs() })
                assertEquals(expected.rows.map { it.value?.runs() }, actual.rows.map { it.value?.runs() })
            }
        }
    }
}
