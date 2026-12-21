package dev.tarkan.titlemanager.minecraft.json

import dev.tarkan.titlemanager.minecraft.authoring.ActionbarSource
import dev.tarkan.titlemanager.minecraft.authoring.DesignValidator
import dev.tarkan.titlemanager.minecraft.expressions.MinecraftDuration
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import dev.tarkan.titlemanager.minecraft.authoring.PlayerListSource
import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import dev.tarkan.titlemanager.minecraft.yaml.YamlReader
import kotlin.test.Test
import kotlin.test.assertEquals

class DisplayDesignsTest {
    @Test
    fun playerListWorldsReplaceTheLayoutAndUseTheFileFormat() {
        val yaml = YamlReader.read(
            "player-list.yml",
            """
            textFormat: mixed
            header: '&aHi'
            footer: '<red>Offline'
            updateIntervalMilliseconds: 125
            worlds: {shop: {header: '${'$'}{sale}', footer: ''}}
            """.trimIndent(),
        )
        val json = JsonReader.read(
            "player-list.json",
            """{"textFormat":"mixed","header":"&aHi","footer":"<red>Offline","updateIntervalMilliseconds":125,"worlds":{"shop":{"header":"${'$'}{sale}","footer":""}}}""",
        )
        for (document in listOf(json, yaml)) {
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
    }

    @Test
    fun actionbarsInheritOnlyOmittedSettingsAndKeepTheirClocks() {
        val yaml = YamlReader.read(
            "actionbar.yml",
            """
            text: '${'$'}{sale}'
            updateIntervalMilliseconds: 125
            worlds: {shop: {enabled: true}, gate: {enabled: true, updateIntervalMilliseconds: 50, text: Open}}
            messages: {reward: {text: Bonus, duration: 20}, notice: {text: Hurry, duration: 1.5s, expiration: fade}}
            """.trimIndent(),
        )
        val json = JsonReader.read(
            "actionbar.json",
            """
            {
              "text":"${'$'}{sale}",
              "updateIntervalMilliseconds":125,
              "worlds":{"shop":{"enabled":true},"gate":{"enabled":true,"updateIntervalMilliseconds":50,"text":"Open"}},
              "messages":{"reward":{"text":"Bonus","duration":20},"notice":{"text":"Hurry","duration":"1.5s","expiration":"fade"}}
            }
            """.trimIndent(),
        )
        for (document in listOf(json, yaml)) {
            for (mode in TextMode.entries) {
                val bars = ActionbarSource(document).resolve(mode)
                assertEquals(mode, bars.mode)
                assertEquals(125L, bars.worlds.getValue("shop").updateIntervalMilliseconds)
                assertEquals(50L, bars.worlds.getValue("gate").updateIntervalMilliseconds)
                assertEquals("Open", bars.worlds.getValue("gate").text.value)
                assertEquals(MinecraftDuration.Clock.TICKS, bars.messages.getValue("reward").duration?.clock)
                assertEquals(1500L, bars.messages.getValue("notice").duration?.quantity)
                val validator = DesignValidator().animation("animations/sale.txt", "[2]%{balance}")
                assertEquals("provider.unknown", validator.expressions(bars.activeFields).single().code)
                validator.support("vault-economy", Support(SupportLevel.UNAVAILABLE, "No Vault"))
                assertEquals("provider.unavailable", validator.expressions(bars.activeFields).single().code)
            }
        }
    }
}
