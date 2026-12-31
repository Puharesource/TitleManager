package dev.tarkan.titlemanager.bukkit.countdown

import dev.tarkan.titlemanager.bukkit.announcer.AnnouncerService
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.CountdownConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.CountdownScope
import dev.tarkan.titlemanager.bukkit.configuration.validCountdownId
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.time.Countdown
import dev.tarkan.titlemanager.time.CountdownClock
import dev.tarkan.titlemanager.time.CountdownNotification
import dev.tarkan.titlemanager.time.CountdownSnapshot
import dev.tarkan.titlemanager.time.CountdownState
import dev.tarkan.titlemanager.time.DisconnectPolicy
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.event.EventHandler
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.scheduler.BukkitTask
import java.time.Clock
import java.util.UUID

class CountdownService(
    private val plugin: TitleManagerPlugin,
    manager: ConfigurationManager,
    announcer: AnnouncerService,
    wallClock: Clock,
    previous: CountdownService? = null,
) : Listener,
    AutoCloseable {
    internal class ServerClock(private val plugin: TitleManagerPlugin, private val wallClock: Clock) : CountdownClock {
        private val enabled = plugin.nanoTime()
        override val elapsedMillis get() = plugin.elapsedMillisSince(enabled)
        override var serverTicks = 0L
        override val epochMillis get() = wallClock.millis()
    }

    internal val apiOnly = manager.apiOnly
    private val configuration = manager.countdownsConfiguration
    private val messages = manager.countdownMessages

    // One clock sample per visible timeline and tick, even across many viewers and fields.
    private val readings = mutableMapOf<Countdown, CountdownSnapshot>()
    private val running = mutableSetOf<Countdown>()
    private var ticking: Array<Countdown>? = null
    private val subscriptions = mutableMapOf<Countdown, AutoCloseable>()
    private val ticker: Ticker = previous?.ticker ?: Ticker()
    private val clock: ServerClock = previous?.clock ?: ServerClock(plugin, wallClock)
    private val format = configuration.textFormat ?: manager.advancedConfiguration.textFormat
    private val delivery: AnnouncerService.CountdownDelivery = previous?.delivery ?: announcer.CountdownDelivery(clock)

    // Manual runs in API-only mode never restore or overwrite the standard mode checkpoints.
    private val store: CountdownStore? = previous?.store ?: if (!apiOnly &&
        (configuration.definitions.values.any { it.persistent } || plugin.dataFolder.resolve("countdown-state.json").isFile)
    ) {
        CountdownStore(plugin.dataFolder.toPath(), plugin.logger, plugin.saves)
    } else {
        null
    }
    private inner class Checkpoint(val id: String, val player: UUID?, val policy: DisconnectPolicy) {
        fun save(timer: Countdown) = checkNotNull(store).checkpoint(id, player, timer)
    }

    private val checkpoints = mutableMapOf<Countdown, Checkpoint>()
    private data class AdHocKey(val id: String, val playerId: UUID?)
    private val adHoc: MutableMap<AdHocKey, Countdown> = previous?.adHoc ?: mutableMapOf()
    private var retentionBatch: Map<AdHocKey, Countdown>? = null
    private val globals = mutableMapOf<String, Countdown>()
    private val server = plugin.server
    private val personalDefinitions = configuration.definitions.filterValues { it.scope == CountdownScope.PLAYER }
    private val automatic = personalDefinitions.filterValues { !apiOnly && it.automatic }
    private val players: MutableMap<UUID, MutableMap<String, Countdown>> = previous?.players ?: mutableMapOf()

    init {
        adHoc.keys.removeAll { it.id in configuration.definitions }
        if (previous?.store == null) {
            store?.load(configuration, clock) { id, player, timer ->
                if (player == null) {
                    globals[id] = timer
                } else {
                    players.getOrPut(player) { mutableMapOf() }.putIfAbsent(id, timer)
                }
            }
        }
        for ((id, definition) in configuration.definitions) {
            if (definition.scope != CountdownScope.GLOBAL) continue
            val existing = previous?.globals?.get(id)?.apply { reconfigure(definition.timing) } ?: globals[id]
            val timer = existing ?: definition.timing.create(clock)
            globals[id] = timer
            bind(id, timer)
            if (!apiOnly && existing == null && definition.automatic) timer.start()
        }
        // Reload transfers the timers and their clock. Online players have not rejoined.
        players.entries.removeAll { (playerId, timelines) ->
            timelines.keys.retainAll(personalDefinitions.keys)
            for ((id, timer) in timelines) {
                timer.reconfigure(personalDefinitions.getValue(id).timing)
                bind(id, timer, playerId)
            }
            timelines.isEmpty()
        }
        for (player in plugin.server.onlinePlayers) {
            if (previous == null) players[player.uniqueId]?.values?.toList()?.forEach { it.reconnect() }
            activate(player.uniqueId, joined = false)
        }
        if (previous != null) {
            for ((timer, checkpoint) in checkpoints) {
                if (previous.configuration.definitions[checkpoint.id]?.persistent != true) checkpoint.save(timer)
            }
        }
    }

    private fun bind(id: String, timer: Countdown, playerId: UUID? = null) {
        onBind?.invoke(id, timer, playerId)
        val entries = messages.getValue(id)
        timer.milestones = entries.thresholds
        val definition = configuration.definitions.getValue(id)
        if (!apiOnly && definition.persistent) {
            checkpoints[timer] = Checkpoint(id, playerId, definition.onDisconnect)
        }
        subscriptions[timer] = timer.observeTransitions { event, reading ->
            track(timer, reading.state)
            readings.remove(timer)
            server.pluginManager.callEvent(event.bukkitEvent(plugin, id, playerId, reading))
            val entry = when (event) {
                is CountdownNotification.Milestone -> if (event.missed) null else entries.milestones[event.threshold]
                CountdownNotification.Complete -> entries.onComplete
                CountdownNotification.Cancel -> entries.onCancel
                else -> null
            }
            if (entry != null) delivery.send(entry, playerId, format)
            if (apiOnly && needsTicks) startTicking()
            if (definition.persistent && event !is CountdownNotification.Milestone) checkpoints[timer]?.save(timer)
        }
        track(timer, timer.snapshot().state)
    }

    private fun track(timer: Countdown, state: CountdownState) {
        val changed = if (state == CountdownState.RUNNING) running.add(timer) else running.remove(timer)
        if (changed) ticking = null
    }

    @EventHandler
    fun join(event: PlayerJoinEvent) = activate(event.player.uniqueId, joined = true)

    private fun activate(playerId: UUID, joined: Boolean) {
        if (joined) players[playerId]?.values?.toList()?.forEach { it.reconnect() }
        if (automatic.isEmpty()) return
        val timelines = players.getOrPut(playerId) { mutableMapOf() }
        for ((id, definition) in automatic) {
            val existing = timelines[id]
            if (!joined && existing != null) continue
            val timer = existing ?: definition.timing.create(clock).also { timelines[id] = it }
            if (existing == null) bind(id, timer, playerId)
            if (!timer.snapshot().active) timer.start()
        }
    }

    @EventHandler
    fun quit(event: PlayerQuitEvent) {
        val timelines = players[event.player.uniqueId]?.toMap() ?: return
        for ((id, timer) in timelines) {
            val policy = personalDefinitions.getValue(id).onDisconnect
            // A replacement relative definition cannot freeze a previous absolute deadline.
            if (timer.isAbsolute && policy == DisconnectPolicy.PAUSE) continue
            timer.disconnect(policy)
        }
    }

    private var onBind: ((String, Countdown, UUID?) -> Unit)? = null
    private var onTick: (() -> Unit)? = null

    /** Include future personal instances without creating idle timers for players who never use them. */
    internal fun trackTimers(afterTick: () -> Unit, listener: (String, Countdown, UUID?) -> Unit) {
        onTick = afterTick
        onBind = listener
        for ((id, timer) in globals) listener(id, timer, null)
        for ((playerId, timelines) in players) {
            for ((id, timer) in timelines) listener(id, timer, playerId)
        }
    }

    private val needsTicks get() = if (apiOnly) running.isNotEmpty() || delivery.hasPending else configuration.definitions.isNotEmpty()

    // Keep the original scheduler position. Existing Player list and Sidebar jobs
    // must sample this tick's readings even when only the Countdown design changed.
    private class Ticker : Runnable {
        private var task: BukkitTask? = null
        private var service: CountdownService? = null

        fun start(next: CountdownService) {
            service = next
            if (task == null) task = next.server.scheduler.runTaskTimer(next.plugin, this, 1L, 1L)
        }

        override fun run() {
            service?.tick()
        }

        fun stop() {
            task?.cancel()
            task = null
            service = null
        }
    }

    init {
        if (needsTicks || adHoc.isNotEmpty()) startTicking() else ticker.stop()
    }

    private fun startTicking() = ticker.start(this)

    private fun tick() {
        clock.serverTicks++
        readings.clear()
        delivery.update()
        val batch = ticking ?: running.toTypedArray().also { ticking = it }
        for (timer in batch) readings[timer] = timer.snapshot()
        if (checkpoints.isNotEmpty() && clock.serverTicks % 200L == 0L) checkpointRunning(batch)
        onTick?.invoke()
        if (adHoc.isNotEmpty()) expireAdHoc()
        if (adHoc.isEmpty() && !needsTicks) ticker.stop()
    }

    private fun checkpointRunning(batch: Array<Countdown>) {
        // Elapsed balances and absolute deadlines already account for offline time.
        for (timer in batch) {
            val checkpoint = checkpoints[timer] ?: continue
            val freezes = timer.durationClock == TitleManagerDuration.Clock.TICKS || checkpoint.policy == DisconnectPolicy.PAUSE
            if (freezes && timer in running) checkpoint.save(timer)
        }
    }

    private fun expireAdHoc() {
        // A completion listener can create a timer or replace this one as it ends.
        val checks = retentionBatch ?: adHoc.toMap().also { retentionBatch = it }
        for ((key, timer) in checks) {
            if (timer.hasEndedFor(configuration.retention) && adHoc.remove(key, timer)) retentionBatch = null
        }
    }

    fun startAdHoc(id: String, duration: TitleManagerDuration, playerId: UUID? = null): Countdown {
        require(validCountdownId(id) && id !in configuration.definitions) { "Expected an unused Countdown name" }
        require(duration.quantity > 0) { "Countdown duration must be positive" }
        val key = AdHocKey(id, playerId)
        val existing = adHoc[key]
        require(playerId == null || existing != null || server.getPlayer(playerId) != null) {
            "Expected an online player or an existing offline Countdown '$id'."
        }
        check(existing?.snapshot()?.active != true) { "Countdown is already active. Use restart to start over." }
        startTicking()
        // Ad hoc timers transfer intact on reload. Capture only the owner and key.
        val owner = plugin
        return Countdown.relative(duration, clock).also { timer ->
            adHoc[key] = timer
            retentionBatch = null
            timer.observeTransitions { event, reading ->
                owner.server.pluginManager.callEvent(event.bukkitEvent(owner, id, playerId, reading))
            }
            timer.start()
        }
    }

    /** Server-thread display reading. Observing a manual Countdown never activates it. */
    fun snapshot(id: String, playerId: UUID): CountdownSnapshot? {
        val timer = existing(id, playerId)
            ?: adHoc[AdHocKey(id, playerId)] ?: adHoc[AdHocKey(id, null)] ?: return null
        return snapshot(timer)
    }

    /** Names accessible without creating personal timelines or sampling their clocks. */
    internal fun names(playerId: UUID?): List<String> = buildList {
        when {
            playerId == null -> addAll(globals.keys)
            server.getPlayer(playerId) != null -> addAll(personalDefinitions.keys)
            else -> addAll(players[playerId].orEmpty().keys)
        }
        for (key in adHoc.keys) if (key.playerId == playerId) add(key.id)
        sort()
    }

    internal fun existing(id: String, playerId: UUID?): Countdown? = globals[id] ?: players[playerId]?.get(id)

    internal fun snapshot(timer: Countdown) = readings.getOrPut(timer) { timer.snapshot() }

    fun global(id: String): Countdown? = globals[id] ?: adHoc[AdHocKey(id, null)]

    /** Create manual timers on demand. An offline UUID can only address an existing timeline. */
    fun personal(id: String, playerId: UUID): Countdown? = personal(id, playerId, create = true)

    internal fun personal(id: String, playerId: UUID, create: Boolean): Countdown? {
        players[playerId]?.get(id)?.let { return it }
        val definition = personalDefinitions[id] ?: return adHoc[AdHocKey(id, playerId)]
        if (server.getPlayer(playerId) == null) return null
        val timer = definition.timing.create(clock)
        // Inspecting a manual definition must not make it targetable after disconnect.
        if (!create) return timer
        players.getOrPut(playerId) { mutableMapOf() }[id] = timer
        bind(id, timer, playerId)
        return timer
    }

    fun save() {
        for ((timer, checkpoint) in checkpoints.toList()) checkpoint.save(timer)
    }

    override fun close() {
        ticker.stop()
        detach()
        store?.close()
    }

    internal fun detach(next: CountdownConfiguration? = null) {
        if (next != null) {
            for (checkpoint in checkpoints.values) {
                val definition = next.definitions[checkpoint.id]
                if (definition?.persistent != true || (definition.scope == CountdownScope.PLAYER) != (checkpoint.player != null)) {
                    store?.remove(checkpoint.id, checkpoint.player)
                }
            }
        }
        for ((timer, subscription) in subscriptions) {
            subscription.close()
            timer.milestones = null
        }
        subscriptions.clear()
        checkpoints.clear()
        onTick = null
        onBind = null
        HandlerList.unregisterAll(this)
    }
}
