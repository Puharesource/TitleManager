package dev.tarkan.titlemanager.minecraft.yaml

import dev.tarkan.titlemanager.minecraft.authoring.SplitWelcomeSource
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlin.test.Test
import kotlin.test.assertEquals

class SplitWelcomeTest {
    @Test
    fun firstVisitAndWorldEntryUseIndependentSplitDefaults() {
        val titles = "title: Home\nfirstJoin: {enabled: false}\nworlds: {shop: {delayMilliseconds: 20}}"
        val bars = "title: Ready\nduration: 20\nworlds: {}"
        val title = SplitWelcomeSource(YamlReader.read("titles.yml", titles)).titles()
        val bar = SplitWelcomeSource(YamlReader.read("bars.yml", bars)).actionbars()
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
