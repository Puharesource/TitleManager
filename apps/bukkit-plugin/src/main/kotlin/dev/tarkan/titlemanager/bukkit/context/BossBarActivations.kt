package dev.tarkan.titlemanager.bukkit.context

import dev.tarkan.titlemanager.bukkit.api.BossBarColor
import dev.tarkan.titlemanager.bukkit.api.BossBarHandle
import dev.tarkan.titlemanager.bukkit.api.CountdownAdjustEvent
import dev.tarkan.titlemanager.bukkit.api.TitleManagerCountdown
import dev.tarkan.titlemanager.bukkit.configuration.BossBarDefinition
import dev.tarkan.titlemanager.bukkit.configuration.BossBarDisplays
import dev.tarkan.titlemanager.bukkit.configuration.BossBarPresentation
import dev.tarkan.titlemanager.bukkit.configuration.BossBarType
import dev.tarkan.titlemanager.bukkit.configuration.BossBarsConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.MessageBossBar
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.countdown.CountdownService
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.BossBarSupport
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import dev.tarkan.titlemanager.time.Countdown
import dev.tarkan.titlemanager.time.CountdownSnapshot
import dev.tarkan.titlemanager.time.DurationFormatter
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitTask
import java.util.UUID

/** Server-run state. All operations run on the Bukkit main thread. */
class BossBarActivations internal constructor(private val plugin: TitleManagerPlugin) {
    private val support by lazy { BossBarSupport(plugin.server) }
    private val defaults = BossBarsConfiguration()
    private var config: BossBarsConfiguration? = null
    private lateinit var contexts: PlayerContextManager

    internal data object Persistent : Audience

    private val Audience.priority get() = when (this) {
        Persistent -> 0
        Audience.Server -> 1
        is Audience.Targeted -> 2
        is Audience.Personal -> 3
    }

    internal data class Key(val id: String, val owner: Plugin, val audience: Audience)
    internal class Reference(
        val id: String,
        val type: BossBarType,
        val apply: (BossBarDefinition) -> BossBarDefinition,
    )

    private data class Identity(val owner: Plugin, val id: String)
    private val visible = mutableMapOf<UUID, Map<Identity, Activation>>()

    // A personal Welcome can start behind a mandatory bar and never be seen.
    private val unseenWelcomes = mutableMapOf<Audience, Activation>()
    private var sequence = 0L
    private val active = linkedMapOf<Key, Activation>()
    private val updating = mutableSetOf<Activation>()
    private var task: BukkitTask? = null

    private class Link(val timer: Countdown, var run: Long? = null)
    private var links = mutableMapOf<Key, Link>()
    private var countdowns: CountdownService? = null

    internal fun discardUnseenWelcomes() {
        unseenWelcomes.values.toList().forEach { it.stop() }
    }

    internal fun configure(config: BossBarsConfiguration?, contexts: PlayerContextManager, countdowns: CountdownService?) {
        this.config = config
        this.contexts = contexts
        val automatic = config?.takeIf { it.automatic }
        for ((key, activation) in active.toMap()) {
            if (key.audience == Persistent && automatic == null) activation.stop() else rebind(key, activation)
        }
        for ((id, bar) in automatic?.bars.orEmpty()) {
            if (bar.enabledAnywhere && bar.type == BossBarType.PERSISTENT) {
                val key = Key(id, plugin, Persistent)
                if (key !in active) active[key] = Activation(key, bar.type, null)
            }
        }
        configureFollowers(automatic, countdowns)
        // The new Countdown clock must advance before surviving activations render after reload.
        task?.cancel()
        task = null
        updateTask()
    }

    private fun rebind(key: Key, activation: Activation) {
        val reference = activation.reference
        val programmatic = key.owner !== plugin && activation.custom != null && reference == null
        if ((config == null && !programmatic) || activation.remaining?.quantity == 0L) {
            activation.stop()
            return
        }
        if (reference == null && activation.custom != null) return

        val bar = config?.bars?.get(reference?.id ?: key.id)
        if (bar == null || !bar.enabledAnywhere || bar.type != (reference?.type ?: activation.type)) {
            activation.stop()
        } else if (reference != null) {
            activation.custom = BossBarDisplays(reference.apply(bar), "bars.${reference.id}")
        }
    }

    private fun configureFollowers(config: BossBarsConfiguration?, countdowns: CountdownService?) {
        this.countdowns = countdowns
        val previous = links
        links = mutableMapOf()
        val followers = mutableMapOf<String, MutableList<String>>()
        for ((id, bar) in config?.bars.orEmpty()) {
            val name = config?.displays?.get(id)?.followedCountdown ?: continue
            if (bar.enabledAnywhere) followers.getOrPut(name) { mutableListOf() }.add(id)
        }
        if (followers.isNotEmpty() && countdowns != null) {
            countdowns.trackTimers(afterTick = { if (syncCountdowns()) refresh(Audience.Server) }) { name, timer, player ->
                val bars = followers[name] ?: return@trackTimers
                val audience = player?.let(Audience::Personal) ?: Audience.Server
                for (id in bars) {
                    val key = Key(id, plugin, audience)
                    links[key] = previous[key]?.takeIf { it.timer === timer } ?: Link(timer)
                }
            }
        }
        for ((key, old) in previous) {
            if (links[key] !== old && active[key]?.custom == null) active[key]?.stop()
        }
        previous.clear()
        syncCountdowns()
    }

    private fun syncCountdowns(): Boolean {
        val service = countdowns ?: return false
        var changed = false
        for ((key, link) in links) {
            val run = link.timer.runNumber.takeIf { service.snapshot(link.timer).active }
            if (run == link.run) continue
            changed = true
            link.run = run
            if (run != null) {
                val activation = Activation(key, BossBarType.CONTROLLED, null, timer = link.timer)
                active.put(key, activation)?.stop()
            } else {
                // A manual replacement can reuse this key with an unrelated lifetime.
                active[key]?.takeIf { it.timer === link.timer }?.stop()
            }
        }
        return changed
    }

    fun broadcast(id: String, owner: Plugin = plugin, definition: BossBarDefinition? = null, countdown: TitleManagerCountdown? = null) = activate(Key(id, owner, Audience.Server), definition, countdown = countdown)

    fun broadcast(
        id: String,
        players: Collection<Player>,
        owner: Plugin = plugin,
        definition: BossBarDefinition? = null,
        countdown: TitleManagerCountdown? = null,
    ) = activate(Key(id, owner, Audience.Targeted(players.mapTo(mutableSetOf(), ::currentId))), definition, countdown = countdown)

    fun show(id: String, player: Player, owner: Plugin = plugin, definition: BossBarDefinition? = null, countdown: TitleManagerCountdown? = null) = activate(Key(id, owner, Audience.Personal(currentId(player))), definition, countdown = countdown)

    private fun currentId(player: Player): UUID {
        require(plugin.server.getPlayer(player.uniqueId) === player) { "Expected a current player connection" }
        return player.uniqueId
    }

    internal fun canWelcome(player: Player, bar: MessageBossBar, optional: Boolean): Boolean {
        if (config == null) return false
        val display = bar.displays[player.world.name]
        if (!display.bar.enabled || (!optional && !display.bar.mandatory)) return false
        val countdown = display.followedCountdown ?: return true
        return activeTimer(countdown, Audience.Personal(player.uniqueId)) != null
    }

    internal fun announce(audience: Audience, bar: MessageBossBar, format: TextFormat, owner: Plugin = plugin): Activation? {
        if (config == null || !bar.definition.enabledAnywhere) return null
        val timer = bar.displays.followedCountdown?.let { activeTimer(it, audience) ?: return null }
        return start(
            Key(bar.id, owner, audience),
            bar.definition,
            bar.displays,
            bar.reference,
            timer,
            format.takeIf { bar.localText },
        )
    }

    internal fun supportFor(player: Player?): Support {
        if (player != null && plugin.server.getPlayer(player.uniqueId) !== player) {
            return Support(SupportLevel.UNAVAILABLE, "Player connection is no longer current")
        }
        val level = when {
            !support.available -> SupportLevel.UNAVAILABLE
            support.linkedEffects -> SupportLevel.DEGRADED
            else -> SupportLevel.FULL
        }
        return Support(level, support.diagnostics.detail)
    }

    internal fun requireSupport() {
        if (!support.available) throw UnsupportedOperationException(support.diagnostics.render())
    }

    internal fun activate(key: Key, definition: BossBarDefinition?, reference: Reference? = null, countdown: TitleManagerCountdown? = null): Activation {
        requireSupport()
        check(plugin.server.isPrimaryThread) { "Use Boss bars on the server thread" }
        require(key.owner.isEnabled && key.owner.server === plugin.server) { "A Boss bar requires an enabled plugin" }
        require(key.audience !is Audience.Targeted || key.audience.players.isNotEmpty()) {
            "A targeted Boss bar requires at least one player"
        }
        val id = key.id
        require(id.isNotBlank() && id.none(Char::isWhitespace)) { "Use a Boss bar identifier without spaces" }
        val settings = config ?: defaults
        require(config != null || (definition != null && key.owner !== plugin)) { "Boss bars are disabled" }
        val bar = requireNotNull((definition ?: settings.bars[id])?.takeIf { it.enabledAnywhere }) { "Unknown or disabled Boss bar '$id'" }
        require(bar.type != BossBarType.PERSISTENT) { "Boss bar '$id' starts automatically" }
        val custom = definition?.let { BossBarDisplays(it, "bars.$id") }
        val timer = (custom ?: settings.displays.getValue(id)).followedCountdown?.let { name ->
            requireNotNull(activeTimer(name, key.audience)) { "Boss bar '$id' requires an active Countdown '$name' for this audience" }
        }
        if (countdown != null) checkCountdown(key, bar, countdown)
        return start(key, bar, custom, reference, timer, countdown = countdown)
    }

    private fun checkCountdown(key: Key, bar: BossBarDefinition, countdown: TitleManagerCountdown) {
        require(bar.type == BossBarType.CONTROLLED && plugin.ownedCountdowns.owns(key.owner, countdown) && countdown.snapshot().active) {
            "Use a controlled Boss bar with an active Countdown owned by this plugin"
        }
        require(countdown.playerUniqueId == null || countdown.playerUniqueId == (key.audience as? Audience.Personal)?.player) {
            "A personal Countdown requires the same personal Boss bar audience"
        }
    }

    private fun activeTimer(name: String, audience: Audience) = countdowns?.existing(name, (audience as? Audience.Personal)?.player)?.takeIf { it.snapshot().active }

    private fun start(
        key: Key,
        bar: BossBarDefinition,
        custom: BossBarDisplays?,
        reference: Reference?,
        timer: Countdown?,
        localFormat: TextFormat? = null,
        countdown: TitleManagerCountdown? = null,
    ): Activation {
        val activation = Activation(key, bar.type, bar.duration, custom, reference, timer, localFormat)
        active.put(key, activation)?.stop()
        if (countdown != null) activation.follow(countdown, bar.text)
        refresh(key.audience)
        activation.schedule()
        return activation
    }

    internal fun managed(player: Player? = null) = active.values.filter {
        it.key.owner === plugin && (player == null || player.uniqueId in it.key.audience)
    }

    internal fun current(player: Player, id: String): Activation? = visible[player.uniqueId]?.get(Identity(plugin, id)) ?: managed(player)
        .filter { it.key.id == id && it.includes(player.uniqueId) }
        .reduceOrNull { best, next -> if (next.outranks(best)) next else best }

    internal fun broadcasts() = managed().filter {
        it.key.audience is Audience.Targeted || it.key.audience == Audience.Server
    }.sortedByDescending { it.startedOrder }

    internal fun clearManaged(player: Player?) {
        // Reconcile once, so clearing an override cannot briefly show a covered broadcast.
        for (bar in managed(player)) {
            if (bar.key.audience == Persistent) continue
            if (player == null || bar.key.audience is Audience.Personal) {
                bar.stop()
            } else {
                bar.exclude(player.uniqueId)
            }
        }
        if (player == null) {
            refresh(Audience.Server)
        } else {
            reconcile(contexts.getContext(player), mutableMapOf())
        }
    }

    private fun updateTask() {
        if (updating.isEmpty()) {
            task?.cancel()
            task = null
        } else if (task == null) {
            task = plugin.server.scheduler.runTaskTimer(
                plugin,
                Runnable {
                    // Resolve replacements only after every timer has advanced to this tick.
                    val affected = mutableSetOf<UUID>()
                    updating.toList().forEach { it.tick(affected) }
                    if (affected.isNotEmpty()) refresh(Audience.Targeted(affected))
                },
                1L,
                1L,
            )
        }
    }

    private fun refresh(audience: Audience) {
        val samples = mutableMapOf<Activation, BossBarSample>()
        for (player in plugin.server.onlinePlayers) {
            if (player.uniqueId in audience) reconcile(contexts.getContext(player), samples)
        }
    }

    private data class Candidate(val activation: Activation, val display: BossBarPresentation) {
        val identity = Identity(activation.key.owner, activation.key.id)
    }

    fun setOptionalVisible(player: Player, visible: Boolean) {
        val context = contexts.getContext(player)
        context.optionalBossBarsVisible = visible
        reconcile(context, mutableMapOf())
    }

    private fun select(context: PlayerContext): List<Candidate> {
        val player = context.player
        val settings = config ?: defaults
        val selected = linkedMapOf<Identity, Candidate>()
        for ((key, activation) in active) {
            if (!activation.includes(player.uniqueId)) continue
            val display = (activation.custom ?: settings.displays.getValue(key.id))[player.world.name]
            if (!display.bar.enabled || (!context.optionalBossBarsVisible && !display.bar.mandatory)) continue
            val candidate = Candidate(activation, display)
            val previous = selected[candidate.identity]
            if (previous == null || activation.outranks(previous.activation)) {
                selected[candidate.identity] = candidate
            }
        }
        val ordered = selected.values.sortedWith(
            compareBy(
                { it.display.bar.order },
                { settings.positions[it.identity.id] },
            ),
        )
        val limit = settings.maxVisibleBars ?: return ordered
        var slots = limit - ordered.count { it.display.bar.mandatory }
        return ordered.filter { it.display.bar.mandatory || slots-- > 0 }
    }

    private fun reconcile(context: PlayerContext, samples: MutableMap<Activation, BossBarSample>) {
        val player = context.player.uniqueId
        val desired = if (active.isEmpty()) emptyList() else select(context)
        val previous = visible.remove(player).orEmpty()
        if (desired.isNotEmpty()) visible[player] = desired.associate { it.identity to it.activation }

        // Native bars append. Keep the longest prefix already in the right relative order.
        var retained = 0
        for ((id, old) in previous) {
            if (desired.getOrNull(retained)?.identity == id) {
                retained++
            } else {
                old.detach(player)?.close()
            }
        }
        for ((index, candidate) in desired.withIndex()) {
            val (activation, display) = candidate
            val old = if (index < retained) previous[candidate.identity] else null
            if (old === activation && activation.showing(player, display)) continue
            val sample = samples.getOrPut(activation) { activation.sample() }
            activation.attach(context, display, sample, old?.detach(player))
        }
    }

    internal fun join(context: PlayerContext) {
        // Joining or changing worlds can free a slot. Discard the old greeting first.
        unseenWelcomes[Audience.Personal(context.player.uniqueId)]?.stop()
        syncCountdowns()
        reconcile(context, mutableMapOf())
    }

    internal fun refreshFonts(player: UUID) {
        visible[player]?.values?.forEach { it.refreshFonts(player) }
    }

    internal fun leave(player: UUID) {
        unseenWelcomes[Audience.Personal(player)]?.stop()
        visible.remove(player)?.values?.forEach { it.detach(player)?.close() }
        active.values.forEach { it.lastDisplays.remove(player) }
    }

    internal fun release(owner: Plugin) {
        val owned = active.values.filter { it.key.owner === owner }
        if (owned.isEmpty()) return
        // Remove all layers before reconciling so covered broadcasts never flash on screen.
        owned.forEach { it.stop() }
        refresh(Audience.Server)
    }

    internal fun shutdown() {
        active.values.toList().forEach { it.stop() }
        visible.keys.toList().forEach(::leave)
        links.clear()
        countdowns = null
        config = null
    }

    private data class View(val session: RenderedBossBar, val playback: BossBarPlayback)

    inner class Activation internal constructor(
        internal val key: Key,
        internal val type: BossBarType,
        private val duration: TitleManagerDuration?,
        internal var custom: BossBarDisplays? = null,
        internal val reference: Reference? = null,
        internal val timer: Countdown? = null,
        private val localFormat: TextFormat? = null,
    ) : BossBarHandle {
        private val run = timer?.runNumber
        internal val startedOrder = sequence++
        private var ticks = 0L
        private var lastRefresh = 0L
        private val started = plugin.nanoTime()
        private val views = mutableMapOf<UUID, View>()
        private var firstVisible: (() -> Unit)? = null

        internal fun onWelcomeVisible(delivered: () -> Unit) {
            if (views.isNotEmpty()) return delivered()
            unseenWelcomes[key.audience] = this
            firstVisible = delivered
        }

        private fun resolveWelcome(visible: Boolean) {
            val delivered = firstVisible ?: return
            firstVisible = null
            unseenWelcomes.remove(key.audience, this)
            if (visible) delivered()
        }

        private val dynamicViews = mutableSetOf<View>()
        private val hidden = mutableSetOf<UUID>()
        internal val lastDisplays = mutableMapOf<UUID, BossFrame>()

        // Replacing an overlapping broadcast updates priority without moving the owner's slot.
        internal fun outranks(other: Activation) = key.audience.priority > other.key.audience.priority ||
            (key.audience.priority == other.key.audience.priority && startedOrder > other.startedOrder)

        internal fun includes(player: UUID) = player in key.audience && player !in hidden && remaining?.quantity != 0L

        internal fun exclude(player: UUID) = isActive && includes(player) && hidden.add(player)

        override fun hide(player: Player) {
            if (isActive && exclude(currentId(player))) {
                reconcile(contexts.getContext(player), mutableMapOf())
            }
        }

        override val isActive: Boolean
            get() {
                check(plugin.server.isPrimaryThread) { "Use Boss bars on the server thread" }
                return active[key] === this
            }

        override fun isVisible(player: Player) = isActive && player.uniqueId in views && plugin.server.getPlayer(player.uniqueId) === player

        private var edits = BossBarEdits()
        private var binding: Binding? = null

        internal fun follow(countdown: TitleManagerCountdown, label: String) {
            binding = Binding(countdown, label)
        }

        // A hidden activation follows the run's lifetime but needs no intermediate readings.
        private inner class Binding(private val countdown: TitleManagerCountdown, label: String) : AutoCloseable {
            private var template = label.takeIf { "{seconds}" in it }
            private var showProgress = true
            private var seconds: AutoCloseable? = null
            private val closed = plugin.ownedCountdowns.onClose(countdown, this@Activation)
            private val state = countdown.observe {
                if (!it.snapshot.active) this@Activation.close()
                if (it is CountdownAdjustEvent && seconds != null) refresh(it.snapshot)
            }

            private fun refresh(reading: CountdownSnapshot) {
                if (!isActive || !reading.active) return
                val text = template?.replace("{seconds}", DurationFormatter.SECONDS.formatRemaining(reading.remaining))
                val progress = if (showProgress) reading.progress * 100 else edits.progress
                update(edits.copy(text = text ?: edits.text, progress = progress))
            }

            fun observe(visible: Boolean) {
                if (!visible || (template == null && !showProgress)) {
                    seconds?.close()
                    seconds = null
                } else if (seconds == null) {
                    val observer = countdown.observeSeconds(::refresh)
                    // The initial reading can itself cross the deadline.
                    if (isActive) seconds = observer else observer.close()
                }
            }

            fun overrideText() {
                template = null
                observe(views.isNotEmpty())
            }

            fun overrideProgress() {
                showProgress = false
                observe(views.isNotEmpty())
            }

            override fun close() {
                observe(false)
                state.close()
                closed.close()
            }
        }

        override fun setText(text: String) {
            if (!isActive) return
            require(text.isNotBlank()) { "Boss bar text must not be blank" }
            binding?.overrideText()
            update(edits.copy(text = text))
        }

        override fun setColor(color: BossBarColor) {
            if (isActive) update(edits.copy(color = color))
        }

        override fun setProgress(percent: Double) {
            if (!isActive) return
            require(percent in 0.0..100.0) { "Boss bar progress must be between 0 and 100" }
            binding?.overrideProgress()
            update(edits.copy(progress = percent))
        }

        private fun update(next: BossBarEdits) {
            if (edits == next) return
            edits = next
            if (views.isEmpty()) return
            val sample = sample()
            for (view in views.values) {
                val playback = view.playback
                playback.applyEdits(edits)
                view.session.update(playback.render(sample))
                if (playback.dynamic) dynamicViews.add(view) else dynamicViews.remove(view)
            }
            schedule()
        }

        val remaining get() = when (duration?.clock) {
            null -> null

            TitleManagerDuration.Clock.TICKS -> TitleManagerDuration.ticks((duration.quantity - ticks).coerceAtLeast(0))

            TitleManagerDuration.Clock.ELAPSED -> TitleManagerDuration.milliseconds(
                (duration.quantity - plugin.elapsedMillisSince(started)).coerceAtLeast(0),
            )
        }

        internal fun sample() = BossBarSample(
            plugin.elapsedMillisSince(started),
            ticks,
            duration?.let { 100.0 * checkNotNull(remaining).quantity / it.quantity },
        )

        internal fun schedule() {
            if (isActive && (duration != null || timer != null || dynamicViews.isNotEmpty())) {
                updating.add(this)
            } else {
                updating.remove(this)
            }
            updateTask()
        }

        internal fun refreshFonts(player: UUID) {
            val view = views[player] ?: return
            view.session.update(view.playback.refreshFonts())
        }

        internal fun showing(player: UUID, display: BossBarPresentation) = views[player]?.playback?.presentation === display

        internal fun attach(
            context: PlayerContext,
            definition: BossBarPresentation,
            sample: BossBarSample,
            existing: RenderedBossBar?,
        ) {
            binding?.observe(true)
            if (!isActive) {
                existing?.close()
                return
            }
            val format = localFormat?.takeIf { definition.bar.worlds[context.player.world.name]?.text == null }
                ?: config?.textFormat
            val playback = BossBarPlayback(context, definition, format, lastDisplays.remove(context.player.uniqueId))
            playback.applyEdits(edits)
            val display = playback.render(sample)
            val session = existing?.also { it.update(display) } ?: context.showBar(display, context.modernBar(format) || context.modernBar(config?.textFormat))
            val view = View(session, playback)
            views[context.player.uniqueId] = view
            resolveWelcome(visible = true)
            if (playback.dynamic) dynamicViews.add(view)
            schedule()
        }

        internal fun detach(player: UUID): RenderedBossBar? {
            val view = views.remove(player) ?: return null
            dynamicViews.remove(view)
            if (views.isEmpty()) binding?.observe(false)
            if (isActive) lastDisplays[player] = view.playback.display
            schedule()
            return view.session
        }

        internal fun tick(affected: MutableSet<UUID>) {
            if (!isActive) return
            ticks++
            val ended = timer != null && (timer.runNumber != run || countdowns?.snapshot(timer)?.active != true)
            if (ended || remaining?.quantity == 0L) {
                affected.addAll(views.keys)
                return stop()
            }
            val settings = config ?: defaults
            if (dynamicViews.isEmpty()) return
            val sample = sample()
            val interval = settings.updateInterval
            val now = if (interval.clock == TitleManagerDuration.Clock.TICKS) ticks else sample.elapsed
            if (now / interval.quantity == lastRefresh / interval.quantity) return
            lastRefresh = now
            for (view in dynamicViews) view.session.update(view.playback.render(sample))
        }

        override fun close() {
            if (!isActive) return
            stop()
            refresh(key.audience)
        }

        internal fun stop() {
            resolveWelcome(visible = false)
            active.remove(key, this)
            binding?.close()
            binding = null
            lastDisplays.clear()
            updating.remove(this)
            updateTask()
        }
    }
}
