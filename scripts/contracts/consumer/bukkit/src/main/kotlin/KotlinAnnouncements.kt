package consumer

import dev.tarkan.titlemanager.bukkit.api.TitleManager
import dev.tarkan.titlemanager.bukkit.api.announcement
import dev.tarkan.titlemanager.bukkit.api.announcementSchedule
import dev.tarkan.titlemanager.selection.SelectionEntry
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.entity.PlayerMock

fun checkAnnouncements(manager: TitleManager, player: PlayerMock) {
    val race = announcement(chat = listOf("Race"), delay = TitleManagerDuration.ticks(2))
    val options = announcementSchedule(
        TitleManagerDuration.minutes(5),
        listOf(SelectionEntry("race", race, 1.0)),
    )
    manager.announcements.register("events", options).use { schedule ->
        schedule.next()
        checkNotNull(MockBukkit.getMock()).scheduler.performTicks(2)
        check(player.nextMessage() == "Race")
    }
}
