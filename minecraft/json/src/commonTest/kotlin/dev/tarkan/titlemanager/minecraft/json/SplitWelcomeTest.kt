package dev.tarkan.titlemanager.minecraft.json

import dev.tarkan.titlemanager.minecraft.authoring.SplitWelcomeSource
import dev.tarkan.titlemanager.minecraft.yaml.YamlReader
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlin.test.Test
import kotlin.test.assertEquals

class SplitWelcomeTest {
    @Test
    fun firstVisitAndWorldEntryUseIndependentSplitDefaults() {
        val titles = """{"title":"Home","firstJoin":{"enabled":false},"worlds":{"shop":{"delayMilliseconds":20}}}"""
        val bars = """{"title":"Ready","duration":20,"worlds":{}}"""
        for (reader in listOf(JsonReader::read, YamlReader::read)) {
            val title = SplitWelcomeSource(reader("titles", titles)).titles()
            val bar = SplitWelcomeSource(reader("bars", bars)).actionbars()
            assertEquals(false, title.firstJoin.enabled)
            assertEquals("Home", title.onJoin("home").title)
            assertEquals(20L, title.worlds.getValue("shop").delayMilliseconds)
            assertEquals("Welcome to My Server", title.onJoin("shop").title)
            assertEquals(null, bar.worlds["shop"])
            assertEquals("Ready", bar.onJoin("shop").title)
            assertEquals(TitleManagerDuration.ticks(20), bar.onJoin("shop").duration)
            assertEquals(null, bar.firstJoin.duration)
        }
    }
}
