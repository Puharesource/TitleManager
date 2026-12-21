package dev.tarkan.titlemanager.minecraft.hud.welcome

import dev.tarkan.titlemanager.selection.SelectionEntry
import dev.tarkan.titlemanager.selection.SelectionStrategy
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class WelcomeTest {
    @Test
    fun `a disconnected visit rejects late visibility and drops remaining deadlines`() {
        val welcome = Welcome(listOf(SelectionEntry("intro", "Hello")), SelectionStrategy.SEQUENTIAL, true)
        val visit = assertNotNull(
            welcome.select(null, null) { _, part ->
                if (part == WelcomePart.BOSS_BAR) TitleManagerDuration.ticks(1) else TitleManagerDuration.seconds(2)
            },
        )
        val started = mutableListOf<WelcomePart>()
        visit.advance(1, 50) { _, part -> started += part }
        visit.close()
        assertNull(visit.delivered())
        assertFalse(visit.advance(2, 3000) { _, part -> started += part })
        assertEquals(listOf(WelcomePart.BOSS_BAR), started)
    }

    @Test
    fun `one eligible variant follows both clocks and only the first visible part advances history`() {
        val welcome = Welcome(
            listOf(SelectionEntry("bar", "Hidden"), SelectionEntry("intro", "Hello"), SelectionEntry("news", "Next")),
            SelectionStrategy.SEQUENTIAL,
            true,
        )
        val eligibility = WelcomeEligibility<String> { entry, part ->
            when {
                entry.id == "bar" -> null
                part == WelcomePart.TITLE -> TitleManagerDuration.ticks(8)
                else -> TitleManagerDuration.milliseconds(300)
            }
        }
        val visit = assertNotNull(welcome.select(null, null, eligibility))
        val requests = mutableListOf<String>()
        val send = WelcomeDelivery<String> { message, part -> requests += "$message $part" }
        visit.advance(3, 250, send)
        assertNull(visit.delivered())
        assertEquals(emptyList(), requests)
        visit.advance(4, 750, send)
        assertEquals(listOf("Hello ACTIONBAR", "Hello BOSS_BAR"), requests)
        val saved = assertNotNull(visit.delivered())
        assertEquals("intro", saved.previousId)
        visit.advance(8, 950, send)
        assertEquals(listOf("Hello ACTIONBAR", "Hello BOSS_BAR", "Hello TITLE"), requests)
        assertNull(visit.delivered())
        assertEquals("news", welcome.select(saved, null, eligibility)?.id)
    }
}
