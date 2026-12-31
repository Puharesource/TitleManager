@file:OptIn(dev.tarkan.titlemanager.ExperimentalTitleManagerApi::class)

package dev.tarkan.titlemanager.minecraft.yaml

import dev.tarkan.titlemanager.minecraft.authoring.ActionbarSource
import dev.tarkan.titlemanager.minecraft.authoring.DesignValidator
import dev.tarkan.titlemanager.minecraft.authoring.PlayerListSource
import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlin.test.Test
import kotlin.test.assertEquals

class DisplayDesignsTest {
    @Test
    fun playerListWorldsReplaceTheLayoutAndUseTheFileFormat() {
        val document = YamlReader.read(
            "player-list.yml",
            """
            textFormat: mixed
            header: '&aHi'
            footer: '<red>Offline'
            updateIntervalMilliseconds: 125
            worlds: {shop: {header: '${'$'}{sale}', footer: ''}}
            """.trimIndent(),
        )
        val lists = PlayerListSource(document).resolve(TextMode.LEGACY)
        assertEquals(TextMode.MIXED, lists.mode)
        assertEquals(125L, lists.main.updateIntervalMilliseconds)
        val shop = lists.worlds.getValue("shop")
        assertEquals(50L, shop.updateIntervalMilliseconds)
        assertEquals("", shop.footer.value)
        val finding = DesignValidator().expressions(lists.activeFields).single()
        assertEquals("animation.missing", finding.code)
        assertEquals("worlds.shop.header", finding.location.path)
    }

    @Test
    fun actionbarsInheritOnlyOmittedSettingsAndKeepTheirClocks() {
        val document = YamlReader.read(
            "actionbar.yml",
            """
            text: '${'$'}{sale}'
            updateIntervalMilliseconds: 125
            worlds: {shop: {enabled: true}, gate: {enabled: true, updateIntervalMilliseconds: 50, text: Open}}
            messages: {reward: {text: Bonus, duration: 20}, notice: {text: Hurry, duration: 1.5s, expiration: fade}}
            """.trimIndent(),
        )
        for (mode in TextMode.entries) {
            val bars = ActionbarSource(document).resolve(mode)
            assertEquals(mode, bars.mode)
            assertEquals(125L, bars.worlds.getValue("shop").updateIntervalMilliseconds)
            assertEquals(50L, bars.worlds.getValue("gate").updateIntervalMilliseconds)
            assertEquals("Open", bars.worlds.getValue("gate").text.value)
            assertEquals(TitleManagerDuration.Clock.TICKS, bars.messages.getValue("reward").duration?.clock)
            assertEquals(1500L, bars.messages.getValue("notice").duration?.quantity)
            val validator = DesignValidator().animation("animations/sale.txt", "[2]%{balance}")
            assertEquals("provider.unknown", validator.expressions(bars.activeFields).single().code)
            validator.support("vault-economy", Support(SupportLevel.UNAVAILABLE, "No Vault"))
            assertEquals("provider.unavailable", validator.expressions(bars.activeFields).single().code)
        }
    }
}
