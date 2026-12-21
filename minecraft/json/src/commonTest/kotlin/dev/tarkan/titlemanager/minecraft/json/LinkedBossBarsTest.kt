package dev.tarkan.titlemanager.minecraft.json

import dev.tarkan.titlemanager.minecraft.authoring.BossBarSource
import dev.tarkan.titlemanager.minecraft.authoring.CountdownSource
import dev.tarkan.titlemanager.minecraft.authoring.Severity
import dev.tarkan.titlemanager.minecraft.authoring.SourceException
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import dev.tarkan.titlemanager.minecraft.yaml.YamlReader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LinkedBossBarsTest {
    @Test
    fun worldOverridesKeepTheLifetimeAndLinkedCountdown() {
        val events = CountdownSource(JsonReader.read("events", """{"countdowns":{"end":{"deadline":"2030-01-01T00:00:00Z"}}}""")).resolve()
        val settings = """
            {
              "enabled": true,
              "bars": {
                "clock": {
                  "type": "controlled",
                  "text": "Clock",
                  "progress": {"countdown": "end", "follow": true},
                  "effects": {"fog": true},
                  "worlds": {"arena": {"text": "Round", "effects": {"playMusic": true}}}
                }
              }
            }
        """.trimIndent()
        for (root in listOf(JsonReader.read("bars.json", settings), YamlReader.read("bars.yml", settings))) {
            val bars = BossBarSource(root).resolve(events)
            val arena = bars.bars.getValue("clock").inWorld("arena")
            assertEquals("Round", arena.text)
            assertEquals(true, arena.effects.fog)
            assertEquals(true, arena.effects.playMusic)
            assertEquals("end", arena.progress?.countdown)
            assertEquals(Severity.UNCHECKED, bars.delivery(Support(SupportLevel.UNKNOWN, "Check server"))?.severity)
            assertEquals(Severity.WARNING, bars.delivery(Support(SupportLevel.UNAVAILABLE, "Skip bars"))?.severity)
            val empty = CountdownSource(JsonReader.read("events", "{}")).resolve()
            val error = assertFailsWith<SourceException> { BossBarSource(root).resolve(empty) }.diagnostic
            assertEquals("countdown.missing", error.code)
            assertEquals("bars.clock.progress.countdown", error.location.path)
            assertEquals(7, error.location.line)
        }
    }
}
