package dev.tarkan.titlemanager.bukkit.announcer

import dev.tarkan.titlemanager.bukkit.configuration.AnnouncementEntry
import dev.tarkan.titlemanager.bukkit.configuration.AnnouncerEntryConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.ResolvedSchedule
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.extensions.splitTypedLineBreak
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.time.CountdownClock
import dev.tarkan.titlemanager.time.Timing
import dev.tarkan.titlemanager.time.TitleManagerDuration
import java.io.Closeable
import java.util.UUID
import kotlin.time.TimeMark
import org.bukkit.entity.Player
import org.bukkit.scheduler.BukkitTask

class AnnouncerService internal constructor(
    private val plugin: TitleManagerPlugin,
    manager: ConfigurationManager,
    private val playerContextManager: PlayerContextManager,
    private val displays: AnnouncementDisplays
) : Closeable {
    private val configuration = manager.announcerConfiguration
    private val schedules = manager.announcements.schedules
        .filterValues { it.enabled && it.messages.isNotEmpty() }

    private val active = linkedMapOf<String, Schedule>()
    private val direct = mutableListOf<Activation>()
    private var updateTask: BukkitTask? = null
    private var epoch: TimeMark = plugin.elapsedTimeSource.markNow()
    private var tick = 0L
    private fun now() = Moment(tick, epoch.elapsedNow().inWholeMilliseconds)

    private val tasks = mutableListOf<BukkitTask>()
    private val indexesByAnnouncement = mutableMapOf<String, Int>()

    fun start() {
        if (!configuration.enabled) {
            return
        }

        if (schedules.isNotEmpty()) {
            epoch = plugin.elapsedTimeSource.markNow()
            tick = 0L
            // One clock sample for the entire update, in YAML order even across clock types.
            schedules.mapValuesTo(active) { Schedule(it.value) }
            val initial = Moment(0L, 0L)
            active.values.forEach { it.update(initial) }
            startUpdates()
        }

        configuration.announcements
            .filterValues { it.titles.isNotEmpty() || it.actionbar.isNotEmpty() }
            .forEach { (name, announcement) ->
                val intervalTicks = announcement.interval * TICKS_PER_SECOND
                val task = plugin.server.scheduler.runTaskTimer(
                    plugin,
                    Runnable { sendAnnouncement(name, announcement) },
                    intervalTicks,
                    intervalTicks
                )

                tasks += task
            }
    }

    private fun startUpdates() {
        if (updateTask != null) return
        updateTask = plugin.server.scheduler.runTaskTimer(plugin, Runnable {
            tick++
            val now = now()
            active.values.forEach { it.update(now) }
            direct.removeAll { it.update(now) }
            if (active.isEmpty() && direct.isEmpty()) {
                updateTask?.cancel()
                updateTask = null
            }
        }, 1L, 1L)
    }

    // A schedule's update may run later in the same server tick as a Milestone.
    // Measure delays on the triggering clock so that tick never counts twice.
    internal inner class CountdownDelivery(private val clock: CountdownClock) {
        private val pending = mutableListOf<Activation>()
        private fun moment() = Moment(clock.serverTicks, clock.elapsedMillis)

        fun send(entry: AnnouncementEntry, playerId: UUID?) {
            val activation = if (playerId == null) {
                deliver(moment(), online(), AnnouncementAudience.Server, entry)
            } else {
                if (plugin.server.getPlayer(playerId)?.isOnline != true) return
                deliver(moment(), listOf(playerId), AnnouncementAudience.Personal(playerId), entry)
            }
            if (activation.hasPending) pending += activation
        }

        fun update() {
            if (pending.isEmpty()) return
            val now = moment()
            pending.removeAll { it.update(now) }
        }
    }

    internal fun broadcast(entry: AnnouncementEntry) = activate(entry, AnnouncementAudience.Server, online())

    internal fun broadcast(entry: AnnouncementEntry, players: Collection<Player>): AnnouncementActivation {
        val ids = players.asSequence().filter { it.isOnline }.map { it.uniqueId }.toSet()
        return activate(entry, AnnouncementAudience.Targeted(ids), ids)
    }

    internal fun send(entry: AnnouncementEntry, player: Player): AnnouncementActivation {
        val ids = if (player.isOnline) listOf(player.uniqueId) else emptyList()
        return activate(entry, AnnouncementAudience.Personal(player.uniqueId), ids)
    }

    private fun activate(
        entry: AnnouncementEntry,
        audience: AnnouncementAudience,
        recipients: Collection<UUID>
    ): AnnouncementActivation {
        if (recipients.isEmpty() && audience != AnnouncementAudience.Server) return AnnouncementActivation { false }
        val activation = deliver(now(), recipients, audience, entry)
        if (activation.hasPending) {
            direct += activation
            startUpdates()
        }
        return activation
    }

    private fun online() = plugin.server.onlinePlayers.asSequence().filter { it.isOnline }.map { it.uniqueId }.toList()

    internal class ScheduleReading(val paused: Boolean, val remaining: TitleManagerDuration)

    internal fun scheduleReadings(): Map<String, ScheduleReading> {
        val now = now()
        return active.mapValues { it.value.reading(now) }
    }

    /** Target the latest selection. Earlier activations and future starts remain independent. */
    fun cancel(name: String): Boolean = active[name]?.latest?.cancel() ?: false

    fun pause(name: String): Boolean = active[name]?.pause(now()) ?: false

    fun resume(name: String): Boolean = active[name]?.resume(now()) ?: false

    fun next(name: String): Boolean {
        val schedule = active[name] ?: return false
        schedule.next(now())
        return true
    }

    fun reset(name: String): Boolean {
        val schedule = active[name] ?: return false
        schedule.reset(now())
        return true
    }

    private class Moment(val ticks: Long, val millis: Long) {
        fun read(duration: TitleManagerDuration) = when (duration.clock) {
            TitleManagerDuration.Clock.TICKS -> ticks
            TitleManagerDuration.Clock.ELAPSED -> millis
        }
    }

    private class Pending(val delay: TitleManagerDuration, val show: () -> Unit)

    private class Activation(private val start: Moment) : AnnouncementActivation {
        private val pending = mutableListOf<Pending>()
        private val owned = mutableListOf<AutoCloseable>()
        private var cancelled = false
        val hasPending get() = pending.isNotEmpty()

        fun after(delay: TitleManagerDuration, show: () -> Unit) {
            if (delay.quantity == 0L) show() else pending += Pending(delay, show)
        }

        fun own(display: AutoCloseable?) {
            if (display != null) owned += display
        }

        override fun cancel(): Boolean {
            if (cancelled) return false
            cancelled = true
            pending.clear()
            owned.forEach(AutoCloseable::close)
            owned.clear()
            return true
        }

        fun update(now: Moment): Boolean {
            pending.removeAll { part ->
                val due = now.read(part.delay) - start.read(part.delay) >= part.delay.quantity
                if (due) part.show()
                due
            }
            return pending.isEmpty()
        }
    }

    private inner class Schedule(private val definition: ResolvedSchedule) {
        private var wait = definition.initialDelay
        private var remaining = wait.quantity
        private var paused = false
        private var started = Moment(0, 0)
        private val pending = mutableListOf<Activation>()
        var latest: Activation? = null
            private set
        private var index = 0

        private fun remainingAt(now: Moment) =
            if (paused) remaining else (remaining - (now.read(wait) - started.read(wait))).coerceAtLeast(0)

        fun reading(now: Moment): ScheduleReading {
            val left = remainingAt(now)
            return ScheduleReading(paused, when (wait.clock) {
                TitleManagerDuration.Clock.TICKS -> TitleManagerDuration.ticks(left)
                TitleManagerDuration.Clock.ELAPSED -> TitleManagerDuration.milliseconds(left)
            })
        }

        fun pause(now: Moment): Boolean {
            if (paused) return false
            remaining = remainingAt(now)
            paused = true
            return true
        }

        fun resume(now: Moment): Boolean {
            if (!paused) return false
            paused = false
            started = now
            return true
        }

        fun update(now: Moment) {
            if (pending.isNotEmpty()) pending.removeAll { it.update(now) }
            if (paused || now.read(wait) - started.read(wait) < remaining) return
            next(now)
        }

        private fun restart(now: Moment, delay: TitleManagerDuration) {
            wait = delay
            remaining = delay.quantity
            started = now
        }

        fun reset(now: Moment) {
            index = 0
            restart(now, definition.initialDelay)
            if (!paused && remaining == 0L) next(now)
        }

        fun next(now: Moment) {
            restart(now, definition.interval)
            if (plugin.server.onlinePlayers.isEmpty()) return
            val audience = online()
            if (audience.isEmpty()) return
            val activation = deliver(now, audience, AnnouncementAudience.Server, select())
            latest = activation
            if (activation.hasPending) pending += activation
        }

        private fun select(): AnnouncementEntry {
            val entry = definition.messages[index]
            index = (index + 1) % definition.messages.size
            return entry
        }
    }

    private fun deliver(
        now: Moment,
        recipients: Collection<UUID>,
        audience: AnnouncementAudience,
        entry: AnnouncementEntry
    ): Activation {
        val activation = Activation(now)
        fun each(show: (Player) -> Unit) {
            for (id in recipients) {
                val player = plugin.server.getPlayer(id)?.takeIf { it.isOnline } ?: continue
                show(player)
            }
        }
        val message = entry.message
        if (message.title != null || message.subtitle != null) {
            activation.after(message.delay) { each { activation.own(displays.title(it, message)) } }
        }
        message.actionbar?.let { bar ->
            activation.after(message.actionbarDelay) { each { activation.own(displays.actionbar(it, bar)) } }
        }
        message.bossBar?.let { bar ->
            activation.after(message.bossBarDelay) { activation.own(displays.bossBar(audience, bar)) }
        }
        if (entry.chat.isNotEmpty()) {
            activation.after(message.delay) { each { displays.chat(it, entry.chat) } }
        }
        return activation
    }

    private fun sendAnnouncement(name: String, announcement: AnnouncerEntryConfiguration) {
        val size = maxOf(announcement.titles.size, announcement.actionbar.size)
        if (size == 0) {
            return
        }

        val index = indexesByAnnouncement.getOrDefault(name, 0) % size
        indexesByAnnouncement[name] = index + 1

        plugin.server.onlinePlayers
            .filter { it.isOnline }
            .map(playerContextManager::getContext)
            .forEach { context ->
                announcement.titles.getOrNull(index)?.let { title ->
                    context.sendAnnouncementTitle(title, announcement.timing())
                }

                announcement.actionbar.getOrNull(index)?.let { actionbar ->
                    context.sendActionbar(actionbar, format = configuration.textFormat)
                }
            }
    }

    private fun PlayerContext.sendAnnouncementTitle(title: String, timing: Timing) {
        val parts = title.splitTypedLineBreak(2)
        val titlePart = parts.getOrElse(0) { "" }
        val subtitlePart = parts.getOrElse(1) { "" }

        when {
            titlePart.isNotEmpty() && subtitlePart.isNotEmpty() -> sendTitleAndSubtitle(titlePart, subtitlePart, timing, format = configuration.textFormat)
            titlePart.isNotEmpty() -> sendTitle(titlePart, timing, format = configuration.textFormat)
            subtitlePart.isNotEmpty() -> sendSubtitle(subtitlePart, timing, format = configuration.textFormat)
        }
    }

    private fun AnnouncerEntryConfiguration.timing(): Timing {
        return Timing(
            (timings.fadeIn * 50).toUInt(),
            (timings.stay * 50).toUInt(),
            (timings.fadeOut * 50).toUInt()
        )
    }

    override fun close() {
        updateTask?.cancel()
        updateTask = null
        direct.clear()
        tasks.forEach(BukkitTask::cancel)
        tasks.clear()
        active.clear()
        indexesByAnnouncement.clear()
    }

    private companion object {
        const val TICKS_PER_SECOND = 20L
    }
}
