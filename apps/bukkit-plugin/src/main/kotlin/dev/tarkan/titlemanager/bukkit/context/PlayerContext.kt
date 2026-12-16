package dev.tarkan.titlemanager.bukkit.context

import dev.tarkan.titlemanager.animation.Animation
import dev.tarkan.titlemanager.animation.PlaybackClock
import dev.tarkan.titlemanager.animation.VariableReader
import dev.tarkan.titlemanager.animation.snapshotVariables
import dev.tarkan.titlemanager.bukkit.api.TitleManagerSessionType
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.configuration.PlaceholderConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.PlayerListConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.ScoreboardConfiguration
import dev.tarkan.titlemanager.bukkit.diagnostics.ExternalLookupCosts
import dev.tarkan.titlemanager.bukkit.diagnostics.LimitedSidebar
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilityStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeDiagnosticsService
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeSidebar
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeThreadingMode
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeVersionModule
import dev.tarkan.titlemanager.bukkit.extensions.color
import dev.tarkan.titlemanager.bukkit.integration.ExternalPlaceholderIntegration
import dev.tarkan.titlemanager.bukkit.integration.ExternalRefresh
import dev.tarkan.titlemanager.bukkit.integration.ExternalPolls
import dev.tarkan.titlemanager.bukkit.integration.ExternalRefresh.Frame
import dev.tarkan.titlemanager.bukkit.storage.PlayerStorage
import dev.tarkan.titlemanager.bukkit.text.ComponentSerializer
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.animation.AnimationParser
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import dev.tarkan.titlemanager.time.Timing
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import net.kyori.adventure.text.Component
import net.kyori.adventure.title.Title
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.koin.java.KoinJavaComponent.inject
import java.io.Closeable
import java.time.Duration
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.EmptyCoroutineContext

@OptIn(FlowPreview::class)
data class PlayerContext(val player: Player, val plugin: TitleManagerPlugin) : Closeable, PlaybackClock, VariableReader {
    override suspend fun <T> readVariables(read: () -> T): T = callRuntime(RuntimeThreadingMode.MAIN_THREAD, read)

    override fun elapsedMilliseconds() = plugin.elapsedMilliseconds()

    private val coroutineScopeManager: CoroutineScopeManager by inject(CoroutineScopeManager::class.java)
    private val intermediaryParser: IntermediaryParser by inject(IntermediaryParser::class.java)
    private val animationParser: AnimationParser<PlayerContext> by inject(AnimationParser::class.java)
    private val sharedFrames: SharedAnimationFrames by inject(SharedAnimationFrames::class.java)
    private val builtIns: BuiltInPlaceholders by inject(BuiltInPlaceholders::class.java)
    private val staticHudText: StaticHudText by inject(StaticHudText::class.java)
    private val scoreboardConfiguration: ScoreboardConfiguration by inject(ScoreboardConfiguration::class.java)
    private val playerListConfiguration: PlayerListConfiguration by inject(PlayerListConfiguration::class.java)
    private val playerStorage: PlayerStorage by inject(PlayerStorage::class.java)
    private val runtimeVersionModule: RuntimeVersionModule by inject(RuntimeVersionModule::class.java)
    private val diagnostics: RuntimeDiagnosticsService by inject(RuntimeDiagnosticsService::class.java)
    private val placeholders: PlaceholderConfiguration by inject(PlaceholderConfiguration::class.java)
    private val variables: VariablePlaceholderRegistry<PlayerContext> by inject(VariablePlaceholderRegistry::class.java)
    private val externalPlaceholderIntegration: ExternalPlaceholderIntegration by inject(ExternalPlaceholderIntegration::class.java)

    @Volatile private var closed = false
    private var sidebar: RuntimeSidebar? = null
    private var playerListSessionId = 0L
    private var scoreboardSessionId = 0L
    private var titleSessionId = 0L
    private var actionbarSessionId = 0L

    private var playerListJob: Job? = null
    private var scoreboardJob: Job? = null
    private var titleJob: Job? = null
    private var subtitleJob: Job? = null
    private var actionbarJob: Job? = null

    private fun session(capability: String) =
        plugin.hudObserver?.session(player.name, capability) ?: EmptyCoroutineContext

    fun hasScoreboard(): Boolean {
        return sidebar?.isAppliedTo(player) ?: false
    }

    fun requireSidebarCapability() {
        requireRuntimeCapability(RuntimeCapability.SIDEBAR)
    }

    fun requirePlayerListCapability() {
        requireRuntimeCapability(RuntimeCapability.PLAYER_LIST)
    }

    fun giveScoreboard() {
        requireSidebarCapability()

        if (!hasScoreboard()) {
            sidebar = callRuntimeBlocking(runtimeVersionModule.threadingPolicy.sidebar) {
                runtimeVersionModule.createSidebar(player).also {
                    if (it is LimitedSidebar) it.onTruncation = plugin.hudFormatting::truncated
                }
            }
        }
    }

    fun removeScoreboard() {
        scoreboardJob?.cancel()
        scoreboardJob = null
        val activeSidebar = sidebar ?: return
        if (player.isOnline) {
            callRuntimeBlocking(runtimeVersionModule.threadingPolicy.sidebar) {
                activeSidebar.close()
            }
        }
        if (sidebar === activeSidebar) sidebar = null
    }

    fun getScoreboardTitle(): String? {
        return sidebar?.title
    }

    fun setScoreboardTitle(title: String) {
        requireSidebarCapability()

        callRuntimeBlocking(runtimeVersionModule.threadingPolicy.sidebar) {
            sidebar?.title = plugin.hudFormatting.adapt(title)
        }
    }

    fun getScoreboardValue(index: Int): String? {
        requireScoreboardIndex(index)

        return sidebar?.get(index)
    }

    fun setScoreboardValue(index: Int, value: String) {
        requireSidebarCapability()
        requireScoreboardIndex(index)

        callRuntimeBlocking(runtimeVersionModule.threadingPolicy.sidebar) {
            sidebar?.set(index, plugin.hudFormatting.adapt(value))
        }
    }

    fun removeScoreboardValue(index: Int) {
        requireSidebarCapability()
        requireScoreboardIndex(index)

        callRuntimeBlocking(runtimeVersionModule.threadingPolicy.sidebar) {
            sidebar?.remove(index)
        }
    }

    // One handoff and at most one newer frame per animated field. Sample the
    // pending value on Bukkit's thread, after any delay in its task queue.
    private suspend fun <T : Any> Flow<T>.collectFrames(
        streaming: Boolean,
        action: suspend (T) -> Unit
    ) {
        if (!streaming) return collect(action)
        coroutineScope {
            val ended = AtomicBoolean()
            val pending = onCompletion { ended.set(true) }.conflate().produceIn(this)
            var delivered = false
            for (frame in pending) {
                coroutineScopeManager.onMain {
                    val current = pending.tryReceive().getOrNull() ?: frame
                    // Honor the explicit application even for a very short
                    // message. Later frames must not revive an expired display.
                    if (!delivered || !ended.get()) {
                        action(current)
                        delivered = true
                    }
                }
            }
        }
    }

    // Keep formatting and packet preparation off the server thread. A mixed
    // animation can change as we wait for Bukkit, so keep its newest input.
    private suspend fun <T : Any> Flow<T>.collectPersistent(
        streaming: Boolean,
        action: suspend (T, ReceiveChannel<T>?) -> Unit
    ) {
        if (!streaming) return collect { action(it, null) }
        coroutineScope {
            val pending = conflate().produceIn(this)
            for (frame in pending) action(frame, pending)
        }
    }

    private suspend fun <T> Flow<T>.timedFrames(initialDelay: Long): Flow<T> {
        // Start the timeline after the welcome delay. Debounce may flush a short
        // message on completion or let the next frame replace the first.
        delay(initialDelay)
        var first = true
        return debounce {
            if (first) {
                first = false
                0L
            } else {
                10L
            }
        }
    }

    fun sendTitle(title: String, timing: Timing = Timing.default, delay: Long = 0, exactTiming: Boolean = false): Long {
        requireRuntimeCapability(RuntimeCapability.TITLES)

        val titleAnimation = createAnimation(title, timing)
        val start = messageStart(delay, title)
        val sessionId = nextTitleSessionId()

        cancelTitleJob()
        titleJob = coroutineScopeManager.scope.launch(session(RuntimeCapability.TITLES), start) {
            titleAnimation.prepare(start).flowWithTimings(this@PlayerContext)
                .timedFrames(delay)
                .collectFrames("\${" in title) { (timings, title) ->
                    deliver(title) {
                        sendTitleTimes(timings.toTitleTimes(timing.takeIf { exactTiming }))
                        sendTitle(component(title.hudText()))
                    }
                }
        }

        return sessionId
    }

    fun sendSubtitle(subtitle: String, timing: Timing = Timing.default, delay: Long = 0, exactTiming: Boolean = false): Long {
        requireRuntimeCapability(RuntimeCapability.TITLES)

        val subtitleAnimation = createAnimation(subtitle, timing)
        val start = messageStart(delay, subtitle)
        val sessionId = nextTitleSessionId()

        cancelSubtitleJob()
        subtitleJob = coroutineScopeManager.scope.launch(session(RuntimeCapability.TITLES), start) {
            subtitleAnimation.prepare(start).flowWithTimings(this@PlayerContext)
                .timedFrames(delay)
                .collectFrames("\${" in subtitle) { (timings, title) ->
                    deliver(title) {
                        sendTitleTimes(timings.toTitleTimes(timing.takeIf { exactTiming }))
                        sendSubtitle(component(title.hudText()))
                    }
                }
        }

        return sessionId
    }

    fun sendTitleAndSubtitle(title: String, subtitle: String, timing: Timing, delay: Long = 0, exactTiming: Boolean = false): Long {
        requireRuntimeCapability(RuntimeCapability.TITLES)

        val sessionId = nextTitleSessionId()
        if (delay > 0) {
            cancelTitleJob()
            cancelSubtitleJob()
        } else {
            // The new packet sequence replaces both lines, including any empty subtitle.
            titleJob?.cancel()
            if (subtitleJob !== titleJob) subtitleJob?.cancel()
        }
        val start = messageStart(delay, title, subtitle)
        titleJob = coroutineScopeManager.scope.launch(session(RuntimeCapability.TITLES), start) {
            val titleAnimation = createAnimation(title, timing).prepare(start)
            val subtitleAnimation = createAnimation(subtitle, timing).prepare(start)

            titleAnimation.flowWithTimings(this@PlayerContext)
                .combine(subtitleAnimation.flowWithTimings(this@PlayerContext)) { titleFlow, subtitleFlow -> titleFlow to subtitleFlow }
                .timedFrames(delay)
                .collectFrames("\${" in title || "\${" in subtitle) { (title, subtitle) ->
                    deliver(title.item, subtitle.item) {
                        showTitle(Title.title(
                            component(title.item.hudText()),
                            component(subtitle.item.hudText()),
                            maxOf(title.timing, subtitle.timing).toTitleTimes(timing.takeIf { exactTiming })))
                    }
                }
        }

        subtitleJob = titleJob

        return sessionId
    }

    fun sendActionbar(message: String, delay: Long = 0): Long {
        requireRuntimeCapability(RuntimeCapability.ACTIONBAR)

        val animation = createAnimation(message)
        val start = messageStart(delay, message)
        val sessionId = nextActionbarSessionId()

        // An immediate replacement refreshes the client directly. Clearing first causes a blank frame.
        if (delay > 0) cancelActionbarJob() else actionbarJob?.cancel()
        actionbarJob = coroutineScopeManager.scope.launch(session(RuntimeCapability.ACTIONBAR), start) {
            animation.prepare(start).flow(this@PlayerContext)
                .timedFrames(delay)
                .collectFrames("\${" in message) {
                    deliver(it) { sendActionBar(component(it.hudText())) }
                }
        }

        return sessionId
    }

    private val polls by lazy { ExternalPolls(coroutineScopeManager, ::lookup) }

    private fun externalRefresh() = ExternalRefresh(
        placeholders.refreshIntervalsMilliseconds, plugin::elapsedMilliseconds, coroutineScopeManager.deadlines, polls
    )

    // Persistent fields have no expiration. A completed flow leaves its last
    // value available to combine without keeping a timer or a collector alive.
    private inner class PersistentField(
        source: String, owner: Job, inputs: BuiltInPlaceholders.Inputs?, external: ExternalRefresh
    ) {
        private val cycle: SharedAnimationFrames.Cycle?
        val animated get() = streaming || playback != null
        val streaming: Boolean
        private val playback: SharedAnimationFrames.Cycle.Playback?
        private val fixed: String?
        // The roster is already coalesced once per tick. A second trailing
        // debounce can leave counts stale indefinitely on a busy server.
        val settled: Boolean
        val frames: Flow<Frame>

        init {
            val refresh = inputs?.refresh(source)
            val line = intermediaryParser.parseLine(source)
            val text = line.text
            val shared = if ("\${" in text) sharedFrames.acquire(line, owner) else null
            cycle = shared?.cycle
            streaming = shared != null && cycle == null
            playback = cycle?.takeIf { it.constant == null }?.Playback(this@PlayerContext)
            if (shared != null || "%{" in text || ExternalRefresh.token.containsMatchIn(text)) {
                fixed = null
                val animation = shared?.prepared?.playback ?: animationParser.parseAnimation(line)
                val raw = animation.flow(this@PlayerContext, isInfinite = true)
                frames = when {
                    cycle?.constant != null -> flowOf(Frame(cycle.constant))
                    playback != null -> playback.changes(coroutineScopeManager.deadlines)
                    refresh == BuiltInPlaceholders.Refresh.ONCE -> raw.take(1).map { Frame(it) }
                    refresh == BuiltInPlaceholders.Refresh.ROSTER || refresh == BuiltInPlaceholders.Refresh.ON_CHANGE -> raw.map { Frame(it) }
                    else -> external.frames(raw)
                }
            } else {
                fixed = staticHudText.render(source, text)
                frames = flowOf(Frame(fixed))
            }
            settled = fixed != null || refresh == BuiltInPlaceholders.Refresh.ONCE || refresh == BuiltInPlaceholders.Refresh.ROSTER
        }

        suspend fun duringHandoff(action: suspend () -> Unit) {
            if (playback == null) action()
            else playback.deliver(action)
        }

        fun current(prepared: String, pending: Frame?): String = when {
            pending != null -> render(pending)
            playback != null -> playback.current()
            else -> prepared
        }

        private var previous: String? = null
        private var rendered = ""

        fun render(input: Frame): String {
            if (fixed != null) return fixed
            if (playback != null) return playback.current()
            val frame = input.expand(::lookup)
            if (cycle != null) return cycle.render(frame)
            if (frame != previous) {
                plugin.hudObserver?.render()
                rendered = plugin.hudFormatting.adapt(frame.color())
                previous = frame
            }
            return rendered
        }
    }

    // A busy animation may have no quiet interval, especially when two
    // Player list fields change independently. Keep the latest value but
    // count the interval from the first pending change until delivery.
    private fun <T> Flow<T>.displayFrames(
        interval: Long,
        animated: Boolean,
        mustFlush: (T) -> Boolean
    ): Flow<T> {
        var first = true
        var pendingSince = Long.MIN_VALUE
        val frames = debounce { value ->
            when {
                first || mustFlush(value) -> {
                    first = false
                    0L
                }
                !animated -> interval
                else -> {
                    val now = plugin.elapsedMilliseconds()
                    if (pendingSince == Long.MIN_VALUE) pendingSince = now
                    (interval - (now - pendingSince)).coerceAtLeast(0L)
                }
            }
        }
        return if (animated) frames.onEach { pendingSince = Long.MIN_VALUE } else frames
    }

    // A raw or fractional clock can emit every tick. Trailing debounce alone
    // never delivers those updates if the configured interval exceeds a tick.
    private fun clockDeadline(interval: Long, first: String, second: String = ""): (() -> Boolean)? {
        if (interval <= 50L || !(first.hasClock() || second.hasClock())) return null
        var last = plugin.elapsedMilliseconds()
        return {
            val now = plugin.elapsedMilliseconds()
            (now - last >= interval).also { due -> if (due) last = now }
        }
    }

    private fun String.hasClock() = "%{" in this && contains("-time}", ignoreCase = true)

    fun setPlayerListHeaderAndFooter(
        header: String,
        footer: String,
        updateIntervalMilliseconds: Long = playerListConfiguration.updateIntervalMilliseconds
    ): Long {
        requirePlayerListCapability()

        val sessionId = nextPlayerListSessionId()

        playerListJob?.cancel()
        val inputs = if ("%{" in header || "%{" in footer) {
            callRuntimeBlocking(RuntimeThreadingMode.MAIN_THREAD) { builtIns.bind(this, listOf(header, footer)) }
        } else null
        playerListJob = coroutineScopeManager.scope.launch(session(RuntimeCapability.PLAYER_LIST) + (inputs ?: EmptyCoroutineContext)) {
            val delivery = runtimeVersionModule.createPlayerList { text ->
                val parsed = component(text)
                // Adjacent spans can repeat the same RGB color with distinct color objects.
                if (parsed.children().isNotEmpty() && (text.contains("§x", ignoreCase = true) || text.contains("§#"))) {
                    parsed.compact()
                } else parsed
            }
            val clockDue = clockDeadline(updateIntervalMilliseconds, header, footer)
            val external = externalRefresh()
            val top = PersistentField(header, coroutineContext.job, inputs, external)
            val bottom = PersistentField(footer, coroutineContext.job, inputs, external)
            val immediate = top.settled && bottom.settled
            top.frames
                .combine(bottom.frames) { headerFlow, footerFlow -> headerFlow to footerFlow }
                .displayFrames(updateIntervalMilliseconds, top.animated || bottom.animated) {
                    immediate || it.first.mustFlush(updateIntervalMilliseconds) || it.second.mustFlush(updateIntervalMilliseconds) ||
                        clockDue?.invoke() == true
                }
                .collectPersistent(top.streaming || bottom.streaming) { (headerText, footerText), pending ->
                    deliver(headerText.needsLookup || footerText.needsLookup) {
                        val headerValue = top.render(headerText)
                        val footerValue = bottom.render(footerText)
                        if (delivery.update(headerValue, footerValue)) {
                            top.duringHandoff {
                                bottom.duringHandoff {
                                    callRuntime(runtimeVersionModule.threadingPolicy.playerList) {
                                        val newer = pending?.tryReceive()?.getOrNull()
                                        val currentHeader = top.current(headerValue, newer?.first)
                                        val currentFooter = bottom.current(footerValue, newer?.second)
                                        if (headerValue != currentHeader || footerValue != currentFooter) {
                                            delivery.update(currentHeader, currentFooter)
                                        }
                                        delivery.send(player)
                                    }
                                }
                            }
                        }
                    }
                }
        }.also { job ->
            if (inputs != null) job.invokeOnCompletion { inputs.close() }
        }

        return sessionId
    }

    private suspend fun PersistentField.collectSidebar(
        interval: Long,
        clockDue: (() -> Boolean)?,
        send: (String) -> Unit
    ) {
        var delivered: String? = null
        frames.displayFrames(interval, animated) {
            settled || it.mustFlush(interval) || clockDue?.invoke() == true
        }.collectPersistent(streaming) { input, pending ->
            deliver(input.needsLookup) {
                val prepared = render(input)
                if (delivered != prepared) {
                    duringHandoff {
                        callRuntime(runtimeVersionModule.threadingPolicy.sidebar) {
                            val latest = current(prepared, pending?.tryReceive()?.getOrNull())
                            if (delivered != latest) {
                                plugin.hudObserver?.conversion()
                                send(latest)
                                delivered = latest
                            }
                        }
                    }
                }
            }
        }
    }

    fun setScoreboard(
        title: String,
        content: List<String>,
        updateIntervalMilliseconds: Long = scoreboardConfiguration.updateIntervalMilliseconds
    ): Long {
        requireSidebarCapability()
        require(content.size <= MAX_SCOREBOARD_LINES) {
            "Sidebars support at most $MAX_SCOREBOARD_LINES lines. Lines provided: ${content.size}"
        }
        require(updateIntervalMilliseconds > 0) { "Scoreboard update interval must be greater than zero milliseconds" }

        val sessionId = nextScoreboardSessionId()
        cancelScoreboardJob()
        giveScoreboard()
        val target = checkNotNull(sidebar)

        val inputs = if ("%{" in title || content.any { "%{" in it }) {
            callRuntimeBlocking(RuntimeThreadingMode.MAIN_THREAD) { builtIns.bind(this, content + title) }
        } else null
        scoreboardJob = coroutineScopeManager.scope.launch(session(RuntimeCapability.SIDEBAR) + (inputs ?: EmptyCoroutineContext)) {
            val external = externalRefresh()
            for ((index, line) in content.withIndex()) {
                ensureActive()

                this.launch {
                    val row = PersistentField(line, coroutineContext.job, inputs, external)
                    row.collectSidebar(updateIntervalMilliseconds, clockDeadline(updateIntervalMilliseconds, line)) {
                        target.set(index + 1, it)
                    }
                }
            }

            val heading = PersistentField(title, coroutineContext.job, inputs, external)
            heading.collectSidebar(updateIntervalMilliseconds, clockDeadline(updateIntervalMilliseconds, title)) {
                target.title = it
            }
        }.also { job ->
            if (inputs != null) job.invokeOnCompletion { inputs.close() }
        }

        return sessionId
    }

    fun cancelPlayerListJob() {
        val job = playerListJob ?: return
        job.cancel()

        if (player.isOnline) {
            callRuntimeBlocking(runtimeVersionModule.threadingPolicy.playerList) {
                runtimeVersionModule.sendPlayerListHeaderAndFooter(player, Component.empty(), Component.empty())
            }
        }
        if (playerListJob === job) playerListJob = null
    }

    fun cancelTitleJob() {
        val job = titleJob ?: return
        val shared = subtitleJob === job
        job.cancel()

        if (player.isOnline) {
            callRuntimeBlocking(runtimeVersionModule.threadingPolicy.title) {
                if (shared) runtimeVersionModule.clearTitleAndSubtitle(player)
                else runtimeVersionModule.sendTitle(player, Component.empty())
            }
        }
        if (titleJob === job) titleJob = null
        if (subtitleJob === job) subtitleJob = null
    }

    fun cancelSubtitleJob() {
        val job = subtitleJob ?: return
        job.cancel()

        if (player.isOnline) {
            callRuntimeBlocking(runtimeVersionModule.threadingPolicy.title) {
                runtimeVersionModule.sendSubtitle(player, Component.empty())
            }
        }
        if (subtitleJob === job) subtitleJob = null
    }

    fun cancelScoreboardJob() = removeScoreboard()

    fun cancelActionbarJob() {
        val job = actionbarJob ?: return
        job.cancel()

        if (player.isOnline) {
            callRuntimeBlocking(runtimeVersionModule.threadingPolicy.actionbar) {
                runtimeVersionModule.sendActionBar(player, Component.empty())
            }
        }
        if (actionbarJob === job) actionbarJob = null
    }

    fun cancelSession(type: TitleManagerSessionType, sessionId: Long) {
        if (closed) return
        // Check ownership on the same thread that clears the display. A replacement
        // may have arrived while an off-thread caller was waiting for Bukkit.
        callRuntimeBlocking(RuntimeThreadingMode.MAIN_THREAD) {
            if (closed) return@callRuntimeBlocking
            when (type) {
                TitleManagerSessionType.TITLE -> if (titleSessionId == sessionId) cancelTitleJob()
                TitleManagerSessionType.ACTIONBAR -> if (actionbarSessionId == sessionId) cancelActionbarJob()
                TitleManagerSessionType.PLAYER_LIST -> if (playerListSessionId == sessionId) cancelPlayerListJob()
                TitleManagerSessionType.SIDEBAR -> if (scoreboardSessionId == sessionId) cancelScoreboardJob()
            }
        }
    }

    override fun close() {
        closed = true
        cancelPlayerListJob()
        cancelTitleJob()
        cancelSubtitleJob()
        cancelActionbarJob()
        cancelScoreboardJob()
        runtimeVersionModule.release(player)
    }

    fun setConfigScoreboard() {
        val config = scoreboardConfiguration.worlds.getOrDefault(player.world.name, scoreboardConfiguration)
        val playerInfo = playerStorage.get(player)

        cancelScoreboardJob()

        if (!config.enabled || !playerInfo.isSidebarEnabled) {
            return
        }

        setScoreboard(config.title, config.content.split('\n'), config.updateIntervalMilliseconds)
    }

    fun setConfigPlayerList() {
        val config = playerListConfiguration.worlds.getOrDefault(player.world.name, playerListConfiguration)
        val playerInfo = playerStorage.get(player)

        if (!config.enabled || !playerInfo.isPlayerListEnabled) {
            cancelPlayerListJob()

            return
        }

        setPlayerListHeaderAndFooter(config.header, config.footer, config.updateIntervalMilliseconds)
    }

    // Capture direct Bukkit values before the next tick changes the world clock.
    // Delayed messages read fresh values at playback, after the welcome delay.
    private fun messageStart(delay: Long, first: String, second: String = "") =
        if (delay == 0L && ("%{" in first || "%{" in second) && Bukkit.isPrimaryThread()) {
            CoroutineStart.UNDISPATCHED
        } else CoroutineStart.DEFAULT

    private fun Animation<PlayerContext, String>.prepare(start: CoroutineStart) =
        if (start == CoroutineStart.UNDISPATCHED) snapshotVariables(this@PlayerContext) else this

    private fun createAnimation(line: String, timing: Timing = Timing.default): Animation<PlayerContext, String> {
        val parsedLine = intermediaryParser.parseLine(line, timing)

        return animationParser.parseAnimation(parsedLine)
    }

    private fun lookup(token: String, provider: String = ExternalLookupCosts.providerName(token)): String {
        val start = System.nanoTime()
        try {
            return when (token) {
                "%{balance}", "%{group}" -> variables[token.substring(2, token.lastIndex)]!!.compile(null).replace(this)
                else -> externalPlaceholderIntegration.replace(player, token)
            }
        } finally {
            diagnostics.externalCosts.record(provider, System.nanoTime() - start)
        }
    }

    // One-shot messages resolve fresh values and deliver in the same server turn.
    private suspend inline fun deliver(
        text: String,
        subtitle: String = "",
        crossinline action: suspend () -> Unit
    ) {
        deliver(ExternalRefresh.token.containsMatchIn(text) || ExternalRefresh.token.containsMatchIn(subtitle), action)
    }

    private suspend inline fun deliver(needsLookup: Boolean, crossinline action: suspend () -> Unit) {
        if (needsLookup) {
            coroutineScopeManager.onMain { action() }
        } else action()
    }

    private fun String.hudText(): String {
        plugin.hudObserver?.render()
        return plugin.hudFormatting.adapt(ExternalRefresh.token.replace(this) { lookup(it.value) }.color())
    }

    private fun component(text: String): Component {
        plugin.hudObserver?.conversion()
        return ComponentSerializer.deserialize(text)
    }

    private companion object {
        const val MAX_SCOREBOARD_LINES = 15
    }

    private fun Timing.toTitleTimes(commandTiming: Timing?): Title.Times {
        // Keep the existing one-second overlap for static animation frames.
        val overlap = if (this != commandTiming && fadeInMilliseconds == 0u && fadeOutMilliseconds == 0u) 1000L else 0L
        return Title.Times.times(
            Duration.ofMillis(fadeInMilliseconds.toLong()),
            Duration.ofMillis(stayMilliseconds.toLong() + overlap),
            Duration.ofMillis(fadeOutMilliseconds.toLong())
        )
    }

    private suspend fun sendTitleTimes(times: Title.Times) {
        callRuntime(runtimeVersionModule.threadingPolicy.title) {
            runtimeVersionModule.sendTitleTimes(player, times)
        }
    }

    private suspend fun sendTitle(title: Component) {
        callRuntime(runtimeVersionModule.threadingPolicy.title) {
            runtimeVersionModule.sendTitle(player, title)
        }
    }

    private suspend fun sendSubtitle(subtitle: Component) {
        callRuntime(runtimeVersionModule.threadingPolicy.title) {
            runtimeVersionModule.sendSubtitle(player, subtitle)
        }
    }

    private suspend fun showTitle(title: Title) {
        callRuntime(runtimeVersionModule.threadingPolicy.title) {
            runtimeVersionModule.showTitle(player, title)
        }
    }

    private suspend fun sendActionBar(actionBar: Component) {
        callRuntime(runtimeVersionModule.threadingPolicy.actionbar) {
            runtimeVersionModule.sendActionBar(player, actionBar)
        }
    }

    private fun requireScoreboardIndex(index: Int) {
        require(index in 1..MAX_SCOREBOARD_LINES) {
            "Index needs to be in the range of 1 to $MAX_SCOREBOARD_LINES (1 and $MAX_SCOREBOARD_LINES inclusive). Index provided: $index"
        }
    }

    private fun requireRuntimeCapability(capability: String) {
        val status = runtimeVersionModule.capabilities.singleOrNull { it.name == capability }
        if (status?.status == RuntimeCapabilityStatus.AVAILABLE) {
            return
        }

        val statusDescription = status?.let { "${it.status} (${it.detail})" } ?: "missing"
        throw UnsupportedOperationException(
            "Runtime module '${runtimeVersionModule.displayName}' does not support capability '$capability': $statusDescription"
        )
    }

    private suspend fun <T> callRuntime(threadingMode: String, operation: () -> T): T {
        if (threadingMode != RuntimeThreadingMode.MAIN_THREAD || Bukkit.isPrimaryThread()) {
            return operation()
        }

        return coroutineScopeManager.onMain {
            operation()
        }
    }

    private fun <T> callRuntimeBlocking(threadingMode: String, operation: () -> T): T {
        if (threadingMode != RuntimeThreadingMode.MAIN_THREAD || Bukkit.isPrimaryThread()) {
            return operation()
        }

        return runBlocking {
            coroutineScopeManager.onMain {
                operation()
            }
        }
    }

    private fun nextTitleSessionId(): Long {
        titleSessionId += 1
        return titleSessionId
    }

    private fun nextActionbarSessionId(): Long {
        actionbarSessionId += 1
        return actionbarSessionId
    }

    private fun nextPlayerListSessionId(): Long {
        playerListSessionId += 1
        return playerListSessionId
    }

    private fun nextScoreboardSessionId(): Long {
        scoreboardSessionId += 1
        return scoreboardSessionId
    }
}
