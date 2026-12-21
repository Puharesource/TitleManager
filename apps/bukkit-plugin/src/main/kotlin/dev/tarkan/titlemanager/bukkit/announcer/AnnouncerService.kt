package dev.tarkan.titlemanager.bukkit.announcer

import dev.tarkan.titlemanager.bukkit.api.Announcement
import dev.tarkan.titlemanager.bukkit.api.AnnouncementActivation
import dev.tarkan.titlemanager.bukkit.api.AnnouncementScheduleHandle
import dev.tarkan.titlemanager.bukkit.api.AnnouncementScheduleOptions
import dev.tarkan.titlemanager.bukkit.api.Announcements
import dev.tarkan.titlemanager.bukkit.configuration.AnnouncementEntry
import dev.tarkan.titlemanager.bukkit.configuration.AnnouncerEntryConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.context.Audience
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.extensions.splitTypedLineBreak
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.selection.SelectionEntry
import dev.tarkan.titlemanager.selection.SelectionHistory
import dev.tarkan.titlemanager.selection.SelectionStrategy
import dev.tarkan.titlemanager.selection.TitleManagerSelector
import dev.tarkan.titlemanager.time.CountdownClock
import dev.tarkan.titlemanager.time.Timing
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitTask
import java.io.Closeable
import java.util.UUID
import java.util.WeakHashMap
import kotlin.time.TimeMark

class AnnouncerService internal constructor(
    private val plugin: TitleManagerPlugin,
    manager: ConfigurationManager,
    private var playerContextManager: PlayerContextManager,
    private var displays: AnnouncementDisplays,
) : Closeable {
    private var catalog = manager.announcements
    private var configuration = manager.announcerConfiguration

    private val store = AnnouncementHistoryStore(plugin.dataFolder.toPath(), plugin.logger)
    private var starting = true
    private val active = linkedMapOf<String, Schedule>()
    private val registrations = linkedSetOf<Registration>()
    private val direct = mutableListOf<Activation>()
    private var updateTask: BukkitTask? = null
    private var closed = false
    private val epoch: TimeMark = plugin.elapsedTimeSource.markNow()
    private var tick = 0L
    private fun now() = Moment(tick, epoch.elapsedNow().inWholeMilliseconds)

    private val tasks = mutableListOf<BukkitTask>()
    private val indexesByAnnouncement = mutableMapOf<String, Int>()

    fun start() {
        // Rebuild in file order. Dropped schedules stop updating without closing visible displays.
        val previous = active.toMap()
        active.clear()
        val saved = if (starting && configuration.enabled && catalog.schedules.values.any { it.persistSelection }) {
            store.load()
        } else {
            emptyMap()
        }
        starting = false
        if (!configuration.enabled) {
            return
        }

        val schedules = catalog.schedules.filterValues { it.enabled && it.messages.isNotEmpty() }
        if (schedules.isNotEmpty()) {
            // One clock sample for the entire update, in YAML order even across clock types.
            schedules.mapValuesTo(active) { (id, definition) ->
                val counts = definition.messages.groupingBy { it.id }.eachCount()
                Schedule(
                    id,
                    definition.interval,
                    definition.initialDelay,
                    definition.messages.mapIndexed { index, message ->
                        val entryId = message.id?.takeIf { counts[it] == 1 } ?: "#${index + 1}"
                        SelectionEntry(entryId, message, message.weight)
                    },
                    definition.selection,
                    definition.avoidRepeats,
                    plugin.announcementSeed(id),
                    warned = true, // Configuration warnings are reported at load time.
                )
            }
            val initial = now()
            active.forEach { (id, schedule) ->
                val old = previous[id]
                if (old != null) {
                    schedule.restore(old, initial)
                } else {
                    schedule.reset(initial, saved[id]?.takeIf { schedules.getValue(id).persistSelection })
                }
            }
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
                    intervalTicks,
                )

                tasks += task
            }
    }

    private fun startUpdates() {
        if (updateTask != null) return
        updateTask = plugin.server.scheduler.runTaskTimer(
            plugin,
            Runnable {
                tick++
                val now = now()
                active.values.forEach { it.update(now) }
                registrations.forEach { it.schedule.update(now) }
                direct.removeAll { it.update(now) }
                if (active.isEmpty() && registrations.isEmpty() && direct.isEmpty()) {
                    updateTask?.cancel()
                    updateTask = null
                }
            },
            1L,
            1L,
        )
    }

    // A schedule's update may run later in the same server tick as a Milestone.
    // Measure delays on the triggering clock so that tick never counts twice.
    internal inner class CountdownDelivery(private val clock: CountdownClock, private val format: TextFormat) {
        private val pending = mutableListOf<Activation>()
        private fun moment() = Moment(clock.serverTicks, clock.elapsedMillis)

        fun send(entry: AnnouncementEntry, playerId: UUID?) {
            val output = displays.countdown(entry, format)
            val activation = if (playerId == null) {
                deliver(moment(), online(), Audience.Server, entry, displays = output)
            } else {
                if (plugin.server.getPlayer(playerId)?.isOnline != true) return
                deliver(moment(), listOf(playerId), Audience.Personal(playerId), entry, displays = output)
            }
            if (activation.hasPending) pending += activation
        }

        fun update() {
            if (pending.isEmpty()) return
            val now = moment()
            pending.removeAll { it.update(now) }
        }
    }

    // Keep at most one handle per player and display, even for indefinitely repeating schedules.
    private enum class Part { TITLE, SUBTITLE, ACTIONBAR }
    private class Display(val owner: Plugin, private var handle: AutoCloseable?) : AutoCloseable {
        override fun close() {
            val current = handle
            handle = null
            current?.close()
        }
    }

    private val visible = WeakHashMap<Player, MutableMap<Part, Display>>()

    internal fun release(owner: Plugin) {
        registrations.filter { it.owner === owner }.forEach { it.close() }
        direct.removeAll { activation ->
            if (activation.owner === owner) activation.cancel()
            activation.owner === owner
        }
        visible.values.forEach { parts ->
            parts.values.removeAll { display ->
                if (display.owner === owner) display.close()
                display.owner === owner
            }
        }
    }

    private fun checkOwner(owner: Plugin) {
        check(!closed) { "TitleManager has shut down" }
        check(plugin.server.isPrimaryThread) { "Use Announcements on the Bukkit main thread" }
        require(owner.isEnabled && owner.server === plugin.server) { "Expected an enabled plugin on this server" }
    }

    private inner class Registration(
        override val owner: Plugin,
        override val id: String,
        val schedule: Schedule,
        val messages: List<SelectionEntry<Announcement>>,
    ) : AnnouncementScheduleHandle {
        override var isClosed = false
            private set
        private fun current(): Moment {
            check(!isClosed) { "Announcement schedule '$id' is closed" }
            checkOwner(owner)
            return now()
        }

        override val isPaused get() = schedule.reading(current()).paused
        override val remaining get() = schedule.reading(current()).remaining
        override fun pause() = schedule.pause(current())
        override fun resume() = schedule.resume(current())
        override fun next() = schedule.next(current())
        override fun close() {
            if (isClosed) return
            isClosed = true
            registrations.remove(this)
            schedule.discardPending()
        }
    }

    private fun resolveEntries(messages: List<SelectionEntry<Announcement>>) = messages.map {
        SelectionEntry(it.id, catalog.resolve(it.value), it.weight)
    }

    internal fun forOwner(owner: Plugin): Announcements = object : Announcements {
        override val schedules: Map<String, AnnouncementScheduleHandle>
            get() = registrations.filter { it.owner === owner }.associateBy { it.id }

        override fun register(id: String, options: AnnouncementScheduleOptions): AnnouncementScheduleHandle {
            checkOwner(owner)
            require(id.isNotBlank() && id.none(Char::isWhitespace)) { "Invalid Announcement schedule name '$id'" }
            require(options.interval.quantity > 0) { "Announcement schedule '$id' needs a positive interval" }
            require(options.messages.isNotEmpty()) { "Announcement schedule '$id' needs messages" }
            val ids = mutableSetOf<String>()
            val messages = options.messages.toList()
            messages.forEach {
                require(it.id.isNotBlank() && ids.add(it.id)) {
                    "Announcement schedule '$id' needs unique nonblank message IDs, found '${it.id}'"
                }
            }
            val schedule = Schedule(
                id,
                options.interval,
                options.initialDelay,
                resolveEntries(messages),
                options.selection,
                options.avoidRepeats,
                options.seed,
                owner,
            )
            registrations.firstOrNull { it.owner === owner && it.id == id }?.close()
            val handle = Registration(owner, id, schedule, messages)
            registrations += handle
            schedule.reset(now())
            startUpdates()
            return handle
        }

        private fun resolve(message: Announcement): AnnouncementEntry {
            checkOwner(owner)
            return catalog.resolve(message)
        }

        override fun send(player: Player, message: Announcement) = send(resolve(message), player, owner)
        override fun send(players: Collection<Player>, message: Announcement) = broadcast(resolve(message), players, owner)
        override fun broadcast(message: Announcement) = broadcast(resolve(message), owner)
    }

    internal fun broadcast(entry: AnnouncementEntry, owner: Plugin = plugin) = activate(entry, Audience.Server, online(), owner)

    internal fun broadcast(entry: AnnouncementEntry, players: Collection<Player>, owner: Plugin = plugin): AnnouncementActivation {
        val ids = players.asSequence().filter { it.isOnline }.map { it.uniqueId }.toSet()
        return activate(entry, Audience.Targeted(ids), ids, owner)
    }

    internal fun send(entry: AnnouncementEntry, player: Player, owner: Plugin = plugin): AnnouncementActivation {
        val ids = if (player.isOnline) listOf(player.uniqueId) else emptyList()
        return activate(entry, Audience.Personal(player.uniqueId), ids, owner)
    }

    private fun activate(
        entry: AnnouncementEntry,
        audience: Audience,
        recipients: Collection<UUID>,
        owner: Plugin,
    ): AnnouncementActivation {
        if (recipients.isEmpty() && audience != Audience.Server) return AnnouncementActivation { false }
        val activation = deliver(now(), recipients, audience, entry, owner)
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

    private class Activation(private val start: Moment, val owner: Plugin) : AnnouncementActivation {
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

    private inner class Schedule(
        private val id: String,
        private val interval: TitleManagerDuration,
        private val initialDelay: TitleManagerDuration,
        var entries: List<SelectionEntry<AnnouncementEntry>>,
        private val strategy: SelectionStrategy = SelectionStrategy.SEQUENTIAL,
        private val avoidRepeats: Boolean = false,
        private val seed: Long? = null,
        private val owner: Plugin = plugin,
        private var warned: Boolean = false,
    ) {
        private var wait = initialDelay
        private var remaining = wait.quantity
        private var paused = false
        private var started = Moment(0, 0)
        private val pending = mutableListOf<Activation>()
        var latest: Activation? = null
            private set
        private fun newSelector(): TitleManagerSelector<AnnouncementEntry> = if (seed == null) {
            TitleManagerSelector(strategy, avoidRepeats)
        } else {
            TitleManagerSelector(strategy, avoidRepeats, seed)
        }
        private lateinit var selector: TitleManagerSelector<AnnouncementEntry>

        fun discardPending() {
            pending.clear()
            latest = null
        }

        private fun remainingAt(now: Moment) = if (paused) remaining else (remaining - (now.read(wait) - started.read(wait))).coerceAtLeast(0)

        fun reading(now: Moment): ScheduleReading {
            val left = remainingAt(now)
            return ScheduleReading(
                paused,
                when (wait.clock) {
                    TitleManagerDuration.Clock.TICKS -> TitleManagerDuration.ticks(left)
                    TitleManagerDuration.Clock.ELAPSED -> TitleManagerDuration.milliseconds(left)
                },
            )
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

        fun restore(previous: Schedule, now: Moment) {
            selector = newSelector()
            selector.restore(previous.history(), entries)
            paused = previous.paused
            pending += previous.pending
            latest = previous.latest
            if (interval == previous.interval) {
                wait = previous.wait
                remaining = previous.remaining
                started = previous.started
            } else {
                restart(now, interval)
            }
        }

        fun history() = selector.snapshot()

        fun reset(now: Moment, history: SelectionHistory? = null) {
            selector = newSelector()
            if (history != null) selector.restore(history, entries)
            restart(now, initialDelay)
            if (!paused && remaining == 0L) next(now)
        }

        fun next(now: Moment) {
            restart(now, interval)
            if (plugin.server.onlinePlayers.isEmpty()) return
            val audience = online()
            if (audience.isEmpty()) return
            val activation = deliver(now, audience, Audience.Server, select(), owner)
            latest = activation
            if (activation.hasPending) pending += activation
        }

        private fun select(): AnnouncementEntry {
            val choice = checkNotNull(selector.select(entries))
            choice.commit()
            if (!warned) {
                choice.warning?.let {
                    warned = true
                    owner.logger.warning("Announcement schedule '$id': ${it.message}")
                }
            }
            return choice.value
        }
    }

    private fun deliver(
        now: Moment,
        recipients: Collection<UUID>,
        audience: Audience,
        entry: AnnouncementEntry,
        owner: Plugin = plugin,
        displays: AnnouncementDisplays = this.displays,
    ): Activation {
        val activation = Activation(now, owner)
        fun track(player: Player, part: Part, handle: AutoCloseable?) {
            if (handle == null) return
            if (owner === plugin) return activation.own(handle)
            val display = Display(owner, handle)
            visible.getOrPut(player) { mutableMapOf() }[part] = display
            activation.own(display)
        }
        fun each(show: (Player) -> Unit) {
            for (id in recipients) {
                val player = plugin.server.getPlayer(id)?.takeIf { it.isOnline } ?: continue
                show(player)
            }
        }
        val message = entry.message
        if (message.title != null || message.subtitle != null) {
            val part = if (message.title == null) Part.SUBTITLE else Part.TITLE
            activation.after(message.delay) { each { track(it, part, displays.title(it, message)) } }
        }
        message.actionbar?.let { bar ->
            activation.after(message.actionbarDelay) { each { track(it, Part.ACTIONBAR, displays.actionbar(it, bar)) } }
        }
        message.bossBar?.let { bar ->
            activation.after(message.bossBarDelay) { activation.own(displays.bossBar(audience, bar, owner)) }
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

    private fun AnnouncerEntryConfiguration.timing(): Timing = Timing(
        (timings.fadeIn * 50).toUInt(),
        (timings.stay * 50).toUInt(),
        (timings.fadeOut * 50).toUInt(),
    )

    // Keep plugin handles, clocks and in-flight activations alive across a successful reload.
    internal fun detach() {
        direct.removeAll { it.owner === plugin }
        tasks.forEach(BukkitTask::cancel)
        tasks.clear()
        indexesByAnnouncement.clear()
    }

    internal fun attach(manager: ConfigurationManager, contexts: PlayerContextManager, displays: AnnouncementDisplays) {
        if (!manager.advancedConfiguration.usingConfig) active.clear()
        catalog = manager.announcements
        configuration = manager.announcerConfiguration
        playerContextManager = contexts
        this.displays = displays
        for (registration in registrations.toList()) {
            try {
                registration.schedule.entries = resolveEntries(registration.messages)
            } catch (error: IllegalArgumentException) {
                registration.close()
                registration.owner.logger.warning("Removed Announcement schedule '${registration.id}': ${error.message}")
            }
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        if (!starting) {
            val persisted = active.filterKeys { catalog.schedules.getValue(it).persistSelection }
            store.save(persisted.mapValues { it.value.history() })
        }
        detach()
        active.clear()
        updateTask?.cancel()
        updateTask = null
        registrations.toList().forEach { it.close() }
        direct.forEach { it.cancel() }
        direct.clear()
        visible.clear()
    }

    private companion object {
        const val TICKS_PER_SECOND = 20L
    }
}
