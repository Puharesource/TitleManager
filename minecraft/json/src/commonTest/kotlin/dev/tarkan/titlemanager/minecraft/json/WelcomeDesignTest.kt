package dev.tarkan.titlemanager.minecraft.json

import dev.tarkan.titlemanager.minecraft.authoring.ActionbarSource
import dev.tarkan.titlemanager.minecraft.authoring.BossBarSource
import dev.tarkan.titlemanager.minecraft.authoring.CountdownSource
import dev.tarkan.titlemanager.minecraft.authoring.MessageLibrary
import dev.tarkan.titlemanager.minecraft.authoring.WelcomeSource
import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import dev.tarkan.titlemanager.minecraft.yaml.YamlReader
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlin.test.Test
import kotlin.test.assertEquals

class WelcomeDesignTest {
    @Test
    fun firstVisitsReplaceVariantsAndWorldEntriesOverrideOnlyDeclaredParts() {
        val settings = """
            {
              "delay":"1s", "selection":"shuffle", "variants":{"home":{"title":"Hi"}},
              "firstJoin":{"title":"First"},
              "worlds":{"shop":{
                "actionbar":{"reference":"tip","duration":"2s"}, "bossBar":"sale",
                "onJoin":{"enabled":false},
                "onEnter":{"avoidRepeats":false,"variants":{"offer":{"weight":2,"actionbar":{"delay":0},"bossBar":{"color":"red"}}}}
              }}
            }
        """.trimIndent()
        for (reader in listOf(JsonReader::read, YamlReader::read)) {
            val events = CountdownSource(reader("events", "{}")).resolve()
            val bars = BossBarSource(reader("bars", """{"bars":{"sale":{"text":"Sale"}}}""")).resolve(events)
            val tips = ActionbarSource(reader("tips", """{"messages":{"tip":{"text":"Shop"}}}""")).resolve(TextMode.LEGACY)
            val design = WelcomeSource(reader("welcome", settings)).resolve(MessageLibrary(tips, bars, events))
            assertEquals("Hi", design.default.variants.getValue("home").message.title)
            assertEquals("First", design.firstJoin.variants.getValue("default").message.title)
            val shop = design.worlds.getValue("shop")
            assertEquals(false, shop.onJoin.enabled)
            assertEquals(false, shop.onEnter.avoidRepeats)
            assertEquals("SHUFFLE", shop.onEnter.selection.name)
            val offer = shop.onEnter.variants.getValue("offer")
            assertEquals(2.0, offer.weight)
            assertEquals(TitleManagerDuration.seconds(1), offer.message.delay)
            assertEquals("Sale", offer.message.bossBar?.definition?.text)
            assertEquals("red", offer.message.bossBar?.definition?.color)
            assertEquals("Shop", offer.message.actionbar?.text)
            assertEquals(TitleManagerDuration.seconds(2), offer.message.actionbar?.duration)
            assertEquals(TitleManagerDuration.ticks(0), offer.message.actionbar?.delay)
        }
    }
}
