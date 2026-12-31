package dev.tarkan.titlemanager.bukkit.announcer

import dev.tarkan.titlemanager.bukkit.api.Announcement
import dev.tarkan.titlemanager.bukkit.api.AnnouncementActivation
import dev.tarkan.titlemanager.bukkit.api.AnnouncementScheduleHandle
import dev.tarkan.titlemanager.bukkit.api.AnnouncementScheduleOptions
import dev.tarkan.titlemanager.bukkit.api.Announcements
import dev.tarkan.titlemanager.bukkit.configuration.AnnouncementEntry
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.context.Audience
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.extensions.splitTypedLineBreak
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.minecraft.announcement.AnnouncementRun
import dev.tarkan.titlemanager.minecraft.announcement.AnnouncementSchedule
import dev.tarkan.titlemanager.minecraft.announcement.AnnouncementTime
import dev.tarkan.titlemanager.minecraft.authoring.LegacyAnnouncement
import dev.tarkan.titlemanager.selection.SelectionEntry
import dev.tarkan.titlemanager.selection.SelectionHistory
import dev.tarkan.titlemanager.time.CountdownClock
import dev.tarkan.titlemanager.time.Timing
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitTask
import java.io.Closeable
import java.lang.ref.WeakReference
import java.util.UUID
import java.util.WeakHashMap

class AnnouncerService internal constructor(
    private val plugin: TitleManagerPlugin,
    manager: ConfigurationManager,
    private var playerContextManager: PlayerContextManager,
    private var displays: AnnouncementDisplays,
) : Closeable {
    private var catalog = manager.announcements
    private var configuration = manager.announcerConfiguration

    private var store: AnnouncementHistoryStore? = null
    private val active = linkedMapOf<String, Schedule>()
    private val registrations = linkedSetOf<Registration>()
    private val direct = mutableListOf<Activation>()
    private var updateTask: BukkitTask? = null
    private var closed = false
    private val epoch: Long = plugin.nanoTime()
    private var tick = 0L
    private fun now() = AnnouncementTime(tick, plugin.elapsedMillisSince(epoch))

    private val tasks = mutableListOf<BukkitTask>()
    private val indexesByAnnouncement = mutableMapOf<String, Int>()

    fun start() {
        // Rebuild in file order. Dropped schedules stop updating without closing visible displays.
        val previous = active.toMap()
        active.clear()
        val persistent = catalog.schedules.filterValues { it.persistSelection }.keys
        if (persistent.isNotEmpty() && store == null) {
            store = AnnouncementHistoryStore(plugin.dataFolder, plugin.logger, persistent, plugin.saves)
        }
        store?.retain(persistent)
        if (!configuration.enabled) {
            return
        }

        val schedules = catalog.schedules.filterValues { it.enabled && it.messages.isNotEmpty() }
        if (schedules.isNotEmpty()) {
            // One clock sample for the entire update, in YAML order even across clock types.
            schedules.mapValuesTo(active) { (id, definition) ->
                val counts = definition.messages.groupingBy { it.id }.eachCount()
                val entries = definition.messages.mapIndexed { index, message ->
                    val entryId = message.id?.takeIf { counts[it] == 1 } ?: "#${index + 1}"
                    SelectionEntry(entryId, message, message.weight)
                }
                Schedule(
                    id,
                    AnnouncementSchedule(
                        definition.interval,
                        definition.initialDelay,
                        entries,
                        definition.selection,
                        definition.avoidRepeats,
                        plugin.announcementSeed(id),
                    ),
                    historyStore = if (definition.persistSelection) store else null,
                    warned = true, // Configuration warnings are reported at load time.
                )
            }
            val initial = now()
            active.forEach { (id, schedule) ->
                val old = previous[id]
                if (old != null) {
                    schedule.restore(old, initial)
                } else {
                    schedule.reset(initial, if (id in persistent) store?.load(id) else null)
                }
            }
            startUpdates()
        }

        startLegacy()
    }

    // The legacy Announcer explicitly restarts at the first entry after a full interval.
    internal fun restartLegacy() {
        stopLegacy()
        if (configuration.enabled) startLegacy()
    }

    private fun startLegacy() {
        configuration.announcements
            .filterValues { it.titles.isNotEmpty() || it.actionbar.isNotEmpty() }
            .forEach { (name, announcement) ->
                val intervalTicks = announcement.intervalTicks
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
                stopIfIdle()
            },
            1L,
            1L,
        )
    }

    private fun stopIfIdle() {
        if (active.isEmpty() && registrations.isEmpty() && direct.isEmpty()) {
            updateTask?.cancel()
            updateTask = null
        }
    }

    // A schedule's update may run later in the same server tick as a Milestone.
    // Measure delays on the triggering clock so that tick never counts twice.
    internal inner class CountdownDelivery(private val clock: CountdownClock) {
        private val pending = mutableListOf<Activation>()
        val hasPending get() = pending.isNotEmpty()
        private fun moment() = AnnouncementTime(clock.serverTicks, clock.elapsedMillis)

        fun send(entry: AnnouncementEntry, playerId: UUID?, format: TextFormat) {
            val output = displays.countdown(entry, format)
            val activation = if (playerId == null) {
                deliver(moment(), online(), Audience.Server, entry, milestone = output)
            } else {
                val player = plugin.server.getPlayer(playerId)?.takeIf { it.isOnline } ?: return
                deliver(moment(), listOf(player), Audience.Personal(playerId), entry, milestone = output)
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
        val options: AnnouncementScheduleOptions,
    ) : AnnouncementScheduleHandle {
        override var isClosed = false
            private set
        private fun current(): AnnouncementTime {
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

    private fun AnnouncementScheduleOptions.resolve() = AnnouncementSchedule(
        interval,
        initialDelay,
        messages.map { SelectionEntry(it.id, catalog.resolve(it.value), it.weight) },
        selection,
        avoidRepeats,
        seed,
    )

    internal fun forOwner(owner: Plugin): Announcements = object : Announcements {
        override val schedules: Map<String, AnnouncementScheduleHandle>
            get() = registrations.filter { it.owner === owner }.associateBy { it.id }

        override fun register(id: String, options: AnnouncementScheduleOptions): AnnouncementScheduleHandle {
            checkOwner(owner)
            require(id.isNotBlank() && id.none(Char::isWhitespace)) { "Invalid Announcement schedule name '$id'" }
            val schedule = Schedule(id, options.resolve(), owner)
            registrations.firstOrNull { it.owner === owner && it.id == id }?.close()
            val handle = Registration(owner, id, schedule, options)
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
        val targets = players.onEach(::requireCurrent).associateBy { it.uniqueId }
        return activate(entry, Audience.Targeted(targets.keys.toSet()), targets.values, owner)
    }

    internal fun send(entry: AnnouncementEntry, player: Player, owner: Plugin = plugin): AnnouncementActivation {
        requireCurrent(player)
        return activate(entry, Audience.Personal(player.uniqueId), listOf(player), owner)
    }

    private fun requireCurrent(player: Player) {
        require(player.isOnline && plugin.server.getPlayer(player.uniqueId) === player) { "Expected a current player connection" }
    }

    private fun activate(
        entry: AnnouncementEntry,
        audience: Audience,
        recipients: Collection<Player>,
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

    private fun online() = plugin.server.onlinePlayers.filter { it.isOnline }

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

    private class Pending(val delay: TitleManagerDuration, val show: () -> Unit)

    private class Activation(private val start: AnnouncementTime, val owner: Plugin) : AnnouncementActivation {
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

        fun update(now: AnnouncementTime): Boolean {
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
        private var plan: AnnouncementSchedule<AnnouncementEntry>,
        private val owner: Plugin = plugin,
        private val historyStore: AnnouncementHistoryStore? = null,
        private var warned: Boolean = false,
    ) {
        private lateinit var run: AnnouncementRun<AnnouncementEntry>
        private val pending = mutableListOf<Activation>()
        var latest: Activation? = null
            private set

        fun discardPending() {
            pending.clear()
            latest = null
        }

        fun reading(now: AnnouncementTime) = ScheduleReading(run.isPaused, run.remaining(now))

        fun pause(now: AnnouncementTime) = run.pause(now)

        fun resume(now: AnnouncementTime) = run.resume(now)

        fun update(now: AnnouncementTime) {
            if (pending.isNotEmpty()) pending.removeAll { it.update(now) }
            if (run.isDue(now)) next(now)
        }

        fun restore(previous: Schedule, now: AnnouncementTime) {
            run = plan.continueFrom(previous.run, now)
            historyStore?.save(id, run.history())
            pending += previous.pending
            latest = previous.latest
        }

        fun replace(updated: AnnouncementSchedule<AnnouncementEntry>, now: AnnouncementTime) {
            run = updated.continueFrom(run, now)
            plan = updated
        }

        fun reset(now: AnnouncementTime, history: SelectionHistory? = null) {
            val paused = ::run.isInitialized && run.isPaused
            run = plan.start(now, history)
            historyStore?.save(id, run.history())
            if (paused) run.pause(now)
            if (run.isDue(now)) next(now)
        }

        fun next(now: AnnouncementTime) {
            val audience = online()
            val choice = run.next(now, audience.isNotEmpty()) ?: return
            historyStore?.save(id, run.history())
            if (!warned) {
                choice.warning?.let {
                    warned = true
                    owner.logger.warning("Announcement schedule '$id': ${it.message}")
                }
            }
            val activation = deliver(now, audience, Audience.Server, choice.value, owner)
            latest = activation
            if (activation.hasPending) pending += activation
        }
    }

    private fun deliver(
        now: AnnouncementTime,
        recipients: Collection<Player>,
        audience: Audience,
        entry: AnnouncementEntry,
        owner: Plugin = plugin,
        milestone: AnnouncementDisplays? = null,
    ): Activation {
        // A delayed Milestone retains its output. Other sends resolve the current format at delivery.
        fun output() = milestone ?: displays
        val activation = Activation(now, owner)
        // A foreground or chat belongs to a connection. Only shared bars follow identities.
        var connections: List<WeakReference<Player>>? = null
        fun each(delay: TitleManagerDuration, show: (Player) -> Unit) {
            if (delay.quantity == 0L) return recipients.forEach(show)
            val targets = connections ?: recipients.map(::WeakReference).also { connections = it }
            activation.after(delay) {
                showOnline(targets, show)
            }
        }
        val message = entry.message
        if (message.title != null || message.subtitle != null) {
            val part = if (message.title == null) Part.SUBTITLE else Part.TITLE
            each(message.delay) { activation.track(it, part, output().title(it, message)) }
        }
        message.actionbar?.let { bar ->
            each(message.actionbarDelay) { activation.track(it, Part.ACTIONBAR, output().actionbar(it, bar)) }
        }
        message.bossBar?.let { bar ->
            activation.after(message.bossBarDelay) { activation.own(output().bossBar(audience, bar, owner)) }
        }
        if (entry.chat.isNotEmpty()) {
            each(message.delay) { output().chat(it, entry.chat) }
        }
        return activation
    }

    private fun Activation.track(player: Player, part: Part, handle: AutoCloseable?) {
        if (handle == null) return
        if (owner === plugin) return own(handle)
        val display = Display(owner, handle)
        visible.getOrPut(player) { mutableMapOf() }[part] = display
        own(display)
    }

    private fun showOnline(targets: List<WeakReference<Player>>, show: (Player) -> Unit) {
        for (target in targets) {
            val player = target.get() ?: continue
            if (player.isOnline && plugin.server.getPlayer(player.uniqueId) === player) show(player)
        }
    }

    private fun sendAnnouncement(name: String, announcement: LegacyAnnouncement) {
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

    private fun LegacyAnnouncement.timing(): Timing = Timing(
        (timings.fadeIn * 50).toUInt(),
        (timings.stay * 50).toUInt(),
        (timings.fadeOut * 50).toUInt(),
    )

    // Keep plugin handles, clocks and in-flight activations alive across a successful reload.
    internal fun detach() {
        direct.removeAll { it.owner === plugin }
        stopLegacy()
    }

    private fun stopLegacy() {
        tasks.forEach(BukkitTask::cancel)
        tasks.clear()
        indexesByAnnouncement.clear()
    }

    internal fun attach(manager: ConfigurationManager, contexts: PlayerContextManager, displays: AnnouncementDisplays) {
        if (!manager.advancedConfiguration.usingConfig) {
            active.clear()
            store?.close()
            store = null
            stopIfIdle()
        }
        catalog = manager.announcements
        configuration = manager.announcerConfiguration
        playerContextManager = contexts
        this.displays = displays
        for (registration in registrations.toList()) {
            try {
                registration.schedule.replace(registration.options.resolve(), now())
            } catch (error: IllegalArgumentException) {
                registration.close()
                registration.owner.logger.warning("Removed Announcement schedule '${registration.id}': ${error.message}")
            }
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        store?.close()
        detach()
        active.clear()
        updateTask?.cancel()
        updateTask = null
        registrations.toList().forEach { it.close() }
        direct.forEach { it.cancel() }
        direct.clear()
        visible.clear()
    }
}
