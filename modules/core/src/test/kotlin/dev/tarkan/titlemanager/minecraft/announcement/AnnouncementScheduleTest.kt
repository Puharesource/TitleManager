package dev.tarkan.titlemanager.minecraft.announcement

import dev.tarkan.titlemanager.selection.SelectionEntry
import dev.tarkan.titlemanager.selection.SelectionStrategy
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AnnouncementScheduleTest {
    @Test
    fun `a stalled elapsed interval starts once and does not advance another schedule waiting for ticks`() {
        val entries = mutableListOf(SelectionEntry("one", "News"), SelectionEntry("two", "Sale"))
        val plan = AnnouncementSchedule(
            TitleManagerDuration.seconds(1),
            TitleManagerDuration.ticks(2),
            entries,
            SelectionStrategy.SEQUENTIAL,
            false,
            null,
        )
        entries.clear()
        val first = plan.start(AnnouncementTime(0, 0))
        val second = plan.start(AnnouncementTime(2, 100))
        val start = AnnouncementTime(2, 100)
        assertTrue(first.isDue(start))
        assertEquals("News", first.next(start, true)?.value)
        val late = AnnouncementTime(3, 5600)
        assertTrue(first.isDue(late))
        assertEquals("Sale", first.next(late, true)?.value)
        assertFalse(first.isDue(late))
        assertEquals(TitleManagerDuration.seconds(1), first.remaining(late))
        assertEquals(TitleManagerDuration.ticks(1), second.remaining(late))
        assertNull(second.next(late, false))
        assertEquals("News", second.next(late, true)?.value)
    }

    @Test
    fun `editing paused messages preserves time and starts the next choice with revised text`() {
        fun plan(second: String) = AnnouncementSchedule(
            TitleManagerDuration.ticks(10),
            TitleManagerDuration.ticks(0),
            listOf(SelectionEntry("one", "News"), SelectionEntry("two", second)),
            SelectionStrategy.SEQUENTIAL,
            false,
            null,
        )
        val start = AnnouncementTime(0, 0)
        val before = plan("Offer").start(start)
        before.next(start, true)
        before.pause(AnnouncementTime(4, 200))
        val reload = AnnouncementTime(30, 1500)
        val edited = plan("Sale").continueFrom(before, reload)
        assertFalse(edited.isDue(reload))
        assertEquals(TitleManagerDuration.ticks(6), edited.remaining(reload))
        edited.resume(reload)
        assertTrue(edited.isDue(AnnouncementTime(36, 1800)))
        assertEquals("Sale", edited.next(AnnouncementTime(36, 1800), true)?.value)
        val restarted = plan("Updated").start(reload, edited.history())
        assertEquals("News", restarted.next(reload, true)?.value)
    }
}
