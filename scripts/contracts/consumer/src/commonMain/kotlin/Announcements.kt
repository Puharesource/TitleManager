import dev.tarkan.titlemanager.minecraft.announcement.AnnouncementSchedule
import dev.tarkan.titlemanager.minecraft.announcement.AnnouncementTime
import dev.tarkan.titlemanager.selection.SelectionEntry
import dev.tarkan.titlemanager.selection.SelectionStrategy
import dev.tarkan.titlemanager.time.TitleManagerDuration

fun replayAnnouncements() {
    val plan = AnnouncementSchedule(
        TitleManagerDuration.seconds(30),
        TitleManagerDuration.ticks(0),
        listOf(SelectionEntry("one", "News"), SelectionEntry("two", "Gate")),
        SelectionStrategy.SEQUENTIAL,
        false,
        null,
    )
    val now = AnnouncementTime(0, 0)
    val first = plan.start(now)
    val second = plan.start(now)
    check(first.next(now, true)?.value == "News")
    val late = AnnouncementTime(10, 70_000)
    check(first.isDue(late))
    check(first.next(late, true)?.value == "Gate")
    check(!first.isDue(late))
    check(second.next(late, true)?.value == "News")
}
