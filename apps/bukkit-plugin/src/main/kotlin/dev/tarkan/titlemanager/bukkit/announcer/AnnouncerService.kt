package dev.tarkan.titlemanager.bukkit.announcer

import dev.tarkan.titlemanager.bukkit.configuration.AnnouncementEntry
import dev.tarkan.titlemanager.bukkit.configuration.AnnouncerEntryConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.DisplayMessage
import dev.tarkan.titlemanager.bukkit.configuration.ResolvedSchedule
import dev.tarkan.titlemanager.bukkit.context.ActionbarLifetime
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.extensions.splitTypedLineBreak
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.time.Timing
import dev.tarkan.titlemanager.time.TitleManagerDuration
import java.io.Closeable
import kotlin.time.TimeMark
import org.bukkit.entity.Player
import org.bukkit.scheduler.BukkitTask

class AnnouncerService(
    private val plugin: TitleManagerPlugin,
    manager: ConfigurationManager,
    private val playerContextManager: PlayerContextManager
) : Closeable {
    private val configuration = manager.announcerConfiguration
    private val schedules = manager.announcements.schedules
        .filterValues { it.enabled && it.messages.isNotEmpty() }

    private val active = linkedMapOf<String, Schedule>()
    private lateinit var epoch: TimeMark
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
            tasks += plugin.server.scheduler.runTaskTimer(plugin, Runnable {
                tick++
                val now = now()
                active.values.forEach { it.update(now) }
            }, 1L, 1L)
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

    private class Pending(val start: Moment, val delay: TitleManagerDuration, val show: () -> Unit)

    private inner class Schedule(private val definition: ResolvedSchedule) {
        private var wait = definition.initialDelay
        private var remaining = wait.quantity
        private var paused = false
        private var started = Moment(0, 0)
        private val pending = mutableListOf<Pending>()
        private var index = 0

        fun pause(now: Moment): Boolean {
            if (paused) return false
            remaining = (remaining - (now.read(wait) - started.read(wait))).coerceAtLeast(0)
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
            if (pending.isNotEmpty()) pending.removeAll { part ->
                val due = now.read(part.delay) - part.start.read(part.delay) >= part.delay.quantity
                if (due) part.show()
                due
            }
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
            val online = plugin.server.onlinePlayers
            if (online.isEmpty()) return
            val audience = online.filter { it.isOnline }
            if (audience.isEmpty()) return
            deliver(now, audience, select().message)
        }

        private fun select(): AnnouncementEntry {
            val entry = definition.messages[index]
            index = (index + 1) % definition.messages.size
            return entry
        }

        private fun deliver(now: Moment, audience: List<Player>, message: DisplayMessage) {
            fun after(delay: TitleManagerDuration, display: (PlayerContext) -> Unit) {
                val show = {
                    for (player in audience) {
                        if (player.isOnline) display(playerContextManager.getContext(player))
                    }
                }
                if (delay.quantity == 0L) show() else pending += Pending(now, delay, show)
            }
            if (message.title != null || message.subtitle != null) {
                after(message.delay) { showTitle(it, message) }
            }
            message.actionbar?.let { bar ->
                val lifetime = bar.duration?.let { ActionbarLifetime.Timed(it) } ?: ActionbarLifetime.Native
                after(message.actionbarDelay) {
                    it.sendActionbar(bar.text, format = configuration.textFormat, lifetime = lifetime)
                }
            }
        }
    }

    private fun showTitle(context: PlayerContext, message: DisplayMessage) {
        val timing = message.timings.clientTiming()
        val format = configuration.textFormat
        when {
            message.title != null && message.subtitle != null ->
                context.sendTitleAndSubtitle(message.title, message.subtitle, timing, exactTiming = true, format = format)
            message.title != null -> context.sendTitle(message.title, timing, exactTiming = true, format = format)
            message.subtitle != null -> context.sendSubtitle(message.subtitle, timing, exactTiming = true, format = format)
        }
    }

    internal fun preview(player: Player, message: DisplayMessage) {
        fun show() = showTitle(playerContextManager.getContext(player), message)
        val delay = message.delay
        if (delay.quantity == 0L) return show()
        val start = plugin.elapsedTimeSource.markNow()
        var ticks = 0L
        lateinit var task: BukkitTask
        task = plugin.server.scheduler.runTaskTimer(plugin, Runnable {
            val elapsed = when (delay.clock) {
                TitleManagerDuration.Clock.TICKS -> ++ticks
                TitleManagerDuration.Clock.ELAPSED -> start.elapsedNow().inWholeMilliseconds
            }
            if (!player.isOnline || elapsed >= delay.quantity) {
                task.cancel()
                tasks.remove(task)
                if (player.isOnline) show()
            }
        }, 1L, 1L)
        tasks += task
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
        tasks.forEach(BukkitTask::cancel)
        tasks.clear()
        active.clear()
        indexesByAnnouncement.clear()
    }

    private companion object {
        const val TICKS_PER_SECOND = 20L
    }
}
