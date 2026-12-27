package dev.tarkan.titlemanager.bukkit.api

import dev.tarkan.titlemanager.selection.SelectionEntry
import dev.tarkan.titlemanager.selection.SelectionStrategy
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.util.Collections

/**
 * Compose a message or override fields of a configured [reference]. [bossBar] names a Boss bar
 * definition. Element delays are relative to activation and default to [delay].
 */
class Announcement @JvmOverloads constructor(
    val title: String? = null,
    val subtitle: String? = null,
    val actionbar: String? = null,
    val bossBar: String? = null,
    chat: List<String>? = null,
    val delay: TitleManagerDuration? = null,
    val actionbarDelay: TitleManagerDuration? = null,
    val bossBarDelay: TitleManagerDuration? = null,
    val reference: String? = null,
) {
    val chat: List<String>? = chat?.let { Collections.unmodifiableList(it.toList()) }

    companion object {
        @JvmStatic fun named(id: String) = Announcement(reference = id)
    }
}

/** One delivery, including delayed parts. Cancellation never recalls chat or clears newer displays. */
fun interface AnnouncementActivation : AutoCloseable {
    fun cancel(): Boolean
    override fun close() {
        cancel()
    }
}

/** One complete message is chosen for every start with online players. */
class AnnouncementScheduleOptions @JvmOverloads constructor(
    val interval: TitleManagerDuration,
    messages: List<SelectionEntry<Announcement>>,
    val initialDelay: TitleManagerDuration = interval,
    val selection: SelectionStrategy = SelectionStrategy.SEQUENTIAL,
    val avoidRepeats: Boolean = false,
    val seed: Long? = null,
) {
    val messages: List<SelectionEntry<Announcement>> = Collections.unmodifiableList(messages.toList())
}

/** Closing removes this registration and discards all pending parts. */
interface AnnouncementScheduleHandle : AutoCloseable {
    val owner: Plugin
    val id: String
    val isClosed: Boolean
    val isPaused: Boolean
    val remaining: TitleManagerDuration

    fun pause(): Boolean
    fun resume(): Boolean

    /** Deliver the next choice immediately and restart the interval, preserving pause state. */
    fun next()
}

/** Announcements belonging to one enabled plugin. Use on the Bukkit main thread. */
interface Announcements {
    /** A snapshot containing just this plugin's registrations. */
    val schedules: Map<String, AnnouncementScheduleHandle>

    /** Replace the owner's previous schedule with this identifier, if any. */
    fun register(id: String, options: AnnouncementScheduleOptions): AnnouncementScheduleHandle

    fun send(player: Player, id: String) = send(player, Announcement.named(id))
    fun send(players: Collection<Player>, id: String) = send(players, Announcement.named(id))
    fun broadcast(id: String) = broadcast(Announcement.named(id))

    fun send(player: Player, message: Announcement): AnnouncementActivation
    fun send(players: Collection<Player>, message: Announcement): AnnouncementActivation
    fun broadcast(message: Announcement): AnnouncementActivation
}
