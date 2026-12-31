package dev.tarkan.titlemanager.bukkit.api

import dev.tarkan.titlemanager.bukkit.api.internal.api
import dev.tarkan.titlemanager.selection.SelectionEntry
import dev.tarkan.titlemanager.selection.SelectionStrategy
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.entity.Player

/** Use the installed backend on the server thread, even with automatic schedules disabled. */
class InstalledAnnouncements internal constructor(private val manager: TitleManager) : Announcements {
    private val current get() = manager.api.announcements(manager.owner)

    override val schedules get() = current.schedules

    override fun register(id: String, options: AnnouncementScheduleOptions) = current.register(id, options)

    override fun send(player: Player, message: Announcement) = current.send(player, message)

    override fun send(players: Collection<Player>, message: Announcement) = current.send(players, message)

    override fun broadcast(message: Announcement) = current.broadcast(message)
}

/** Compose a reusable message. Omitted fields inherit from [reference] when supplied. */
fun announcement(
    title: String? = null,
    subtitle: String? = null,
    actionbar: String? = null,
    bossBar: String? = null,
    chat: List<String>? = null,
    delay: TitleManagerDuration? = null,
    actionbarDelay: TitleManagerDuration? = null,
    bossBarDelay: TitleManagerDuration? = null,
    reference: String? = null,
) = Announcement(title, subtitle, actionbar, bossBar, chat, delay, actionbarDelay, bossBarDelay, reference)

/** Register the same options more than once for independent clocks and selection histories. */
fun announcementSchedule(
    interval: TitleManagerDuration,
    messages: List<SelectionEntry<Announcement>>,
    initialDelay: TitleManagerDuration = interval,
    selection: SelectionStrategy = SelectionStrategy.SEQUENTIAL,
    avoidRepeats: Boolean = false,
    seed: Long? = null,
) = AnnouncementScheduleOptions(interval, messages, initialDelay, selection, avoidRepeats, seed)
