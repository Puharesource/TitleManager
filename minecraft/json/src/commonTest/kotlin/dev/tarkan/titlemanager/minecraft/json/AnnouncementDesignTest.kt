package dev.tarkan.titlemanager.minecraft.json

import dev.tarkan.titlemanager.minecraft.authoring.AnnouncementSource
import dev.tarkan.titlemanager.minecraft.authoring.MessageLibrary
import dev.tarkan.titlemanager.minecraft.yaml.YamlReader
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlin.test.Test
import kotlin.test.assertEquals

class AnnouncementDesignTest {
    @Test
    fun schedulesKeepTheirOwnDefaultsAndNeverChangeTheManualDefinition() {
        val settings = """
            {
              "announcements":{"old":{"interval":60,"titles":["One",""]}},
              "messages":{"notice":{"title":"Hi","timings":{"fadeIn":0},"chat":["Hello"]}},
              "schedules":{
                "news":{"interval":"60s","initialDelay":0,"defaults":{"delay":5,"timings":{"stay":"3s"}},
                        "messages":[{"reference":"notice","id":"a","delay":0,"chat":[]},"notice"]},
                "tips":{"interval":60,"messages":["notice"]}
              }
            }
        """.trimIndent()
        for (reader in listOf(JsonReader::read, YamlReader::read)) {
            val design = AnnouncementSource(reader("announcements", settings)).resolve(MessageLibrary())
            assertEquals(1200L, design.announcements.getValue("old").intervalTicks)
            val news = design.schedules.getValue("news")
            assertEquals(TitleManagerDuration.seconds(60), news.interval)
            assertEquals(TitleManagerDuration.ticks(0), news.initialDelay)
            val first = news.messages.first()
            assertEquals("a", first.id)
            assertEquals(0, first.chat.size)
            assertEquals(TitleManagerDuration.ticks(0), first.message.fadeIn)
            assertEquals(TitleManagerDuration.seconds(3), first.message.stay)
            assertEquals(TitleManagerDuration.ticks(0), first.message.delay)
            assertEquals(TitleManagerDuration.ticks(5), news.messages.last().message.delay)
            val tips = design.schedules.getValue("tips")
            assertEquals(TitleManagerDuration.ticks(60), tips.initialDelay)
            assertEquals(TitleManagerDuration.ticks(40), tips.messages.single().message.stay)
            assertEquals("Hello", design.messages.getValue("notice").chat.single().text)
        }
    }
}
