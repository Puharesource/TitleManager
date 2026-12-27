package dev.tarkan.titlemanager.minecraft.platform

import dev.tarkan.titlemanager.engine.text.richText
import dev.tarkan.titlemanager.minecraft.hud.title.ActiveTitle
import dev.tarkan.titlemanager.minecraft.hud.title.Title
import kotlin.test.Test
import kotlin.test.assertEquals

class TitleTest {
    @Test
    fun seekAcrossTheFadeAndExpiryWithoutTicking() {
        val run = ActiveTitle(Title(richText("Go"), null, 2, 5, 4), 10)
        assertEquals(0.0, run.opacityAt(9))
        assertEquals(0.5, run.opacityAt(11))
        assertEquals(1.0, run.opacityAt(15))
        assertEquals(0.25, run.opacityAt(20))
        assertEquals(0.0, run.opacityAt(21))
        assertEquals(0.75, run.opacityAt(18))
    }
}
