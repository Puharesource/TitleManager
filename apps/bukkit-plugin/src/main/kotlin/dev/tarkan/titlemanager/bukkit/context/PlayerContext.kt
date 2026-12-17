package dev.tarkan.titlemanager.bukkit.context

import dev.tarkan.titlemanager.animation.firstFrame
import dev.tarkan.titlemanager.animation.mapFrames
import dev.tarkan.titlemanager.bukkit.animation.HudFrame
import dev.tarkan.titlemanager.animation.AnimationTimeline
import dev.tarkan.titlemanager.animation.TimelineAnimation
import dev.tarkan.titlemanager.bukkit.animation.BossBarAnimations
import dev.tarkan.titlemanager.bukkit.animation.MiniMessageAnimations
import dev.tarkan.titlemanager.bukkit.api.Sidebar
import dev.tarkan.titlemanager.bukkit.api.BossBarDisplay
import dev.tarkan.titlemanager.bukkit.api.BossBarSession
import dev.tarkan.titlemanager.bukkit.diagnostics.BossBarSupport
import dev.tarkan.titlemanager.bukkit.countdown.CountdownService
import dev.tarkan.titlemanager.bukkit.configuration.MAX_SCOREBOARD_LINES
import dev.tarkan.titlemanager.bukkit.plugin.PlayerSnapshot
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.api.ActionbarSuspension
import dev.tarkan.titlemanager.bukkit.configuration.ActionbarConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.WelcomeActionbarConfigurationPart
import dev.tarkan.titlemanager.bukkit.configuration.AdvancedConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.AnnouncementChatLine
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.ChatClick
import dev.tarkan.titlemanager.bukkit.configuration.MessageActionbar
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.api.internal.toComponent
import dev.tarkan.titlemanager.bukkit.api.internal.toRichText
import dev.tarkan.titlemanager.bukkit.configuration.PlayerListConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.ScoreboardConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.SidebarLayout
import dev.tarkan.titlemanager.bukkit.configuration.prepare
import dev.tarkan.titlemanager.bukkit.diagnostics.LimitedSidebar
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilityStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeSidebar
import dev.tarkan.titlemanager.bukkit.diagnostics.SidebarScore
import dev.tarkan.titlemanager.bukkit.diagnostics.SidebarText
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeThreadingMode
import dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.hasFont
import dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.spigotSupportsShadows
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeVersionModule
import dev.tarkan.titlemanager.bukkit.extensions.color
import dev.tarkan.titlemanager.bukkit.integration.ExternalPlaceholderIntegration
import dev.tarkan.titlemanager.bukkit.integration.LITERAL_PERCENT
import dev.tarkan.titlemanager.bukkit.storage.PlayerStorage
import dev.tarkan.titlemanager.bukkit.text.ComponentSerializer
import dev.tarkan.titlemanager.bukkit.text.RecipientPortrait
import dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.sendSpigotChat
import dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.sendLegacySpigotChat
import dev.tarkan.titlemanager.bukkit.text.toComponent
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.animation.AnimationParser
import dev.tarkan.titlemanager.text.RichText
import dev.tarkan.titlemanager.time.Timing
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.title.Title
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitRunnable
import org.koin.java.KoinJavaComponent.inject
import java.io.Closeable
import java.time.Duration
import kotlin.time.TimeMark

@OptIn(FlowPreview::class)
data class PlayerContext(val player: Player, val plugin: TitleManagerPlugin) : Closeable {
    // A connection can span several configuration reloads. Bind lazy dependencies
    // to the current runtime without replacing session handles or their clocks.
    private class Runtime {
        val countdowns: CountdownService by inject(CountdownService::class.java)
        val coroutineScopeManager: CoroutineScopeManager by inject(CoroutineScopeManager::class.java)
        val intermediaryParser: IntermediaryParser by inject(IntermediaryParser::class.java)
        val bossBarAnimations: BossBarAnimations by inject(BossBarAnimations::class.java)
        val miniMessageAnimations: MiniMessageAnimations by inject(MiniMessageAnimations::class.java)
        val animationParser: AnimationParser<PlayerContext> by inject(AnimationParser::class.java)
        val actionbarConfiguration: ActionbarConfiguration by inject(ActionbarConfiguration::class.java)
        val configuration: ConfigurationManager by inject(ConfigurationManager::class.java)
        val advancedConfiguration: AdvancedConfiguration by inject(AdvancedConfiguration::class.java)
        val scoreboardConfiguration: ScoreboardConfiguration by inject(ScoreboardConfiguration::class.java)
        val playerListConfiguration: PlayerListConfiguration by inject(PlayerListConfiguration::class.java)
        val playerStorage: PlayerStorage by inject(PlayerStorage::class.java)
        val runtimeVersionModule: RuntimeVersionModule by inject(RuntimeVersionModule::class.java)
        val externalPlaceholderIntegration: ExternalPlaceholderIntegration by inject(ExternalPlaceholderIntegration::class.java)
    }

    @Volatile private var runtime = Runtime()
    private val coroutineScopeManager get() = runtime.coroutineScopeManager
    private val intermediaryParser get() = runtime.intermediaryParser
    private val miniMessageAnimations get() = runtime.miniMessageAnimations
    private val animationParser get() = runtime.animationParser
    internal fun icons() = miniMessageAnimations.icons(this)
    internal val namedStyles get() = miniMessageAnimations.namedStyles
    internal val countdowns get() = if (advancedConfiguration.usingConfig) runtime.countdowns else null
    internal val actionbarConfiguration get() = runtime.actionbarConfiguration
    private val advancedConfiguration get() = runtime.advancedConfiguration
    private val scoreboardConfiguration get() = runtime.scoreboardConfiguration
    private val playerListConfiguration get() = runtime.playerListConfiguration
    private val playerStorage get() = runtime.playerStorage
    private val runtimeVersionModule get() = runtime.runtimeVersionModule
    private val externalPlaceholderIntegration get() = runtime.externalPlaceholderIntegration

    internal fun expandExternal(text: String): String =
        if ('%' in text) externalPlaceholderIntegration.replace(player, text) else text

    internal val uuid by lazy { player.uniqueId.toString() }
    private var snapshot: PlayerSnapshot? = null

    @Synchronized
    internal fun playerSnapshot(): PlayerSnapshot {
        val tick = player.ticksLived
        return snapshot?.takeIf { it.tick == tick } ?: PlayerSnapshot(tick, this).also { snapshot = it }
    }

    private var sidebar: RuntimeSidebar? = null
    private var playerListSessionId = 0L
    private var scoreboardSessionId = 0L
    private var titleSessionId = 0L
    private var subtitleSessionId = 0L
    private var actionbarSessionId = 0L
    private var lastPlayerListHeaderAndFooter: Pair<Component, Component>? = null
    private var lastScoreboardTitle: SidebarText? = null
    private data class RenderedRow(val text: SidebarText, val score: SidebarScore)
    private val lastScoreboardValues = mutableMapOf<Int, RenderedRow>()

    private var playerListJob: Job? = null
        set(value) {
            cancelPlayerListJob()

            field = value
        }

    private var scoreboardJob: Job? = null
        set(value) {
            field?.cancel()

            field = value
        }

    private var titleJob: Job? = null
    private var subtitleJob: Job? = null
    private var pendingWelcome: Job? = null
    private var welcomeSessionId: Long? = null
    private var backgroundPlayback: DisplayPlayback? = null
    private val actionbarSuspensions = mutableMapOf<Any, Plugin>()
    internal val actionbarSuspended get() = actionbarSuspensions.isNotEmpty()
    private var foreground: ActionbarDisplay? = null
    private var visibleActionbar: ActionbarDisplay? = null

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
        val activeSidebar = sidebar ?: return

        sidebar = null
        lastScoreboardTitle = null
        lastScoreboardValues.clear()
        callRuntimeBlocking(runtimeVersionModule.threadingPolicy.sidebar) {
            activeSidebar.close()
        }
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

    private fun literal(text: RichText): Component {
        val formatting = plugin.hudFormatting
        return text.toComponent(formatting::titleColor, formatting::spriteAtlas, keepFallback = true) {
            miniMessageAnimations.resolve(it, this)
        }
    }

    fun sendTitle(title: RichText, timing: Timing): Long {
        requireRuntimeCapability(RuntimeCapability.TITLES)
        val message = Title.title(literal(title), Component.empty(), timing.toTitleTimes(null))
        val sessionId = nextTitleSessionId()
        subtitleSessionId = sessionId
        cancelTitleJob()
        cancelSubtitleJob()
        titleJob = coroutineScopeManager.scope.launch {
            callRuntime(runtimeVersionModule.threadingPolicy.title) {
                deliverTitle(message)
            }
        }
        subtitleJob = titleJob
        return sessionId
    }

    // String APIs and commands stay legacy. Configuration callers pass their
    // feature override, with null meaning the global setting in advanced.yml.
    fun sendTitle(title: String, timing: Timing = Timing.default, delay: Long = 0, exactTiming: Boolean = false, format: TextFormat? = TextFormat.LEGACY): Long {
        requireRuntimeCapability(RuntimeCapability.TITLES)

        val titleAnimation: TimelineAnimation<PlayerContext, HudFrame> = createAnimation(title, format, timing)
        val sessionId = nextTitleSessionId()

        cancelTitleJob()
        titleJob = coroutineScopeManager.scope.launch {
            var firstValue = true

            if (titleAnimation.refreshWhileVisible) {
                playLiveTitle(titleAnimation, null, timing, delay, exactTiming, format)
                return@launch
            }
            titleAnimation.flowWithTimings(this@PlayerContext)
                .debounce {
                    if (firstValue) {
                        firstValue = false
                        delay
                    } else {
                        10L
                    }
                }
                .collect { (timings, title) ->
                    sendTitleTimes(timings.toTitleTimes(timing.takeIf { exactTiming }))
                    sendTitle(title.component(format))
                }
        }

        return sessionId
    }

    fun sendSubtitle(subtitle: String, timing: Timing = Timing.default, delay: Long = 0, exactTiming: Boolean = false, format: TextFormat? = TextFormat.LEGACY): Long {
        requireRuntimeCapability(RuntimeCapability.TITLES)

        val subtitleAnimation: TimelineAnimation<PlayerContext, HudFrame> = createAnimation(subtitle, format, timing)
        val sessionId = nextSubtitleSessionId()

        cancelSubtitleJob()
        subtitleJob = coroutineScopeManager.scope.launch {
            var firstValue = true

            if (subtitleAnimation.refreshWhileVisible) {
                playLiveTitle(null, subtitleAnimation, timing, delay, exactTiming, format)
                return@launch
            }
            subtitleAnimation.flowWithTimings(this@PlayerContext)
                .debounce {
                    if (firstValue) {
                        firstValue = false
                        delay
                    } else {
                        10L
                    }
                }
                .collect { (timings, title) ->
                    sendTitleTimes(timings.toTitleTimes(timing.takeIf { exactTiming }))
                    sendSubtitle(title.component(format))
                }
        }

        return sessionId
    }

    fun sendTitleAndSubtitle(title: String, subtitle: String, timing: Timing, delay: Long = 0, exactTiming: Boolean = false, format: TextFormat? = TextFormat.LEGACY): Long =
        sendTitleAndSubtitle(title, subtitle, timing, delay, exactTiming, format, null)

    internal fun sendTitleAndSubtitle(
        title: String, subtitle: String, timing: Timing, delay: Long = 0, exactTiming: Boolean,
        format: TextFormat?, delivered: (() -> Unit)?
    ): Long {
        requireRuntimeCapability(RuntimeCapability.TITLES)

        val sessionId = nextTitleSessionId()
        subtitleSessionId = sessionId
        cancelTitleJob()
        cancelSubtitleJob()
        // The unified Welcome timer already dispatched to the server thread on the due tick.
        val start = if (delivered != null) CoroutineStart.UNDISPATCHED else CoroutineStart.DEFAULT
        titleJob = coroutineScopeManager.scope.launch(start = start) {
            val titleAnimation = createAnimation(title, format, timing)
            val subtitleAnimation = createAnimation(subtitle, format, timing)
            if (delivered != null || titleAnimation.refreshWhileVisible || subtitleAnimation.refreshWhileVisible) {
                playLiveTitle(titleAnimation, subtitleAnimation, timing, delay, exactTiming, format, delivered)
                return@launch
            }

            var firstValue = true

            titleAnimation.flowWithTimings(this@PlayerContext)
                .combine(subtitleAnimation.flowWithTimings(this@PlayerContext)) { titleFlow, subtitleFlow -> titleFlow to subtitleFlow }
                .debounce {
                    if (firstValue) {
                        firstValue = false
                        delay
                    } else {
                        10L
                    }
                }
                .collect { (title, subtitle) ->
                    showTitle(Title.title(
                        title.item.component(format),
                        subtitle.item.component(format),
                        maxOf(title.timing, subtitle.timing).toTitleTimes(timing.takeIf { exactTiming })), delivered)
                }
        }

        subtitleJob = titleJob

        return sessionId
    }

    // Read live timelines only on the server thread. A job owns its task through replacement and reload.
    private suspend fun onDisplayTicks(interval: Long = 0, immediate: Boolean = false, update: (Long) -> Boolean) =
        suspendCancellableCoroutine<Unit> { continuation ->
            val first = if (immediate) plugin.elapsedTimeSource.markNow() else null
            if (immediate && !update(0L)) {
                continuation.resumeWith(Result.success(Unit))
                return@suspendCancellableCoroutine
            }
            val timer = object : BukkitRunnable() {
                private var start: TimeMark? = first
                private var last = -interval

                override fun run() {
                    if (!continuation.isActive) return
                    val origin = start ?: plugin.elapsedTimeSource.markNow().also { start = it }
                    val elapsed = origin.elapsedNow().inWholeMilliseconds
                    if (elapsed - last < interval) return
                    last = elapsed
                    try {
                        if (update(elapsed)) return
                        cancel()
                        continuation.resumeWith(Result.success(Unit))
                    } catch (failure: Throwable) {
                        cancel()
                        continuation.resumeWith(Result.failure(failure))
                    }
                }
            }.runTaskTimer(plugin, 1L, 1L)
            continuation.invokeOnCancellation { timer.cancel() }
        }

    private suspend fun playLiveTitle(
        title: TimelineAnimation<PlayerContext, HudFrame>?, subtitle: TimelineAnimation<PlayerContext, HudFrame>?,
        timing: Timing, wait: Long, exactTiming: Boolean, format: TextFormat?, delivered: (() -> Unit)? = null
    ) {
        delay(wait)
        val top = title?.let { DisplayPlayback(it, format, loop = false) }
        val bottom = subtitle?.let { DisplayPlayback(it, format, loop = false) }
        val times = timing.toTitleTimes(timing.takeIf { exactTiming })
        val fadeIn = times.fadeIn().toMillis()
        val stayEnd = fadeIn + times.stay().toMillis()
        val end = stayEnd + times.fadeOut().toMillis()
        var lastTitle: Component? = null
        var lastSubtitle: Component? = null
        // Every Title packet resets the client's display clock. Preserve the original deadline.
        onDisplayTicks(immediate = delivered != null) { elapsed ->
            if (elapsed >= end && elapsed > 0) return@onDisplayTicks false
            if (elapsed == 0L) {
                top?.restart()
                bottom?.restart()
            }
            val current = top?.current()
            val caption = bottom?.current()
            if (current != lastTitle || caption != lastSubtitle) {
                val remaining = Title.Times.times(
                    Duration.ofMillis((fadeIn - elapsed).coerceAtLeast(0)),
                    Duration.ofMillis((stayEnd - maxOf(elapsed, fadeIn)).coerceAtLeast(0)),
                    Duration.ofMillis((end - maxOf(elapsed, stayEnd)).coerceAtLeast(0))
                )
                // Bukkit always writes both lines. Send the pair together even if only one changed.
                if (current != null && caption != null) {
                    deliverTitle(Title.title(current, caption, remaining))
                    delivered?.invoke()
                } else {
                    runtimeVersionModule.sendTitleTimes(player, remaining)
                    current?.let { runtimeVersionModule.sendTitle(player, it.titleLine("Title")) }
                    caption?.let { runtimeVersionModule.sendSubtitle(player, it.titleLine("subtitle")) }
                }
                lastTitle = current
                lastSubtitle = caption
            }
            title?.refreshWhileVisible == true || subtitle?.refreshWhileVisible == true ||
                top?.hasMoreFrames == true || bottom?.hasMoreFrames == true
        }
    }

    fun sendActionbar(
        message: String,
        delay: Long = 0,
        format: TextFormat? = TextFormat.LEGACY,
        lifetime: ActionbarLifetime = ActionbarLifetime.Native,
        animationMode: ActionbarAnimationMode = ActionbarAnimationMode.LOOP,
        messageId: String? = null
    ): Long = sendActionbar(message, delay, format, lifetime, animationMode, messageId, null)

    private fun sendActionbar(
        message: String, delay: Long, format: TextFormat?, lifetime: ActionbarLifetime,
        animationMode: ActionbarAnimationMode, messageId: String?, delivered: (() -> Unit)?
    ): Long {
        requireRuntimeCapability(RuntimeCapability.ACTIONBAR)

        val animation: TimelineAnimation<PlayerContext, HudFrame> = createAnimation(message, format)
        stopActionbar()
        val display = ActionbarDisplay(lifetime, source = message, messageId = messageId, format = format, mode = animationMode, delivered = delivered)
        foreground = display
        visibleActionbar = display
        display.start(animation, delay)
        return display.sessionId
    }

    private fun ActionbarDisplay.start(animation: TimelineAnimation<PlayerContext, HudFrame>, delay: Long) {
        job?.cancel()
        val native = lifetime == ActionbarLifetime.Native
        val updated = if (native && !animation.refreshWhileVisible && delivered == null) null else {
            DisplayPlayback(animation, format, !native && mode == ActionbarAnimationMode.LOOP,
                actionbarConfiguration.updateIntervalMilliseconds)
        }
        playback = updated
        // An edit to a running timeline needs no second first-frame job.
        if (updated != null && timer != null) {
            if (!actionbarSuspended) timer?.present(updated.current())
            return
        }
        val start = if (delivered != null) CoroutineStart.UNDISPATCHED else CoroutineStart.DEFAULT
        job = plugin.actionbarJobs.scope.launch(start = start) {
            if (updated != null) {
                delay(delay)
                send()
                return@launch
            }
            var firstValue = true

            animation.flow(this@PlayerContext)
                .debounce {
                    if (firstValue) {
                        firstValue = false
                        delay
                    } else {
                        10L
                    }
                }
                .collect {
                    val frame = it.component(format)
                    send(frame)
                }
        }
    }

    fun setPlayerListHeaderAndFooter(
        header: String,
        footer: String,
        updateIntervalMilliseconds: Long = playerListConfiguration.updateIntervalMilliseconds,
        format: TextFormat? = TextFormat.LEGACY
    ): Long {
        requirePlayerListCapability()

        val sessionId = nextPlayerListSessionId()

        playerListJob = coroutineScopeManager.scope.launch {
            val headerAnimation = createAnimation(header, format)
            val footerAnimation = createAnimation(footer, format)
            if (headerAnimation.refreshWhileVisible || footerAnimation.refreshWhileVisible) {
                val top = DisplayPlayback(headerAnimation, format, loop = true)
                val bottom = DisplayPlayback(footerAnimation, format, loop = true)
                onDisplayTicks(updateIntervalMilliseconds) {
                    val current = top.current() to bottom.current()
                    if (current != lastPlayerListHeaderAndFooter) {
                        lastPlayerListHeaderAndFooter = current
                        deliverPlayerList(current.first, current.second)
                    }
                    true
                }
                return@launch
            }

            var firstValue = true

            headerAnimation.flow(this@PlayerContext, isInfinite = true)
                .combine(footerAnimation.flow(this@PlayerContext, isInfinite = true)) { headerFlow, footerFlow -> headerFlow to footerFlow }
                .debounce {
                    if (firstValue) {
                        firstValue = false
                        0L
                    } else {
                        updateIntervalMilliseconds
                    }
                }
                .collect { (headerText, footerText) ->
                    val headerLine = headerText.component(format)
                    val footerLine = footerText.component(format)
                    val playerListState = headerLine to footerLine

                    if (advancedConfiguration.preventDuplicatePackets && playerListState == lastPlayerListHeaderAndFooter) {
                        return@collect
                    }

                    lastPlayerListHeaderAndFooter = playerListState

                    sendPlayerListHeaderAndFooter(headerLine, footerLine)
                }
        }

        return sessionId
    }

    fun setScoreboard(
        title: String,
        content: List<String>,
        updateIntervalMilliseconds: Long = scoreboardConfiguration.updateIntervalMilliseconds
    ): Long {
        val layout = SidebarLayout(Sidebar.Formatted(title), content.map { Sidebar.Row(Sidebar.Formatted(it)) },
            TextFormat.LEGACY, showScores = true, namedStyles = scoreboardConfiguration.namedStyles)
        return startSidebar(layout, updateIntervalMilliseconds)
    }

    fun setScoreboard(layout: Sidebar): Long {
        val settings = layout.prepare(scoreboardConfiguration, ::literal, plugin.logger::warning)
        return startSidebar(settings, scoreboardConfiguration.updateIntervalMilliseconds)
    }

    private fun startSidebar(config: SidebarLayout, updateIntervalMilliseconds: Long): Long {
        val content = config.lines
        requireSidebarCapability()
        require(content.size <= MAX_SCOREBOARD_LINES) {
            "Sidebars support at most $MAX_SCOREBOARD_LINES lines. Lines provided: ${content.size}"
        }
        require(updateIntervalMilliseconds > 0) { "Scoreboard update interval must be greater than zero milliseconds" }

        val sessionId = nextScoreboardSessionId()
        cancelScoreboardJob()
        giveScoreboard()

        scoreboardJob = coroutineScopeManager.scope.launch {
            // Sample all live columns together, without queuing a previous tick's text for delivery.
            val updates = mutableListOf<() -> Unit>()
            for ((index, line) in content.withIndex()) {
                ensureActive()
                val rows = sidebarRows(line, config)
                if (rows.live) {
                    var previous: RenderedRow? = null
                    updates += {
                        val row = rows.current()
                        if (row != previous) {
                            if (sidebar?.set(index + 1, row.text, row.score) == false) plugin.hudFormatting.visibleScores()
                            previous = row
                        }
                    }
                } else launch {
                    // A continuously changing column may never leave a quiet interval.
                    // Keep the latest frame while the previous update is on screen.
                    rows.frames.conflate().collect { row ->
                        setScoreboardValueAsync(index + 1, row)
                        delay(updateIntervalMilliseconds)
                    }
                }
            }

            val heading = sidebarText(config.title, config, "Sidebar heading")
            if (heading.live) updates += {
                val text = heading.current()
                if (text != lastScoreboardTitle) {
                    sidebar?.heading(text)
                    lastScoreboardTitle = text
                }
            }
            if (updates.isNotEmpty()) launch {
                onDisplayTicks(updateIntervalMilliseconds) {
                    updates.forEach { it() }
                    true
                }
            }
            if (heading.live) return@launch
            var firstValue = true
            heading.frames
                .debounce {
                    if (firstValue) {
                        firstValue = false
                        0L
                    } else {
                        updateIntervalMilliseconds
                    }
                }
                .collect { titleText ->
                    setScoreboardTitleAsync(titleText)
                }
        }

        return sessionId
    }

    private fun sidebarRows(line: Sidebar.Row, config: SidebarLayout): SidebarFrames<RenderedRow> {
        fun column(input: Sidebar.Content) = sidebarText(input, config)

        val custom = sidebar?.supportsCustomScores == true
        val right = line.value
        if (right != null && !custom) {
            plugin.hudFormatting.inlineValues()
            line.fallback?.let { return column(it).map { text -> RenderedRow(text, SidebarScore.Native) } }
        }

        val text = column(line.text)
        if (right != null) {
            val values = sidebarText(right, config, "Sidebar value").map { it.component }
            return text.combine(values) { label, component ->
                when {
                    !custom -> RenderedRow(inlineRow(label, component), SidebarScore.Native)
                    component == Component.empty() -> RenderedRow(label, SidebarScore.Blank)
                    else -> RenderedRow(label, SidebarScore.Fixed(component))
                }
            }
        }

        val style = config.style(line)
        val score = when {
            !(line.showScore ?: config.showScores) -> SidebarScore.Blank
            style == null -> SidebarScore.Native
            custom -> SidebarScore.Styled(
                delivery(Component.text("0", style), "Sidebar score", sidebar?.supportsFonts == true).style()
            )
            else -> {
                plugin.hudFormatting.nativeScores()
                SidebarScore.Native
            }
        }
        return text.map { RenderedRow(it, score) }
    }

    private fun inlineRow(label: SidebarText, value: Component): SidebarText {
        if (value == Component.empty()) return label
        val text = label.component
        if (text == Component.empty()) return SidebarText.Styled(value)
        return SidebarText.Styled(Component.empty().append(text).appendSpace().append(value))
    }

    fun cancelPlayerListJob() {
        val isActive = playerListJob?.isActive ?: false

        playerListJob?.cancel()

        if (isActive && player.isOnline) {
            callRuntimeBlocking(runtimeVersionModule.threadingPolicy.playerList) {
                runtimeVersionModule.sendPlayerListHeaderAndFooter(player, Component.empty(), Component.empty())
            }
        }
        lastPlayerListHeaderAndFooter = null
    }

    fun cancelTitleJob() {
        val job = titleJob ?: return
        val shared = subtitleJob === job
        titleJob = null
        if (shared) subtitleJob = null
        job.cancel()

        if (player.isOnline) {
            callRuntimeBlocking(runtimeVersionModule.threadingPolicy.title) {
                if (shared) runtimeVersionModule.clearTitleAndSubtitle(player)
                else runtimeVersionModule.sendTitle(player, Component.empty())
            }
        }
    }

    fun cancelSubtitleJob() {
        val job = subtitleJob ?: return
        subtitleJob = null
        job.cancel()

        if (player.isOnline) {
            callRuntimeBlocking(runtimeVersionModule.threadingPolicy.title) {
                runtimeVersionModule.sendSubtitle(player, Component.empty())
            }
        }
    }

    fun cancelScoreboardJob() {
        scoreboardJob?.cancel()

        if (sidebar != null && player.isOnline) {
            removeScoreboard()
        }
        lastScoreboardTitle = null
        lastScoreboardValues.clear()
    }

    internal fun suspendActionbar(owner: Plugin): ActionbarSuspension {
        require(owner.isEnabled) { "Actionbar suspension requires an enabled plugin" }
        val request = Any()
        actionbarSuspensions[request] = owner
        return ActionbarSuspension {
            if (actionbarSuspensions.remove(request) != null) resumeActionbarIfReady()
        }
    }

    internal fun releaseActionbarSuspensions(owner: Plugin) {
        if (actionbarSuspensions.values.removeAll { it === owner }) resumeActionbarIfReady()
    }

    private fun resumeActionbarIfReady() {
        if (!actionbarSuspended && player.isOnline) visibleActionbar?.timer?.resume()
    }

    private fun stopActionbar() {
        if (foreground !== visibleActionbar) foreground?.stop()
        foreground = null
        visibleActionbar?.stop()
        visibleActionbar = null
    }

    fun cancelActionbarJob() = finishForeground(clear = true)

    private fun finishForeground(clear: Boolean) {
        val display = foreground ?: return
        foreground = null
        display.stop()
        if (visibleActionbar !== display) return
        visibleActionbar = null
        if (!player.isOnline || showBackground(restore = true)) return
        if (clear) clearActionbar()
    }

    private fun clearActionbar() {
        val sessionId = actionbarSessionId
        if (player.isOnline) {
            callRuntimeBlocking(runtimeVersionModule.threadingPolicy.actionbar) {
                if (!actionbarSuspended && sessionId == actionbarSessionId) {
                    runtimeVersionModule.sendActionBar(player, Component.empty())
                }
            }
        }
    }

    fun cancelTitleSession(sessionId: Long) {
        if (titleSessionId == sessionId && (!runtimeVersionModule.sendsBothTitleLines || subtitleSessionId <= sessionId)) {
            cancelTitleJob()
        }
    }

    internal fun cancelSubtitleSession(sessionId: Long) {
        if (subtitleSessionId == sessionId && (!runtimeVersionModule.sendsBothTitleLines || titleSessionId <= sessionId)) {
            cancelSubtitleJob()
        }
    }

    internal fun updateActionbarSession(sessionId: Long, text: String): Boolean {
        val display = foreground?.takeIf { it.sessionId == sessionId } ?: return false
        if (display.timer?.remaining()?.quantity == 0L) return false
        display.start(createAnimation(text, display.format), delay = 0)
        display.source = text
        return true
    }

    fun cancelActionbarSession(sessionId: Long) {
        if (foreground?.sessionId == sessionId) {
            cancelActionbarJob()
        }
    }

    fun cancelPlayerListSession(sessionId: Long) {
        if (playerListSessionId == sessionId) {
            cancelPlayerListJob()
        }
    }

    fun cancelScoreboardSession(sessionId: Long) {
        if (scoreboardSessionId == sessionId) {
            cancelScoreboardJob()
        }
    }

    internal fun bossBarAnimation(source: String, format: TextFormat?, numeric: Boolean) =
        runtime.bossBarAnimations.timeline(this, source, format ?: advancedConfiguration.textFormat, numeric)

    // A named Boss bar and its Welcome or Announcement replacement share the same native bar.
    // Choose a transport that can carry either label before showing the first one.
    internal fun modernBar(format: TextFormat?): Boolean {
        fun modern(mode: TextFormat?) = (mode ?: advancedConfiguration.textFormat) != TextFormat.LEGACY
        val announcer = runtime.configuration.announcerConfiguration
        val welcomes = runtime.configuration.welcomes
        return modern(format) || (announcer.enabled && modern(announcer.textFormat)) ||
            (welcomes != null && welcomes.bossBars.isNotEmpty() && modern(welcomes.textFormat))
    }

    // A report concerns one pack on this connection, never an individual glyph.
    private val loadedPacks = MutableStateFlow<Map<String, Boolean>>(emptyMap())

    internal fun resourcePackStatus(id: String, loaded: Boolean?) {
        if (advancedConfiguration.fontFallbacks.values.none { it.packId == id }) return
        val previous = loadedPacks.value
        if (previous[id] == loaded) return
        loadedPacks.value = if (loaded == null) previous - id else previous + (id to loaded)
        // Only a switch to or from known absence changes what the player sees.
        if (previous[id] != false && loaded != false) return
        lastPlayerListHeaderAndFooter?.let { (header, footer) ->
            if (header.hasFont() || footer.hasFont()) callRuntimeBlocking(runtimeVersionModule.threadingPolicy.playerList) {
                deliverPlayerList(header, footer)
            }
        }
        plugin.bossBars.refreshFonts(player.uniqueId)
    }

    private val portrait = RecipientPortrait(player)

    // Protocol and server API are stable for a connection. Read only on the first override.
    private val clientProtocol by lazy {
        try {
            player.protocolVersion
        } catch (_: LinkageError) {
            null // Spigot does not expose Paper's client protocol.
        } catch (_: RuntimeException) {
            null // Some API implementations expose no handshake information.
        }
    }

    private val objectLimitation = lazy {
        val protocol = clientProtocol
        when {
            protocol != null && protocol in 1..772 -> "Client protocol $protocol"
            plugin.paperComponents?.supportsObjects != true -> "This server's component API"
            else -> null
        }
    }

    private val shadowLimitation = lazy {
        val protocol = clientProtocol
        val paper = plugin.paperComponents
        when {
            protocol != null && protocol in 1..768 -> "Client protocol $protocol"
            !(paper?.supportsShadows ?: spigotSupportsShadows) -> "This server's component API"
            else -> null
        }
    }

    private fun delivery(text: Component, surface: String, fonts: Boolean) =
        plugin.hudFormatting.delivery(text, surface, fonts, advancedConfiguration.fontFallbacks, loadedPacks.value,
            portrait, objectLimitation, shadowLimitation)

    internal fun bossBarText(frame: HudFrame, format: TextFormat?) =
        delivery(frame.component(format), "Boss bar", plugin.paperComponents != null)

    internal var optionalBossBarsVisible = true
    private val bossBars = mutableSetOf<BossBarSession>()
    private fun onMainThread(action: () -> Unit) = callRuntimeBlocking(RuntimeThreadingMode.MAIN_THREAD, action)

    fun showBossBar(display: BossBarDisplay): BossBarSession = callRuntimeBlocking(RuntimeThreadingMode.MAIN_THREAD) {
        val support = BossBarSupport(player.server)
        if (!support.available) throw UnsupportedOperationException(support.diagnostics.render())
        NativeBossBar(player, display, support.linkedEffects, ::onMainThread, bossBars::remove)
            .also(bossBars::add)
    }

    internal fun detachRuntime() {
        discardUnseenWelcomeActionbar()
        cancelPlayerListJob()
        cancelTitleJob()
        cancelSubtitleJob()
        cancelScoreboardJob()
    }

    internal fun attachRuntime() {
        runtime = Runtime()
        snapshot = null
    }

    override fun close() {
        bossBars.toList().forEach(BossBarSession::close)
        pendingWelcome?.cancel()
        detachRuntime()
        val wasVisible = visibleActionbar != null
        stopActionbar()
        if (wasVisible) clearActionbar()
        actionbarSuspensions.clear()
    }

    fun setConfigScoreboard() {
        val config = scoreboardConfiguration.worlds.getOrDefault(player.world.name, scoreboardConfiguration)
        val playerInfo = playerStorage.get(player)

        cancelScoreboardJob()

        if (!config.enabled || !playerInfo.isSidebarEnabled) {
            return
        }

        startSidebar(config.layout, config.updateIntervalMilliseconds)
    }

    internal fun sendWelcomeActionbar(bar: MessageActionbar, format: TextFormat?, delivered: () -> Unit) {
        welcomeSessionId = sendActionbar(
            bar.text,
            delay = 0,
            delivered = delivered,
            format = if (bar.reference == null) format else bar.namedFormat,
            lifetime = bar.definition.lifetime,
            animationMode = bar.definition.animationMode ?: ActionbarAnimationMode.LOOP,
            messageId = bar.reference
        )
    }

    internal fun sendWelcomeActionbar(config: WelcomeActionbarConfigurationPart, format: TextFormat?) {
        val lifetime = config.duration?.let { ActionbarLifetime.Timed(it) } ?: ActionbarLifetime.Native
        val delayMilliseconds = config.delayMilliseconds
        // Preserve the original native animation delay when there is nothing to hide.
        if (delayMilliseconds == 0L || (lifetime == ActionbarLifetime.Native && visibleActionbar == null)) {
            welcomeSessionId = sendActionbar(config.title, delay = delayMilliseconds, format = format, lifetime = lifetime)
            return
        }

        // Keep the current message visible until the Welcome is due.
        pendingWelcome = plugin.actionbarJobs.scope.launch {
            delay(delayMilliseconds)
            withContext(plugin.actionbarJobs.syncContext) {
                welcomeSessionId = sendActionbar(config.title, format = format, lifetime = lifetime)
            }
        }
    }

    internal fun cancelWelcomeActionbar() {
        pendingWelcome?.cancel()
        pendingWelcome = null
        welcomeSessionId?.let(::cancelActionbarSession)
        welcomeSessionId = null
    }

    private fun discardUnseenWelcomeActionbar() {
        // A suspension can hold back the first frame even after the Welcome delay expires.
        val display = foreground ?: return
        if (display.sessionId == welcomeSessionId && display.delivered != null) {
            stopActionbar()
            welcomeSessionId = null
        }
    }

    internal fun setConfigActionbar() {
        discardUnseenWelcomeActionbar()
        pendingWelcome?.cancel()
        pendingWelcome = null
        refreshBackgroundActionbar()
    }

    internal fun refreshBackgroundActionbar() {
        val background = if (advancedConfiguration.usingConfig && playerStorage.get(player).isBackgroundActionbarEnabled) {
            actionbarConfiguration.worldBackgrounds.getOrDefault(player.world.name, actionbarConfiguration.background)
        } else null
        backgroundPlayback = background?.let {
            val format = actionbarConfiguration.textFormat
            DisplayPlayback(createAnimation(it.text, format), format, it.animationMode == ActionbarAnimationMode.LOOP,
                it.updateIntervalMilliseconds)
        }
        if (foreground != null && foreground === visibleActionbar) return
        val wasVisible = visibleActionbar != null
        visibleActionbar?.stop()
        visibleActionbar = null
        if (!showBackground() && wasVisible) clearActionbar()
    }

    private fun showBackground(restore: Boolean = false): Boolean {
        val playback = backgroundPlayback ?: return false
        val display = ActionbarDisplay(ActionbarLifetime.Persistent, playback)
        visibleActionbar = display
        val dispatcher = if (restore) Dispatchers.Unconfined else coroutineScopeManager.context
        display.job = coroutineScopeManager.scope.launch(dispatcher) {
            // Restore directly on the expiry tick. The hidden timeline has no running job.
            display.send(restart = !restore)
        }
        return true
    }

    fun setConfigPlayerList() {
        val config = playerListConfiguration.worlds.getOrDefault(player.world.name, playerListConfiguration)
        val playerInfo = playerStorage.get(player)

        if (!config.enabled || !playerInfo.isPlayerListEnabled) {
            cancelPlayerListJob()

            return
        }

        setPlayerListHeaderAndFooter(config.header, config.footer, config.updateIntervalMilliseconds, playerListConfiguration.textFormat)
    }

    /** Resolve chat once, without starting playback or reading values from later frames. */
    fun renderChatFrame(source: String, format: TextFormat? = null): RichText {
        val frame = createAnimation(source, format).firstFrame(this) ?: return RichText("")
        val mode = format ?: advancedConfiguration.textFormat
        return if (mode == TextFormat.LEGACY) ComponentSerializer.deserialize(frame.source.expandLegacy()).toRichText()
        else frame.render(mode, this).toRichText()
    }

    fun sendChatFrame(source: String, format: TextFormat? = null) =
        sendChatFrame(AnnouncementChatLine(source), format ?: advancedConfiguration.textFormat)

    internal fun sendChatFrame(line: AnnouncementChatLine, format: TextFormat) {
        val formatting = plugin.hudFormatting
        fun render(source: String) = delivery(
            renderChatFrame(source, format).toComponent(formatting),
            "Announcement chat",
            plugin.paperComponents != null || formatting.modernColors
        )
        var message = render(line.text)
        line.hover?.let { message = message.hoverEvent(render(it)) }
        line.click?.let { click ->
            val frame = animationParser.parseAnimation(intermediaryParser.parseLine(click.value)).firstFrame(this)
            val value = frame?.expandPlaceholders() ?: return@let
            message = when (click.action) {
                ChatClick.Action.OPEN_URL -> if (ChatClick.isWebLink(value)) {
                    message.clickEvent(ClickEvent.openUrl(value))
                } else {
                    formatting.invalidChatLink()
                    message
                }
                ChatClick.Action.SUGGEST_COMMAND -> message.clickEvent(ClickEvent.suggestCommand(value))
                ChatClick.Action.COPY_TO_CLIPBOARD -> formatting.copyChatValue(message, value)
            }
        }
        sendChatComponent(message)
    }

    internal fun sendChatComponent(text: Component) {
        val paper = plugin.paperComponents
        when {
            paper != null -> paper.chat(player, text)
            plugin.hudFormatting.modernColors -> player.sendSpigotChat(text)
            text.clickEvent() != null || text.hoverEvent() != null -> player.sendLegacySpigotChat(text)
            else -> player.sendMessage(ComponentSerializer.serialize(text))
        }
    }

    private fun createAnimation(line: String, format: TextFormat?, timing: Timing = Timing.default): TimelineAnimation<PlayerContext, HudFrame> {
        val parsedLine = intermediaryParser.parseLine(line, timing)

        val mode = format ?: advancedConfiguration.textFormat
        return if (mode == TextFormat.LEGACY) animationParser.parseAnimation(parsedLine).mapFrames(::HudFrame)
        else miniMessageAnimations.parse(parsedLine, mode)
    }

    /** A live column samples both sides of its row together. Other rows keep their animation cadence. */
    private class SidebarFrames<T>(val frames: Flow<T>, val live: Boolean, val current: () -> T) {
        constructor(literal: T) : this(flowOf(literal), false, { literal })

        fun <R> map(transform: (T) -> R) =
            SidebarFrames(frames.map { transform(it) }, live) { transform(current()) }

        fun <U, R> combine(other: SidebarFrames<U>, transform: (T, U) -> R) =
            SidebarFrames(frames.combine(other.frames) { left, right -> transform(left, right) }, live || other.live) {
                transform(current(), other.current())
            }
    }

    private fun sidebarText(input: Sidebar.Content, config: SidebarLayout, field: String = "Sidebar row"): SidebarFrames<SidebarText> {
        val source = sidebarFrames(input, config)
        val fonts = sidebar?.supportsFonts == true
        // Static columns keep their last frame so a late pack report can change the font.
        val frames = if (!source.live && fonts && advancedConfiguration.fontFallbacks.values.any { it.packId != null }) {
            SidebarFrames(source.frames.combine(loadedPacks) { text, _ -> text }, false, source.current)
        } else source
        return frames.map { text ->
            if (text is SidebarText.Legacy) text
            else SidebarText.Styled(delivery(text.component, field, fonts))
        }
    }

    private fun sidebarFrames(input: Sidebar.Content, config: SidebarLayout): SidebarFrames<SidebarText> = when (input) {
        is Sidebar.Literal -> SidebarFrames(SidebarText.Styled(config.literals.getValue(input)))
        is Sidebar.Formatted -> {
            val format = config.textFormat
            val animation = createAnimation(input.source, format)
            val playback by lazy { DisplayPlayback(animation, format, loop = true) }
            fun render(text: HudFrame): SidebarText = if (format == TextFormat.LEGACY) SidebarText.Legacy(text.source.hudText())
                else SidebarText.Styled(text.component(format))
            val frames = animation.flow(this, isInfinite = true).map { render(it) }
            val filtered = if (advancedConfiguration.preventDuplicatePackets) frames.distinctUntilChanged() else frames
            SidebarFrames(filtered, animation.refreshWhileVisible) { render(playback.currentText()) }
        }
    }

    private fun HudFrame.component(override: TextFormat?): Component {
        val format = override ?: advancedConfiguration.textFormat
        if (format == TextFormat.LEGACY) return ComponentSerializer.deserialize(source.hudText())
        return render(format, this@PlayerContext).toRichText().toComponent(plugin.hudFormatting)
    }

    private fun String.hudText() = plugin.hudFormatting.adapt(expandLegacy())

    private fun String.expandLegacy(): String = expandPlaceholders().color()

    private fun String.expandPlaceholders(): String =
        if (LITERAL_PERCENT in this) split(LITERAL_PERCENT).joinToString("%", transform = ::expandExternal)
        else expandExternal(this)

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
            runtimeVersionModule.sendTitle(player, title.titleLine("Title"))
        }
    }

    private suspend fun sendSubtitle(subtitle: Component) {
        callRuntime(runtimeVersionModule.threadingPolicy.title) {
            runtimeVersionModule.sendSubtitle(player, subtitle.titleLine("subtitle"))
        }
    }

    private fun Component.titleLine(surface: String) =
        delivery(this, surface, runtimeVersionModule.supportsTitleFonts(player))

    private fun deliverTitle(title: Title) {
        runtimeVersionModule.showTitle(player, Title.title(
            title.title().titleLine("Title"), title.subtitle().titleLine("subtitle"), title.times()
        ))
    }

    private suspend fun showTitle(title: Title, delivered: (() -> Unit)?) {
        callRuntime(runtimeVersionModule.threadingPolicy.title) {
            deliverTitle(title)
            delivered?.invoke()
        }
    }

    private inner class DisplayPlayback(
        animation: TimelineAnimation<PlayerContext, HudFrame>,
        private val format: TextFormat?,
        private val loop: Boolean,
        val interval: Long = 0
    ) {
        private var start: TimeMark = plugin.elapsedTimeSource.markNow()
        private val timeline by lazy {
            AnimationTimeline.fromTimedItems(
                animation.singleIterationRenderers(this@PlayerContext, loop)
            )
        }
        val hasMoreFrames get() = timeline.frames.size > 1
        val lastFrameStart get() = timeline.frames.lastOrNull()?.startMilliseconds ?: 0L
        private var lastText: HudFrame? = null
        private var component: Component = Component.empty()

        fun restart() {
            start = plugin.elapsedTimeSource.markNow()
        }

        fun currentText(): HudFrame {
            val elapsed = start.elapsedNow().inWholeMilliseconds
            val period = timeline.totalMilliseconds
            val position = if (loop && period != null && period > 0) elapsed % period else elapsed
            return timeline.latestFrameAtOrBefore(position)?.item?.invoke() ?: HudFrame("")
        }

        fun current(): Component {
            val text = currentText()
            // PlaceholderAPI substitutions are resolved during component conversion.
            if (text != lastText || text.hasRequests) {
                component = text.component(format)
                lastText = text
            }
            return component
        }
    }

    internal data class ActionbarStatus(
        val id: String?,
        val frame: Component?,
        val lifetime: ActionbarLifetime?,
        val remaining: TitleManagerDuration?,
        val backgroundVisible: Boolean,
        val suspended: Boolean
    )

    internal fun actionbarStatus(): ActionbarStatus {
        val current = foreground
        val timer = current?.timer
        val visible = visibleActionbar
        val frame = if (actionbarSuspended) current?.source?.let { Component.text(it) } else timer?.lastSent
        return ActionbarStatus(
            current?.messageId, frame, current?.lifetime, timer?.remaining(),
            !actionbarSuspended && visible !== current && visible?.timer != null, actionbarSuspended
        )
    }

    private inner class ActionbarDisplay(
        val lifetime: ActionbarLifetime,
        var playback: DisplayPlayback? = null,
        var source: String? = null,
        val messageId: String? = null,
        val format: TextFormat? = null,
        val mode: ActionbarAnimationMode = ActionbarAnimationMode.LOOP,
        var delivered: (() -> Unit)? = null
    ) {
        val sessionId = nextActionbarSessionId()
        var job: Job? = null
        @Volatile var timer: ActionbarTimer? = null

        fun stop() {
            timer?.task?.cancel()
            timer = null
            job?.cancel()
        }

        suspend fun send(nativeFrame: Component? = null, restart: Boolean = true) {
            callRuntime(runtimeVersionModule.threadingPolicy.actionbar) {
                if (visibleActionbar !== this) {
                    // A long native animation can outlive an individual packet.
                    if (foreground !== this) return@callRuntime
                    visibleActionbar?.stop()
                    visibleActionbar = this
                }
                val current = timer ?: ActionbarTimer(this).also { timer = it }
                // Native animations supply their own frames. Other timelines can be sampled on release.
                if (restart) playback?.restart()
                if (actionbarSuspended && playback != null) return@callRuntime
                current.present(nativeFrame ?: checkNotNull(playback).current())
            }
        }
    }

    // Start when the first frame is due, even while another plugin controls the display.
    private inner class ActionbarTimer(private val display: ActionbarDisplay) : Runnable {
        var lastSent: Component? = null
        private var lastSample = 0L
        private val start = plugin.elapsedTimeSource.markNow()
        private var lastUpdate = 0L
        private var ticks = 0L
        val task = plugin.server.scheduler.runTaskTimer(plugin, this, 1L, 1L)

        // Updating a live value does not buy another three seconds of native visibility.
        private val nativeEnd get() = (display.playback?.lastFrameStart ?: lastUpdate) + 3000

        fun remaining(): TitleManagerDuration? = when (val lifetime = display.lifetime) {
            ActionbarLifetime.Native -> TitleManagerDuration.milliseconds(
                (nativeEnd - start.elapsedNow().inWholeMilliseconds).coerceAtLeast(0)
            )
            ActionbarLifetime.Persistent -> null
            is ActionbarLifetime.Timed -> when (lifetime.duration.clock) {
                TitleManagerDuration.Clock.TICKS -> TitleManagerDuration.ticks((lifetime.duration.quantity - ticks).coerceAtLeast(0))
                TitleManagerDuration.Clock.ELAPSED -> TitleManagerDuration.milliseconds(
                    (lifetime.duration.quantity - start.elapsedNow().inWholeMilliseconds).coerceAtLeast(0)
                )
            }
        }

        fun resume() = update(resuming = true)

        fun present(frame: Component) {
            if (!actionbarSuspended) {
                runtimeVersionModule.sendActionBar(player, delivery(frame, "Actionbar", plugin.hudFormatting.modernColors))
                display.delivered?.invoke()
                display.delivered = null
            }
            lastSent = frame
            lastUpdate = start.elapsedNow().inWholeMilliseconds
        }

        override fun run() {
            ticks++
            update(resuming = false)
        }

        private fun update(resuming: Boolean) {
            if (visibleActionbar !== display || display.timer !== this) return
            val lifetime = display.lifetime
            val elapsed = start.elapsedNow().inWholeMilliseconds
            if (lifetime == ActionbarLifetime.Native) {
                val live = display.playback
                if (elapsed < nativeEnd) {
                    if (live != null && !actionbarSuspended && (resuming || elapsed - lastSample >= live.interval)) {
                        lastSample = elapsed
                        val frame = live.current()
                        if (resuming || frame != lastSent) present(frame)
                    } else if (resuming) lastSent?.let(::present)
                    return
                }
                if (live != null) {
                    finishForeground(clear = elapsed - lastUpdate < 3000)
                    return
                }
                task.cancel()
                display.timer = null
                visibleActionbar = null
                if (display.job?.isCompleted == true) foreground = null
                if (player.isOnline) showBackground(restore = true)
            } else if (lifetime is ActionbarLifetime.Timed && expired(lifetime.duration, elapsed)) {
                when (lifetime.expiration) {
                    ActionbarLifetime.Expiration.CLEAR -> finishForeground(clear = !resuming)
                    ActionbarLifetime.Expiration.FADE -> {
                        // Allow an explicit clear during the client's 60-tick lifetime.
                        if (lastSent == null || elapsed - lastUpdate >= 3000) finishForeground(clear = false)
                    }
                }
            } else if (!actionbarSuspended) {
                val playback = checkNotNull(display.playback)
                val current = if (resuming || elapsed - lastSample >= playback.interval) {
                    lastSample = elapsed
                    playback.current()
                } else lastSent ?: return
                if (resuming || current != lastSent || elapsed - lastUpdate >= 1000) present(current)
            }
        }

        private fun expired(duration: TitleManagerDuration, elapsed: Long) = when (duration.clock) {
            TitleManagerDuration.Clock.TICKS -> ticks >= duration.quantity
            TitleManagerDuration.Clock.ELAPSED -> elapsed >= duration.quantity
        }
    }

    private fun deliverPlayerList(header: Component, footer: Component) {
        val fonts = runtimeVersionModule.supportsPlayerListFonts(player)
        runtimeVersionModule.sendPlayerListHeaderAndFooter(player,
            delivery(header, "Player list header", fonts),
            delivery(footer, "Player list footer", fonts)
        )
    }

    private suspend fun sendPlayerListHeaderAndFooter(header: Component, footer: Component) {
        callRuntime(runtimeVersionModule.threadingPolicy.playerList) {
            deliverPlayerList(header, footer)
        }
    }

    private suspend fun setScoreboardTitleAsync(title: SidebarText) {
        if (advancedConfiguration.preventDuplicatePackets && title == lastScoreboardTitle) {
            return
        }
        lastScoreboardTitle = title

        callRuntime(runtimeVersionModule.threadingPolicy.sidebar) {
            sidebar?.heading(title)
        }
    }

    private suspend fun setScoreboardValueAsync(index: Int, value: RenderedRow) {
        requireScoreboardIndex(index)

        if (advancedConfiguration.preventDuplicatePackets && lastScoreboardValues[index] == value) {
            return
        }
        lastScoreboardValues[index] = value

        callRuntime(runtimeVersionModule.threadingPolicy.sidebar) {
            if (sidebar?.set(index, value.text, value.score) == false) plugin.hudFormatting.visibleScores()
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

        return withContext(coroutineScopeManager.syncContext) {
            operation()
        }
    }

    private fun <T> callRuntimeBlocking(threadingMode: String, operation: () -> T): T {
        if (threadingMode != RuntimeThreadingMode.MAIN_THREAD || Bukkit.isPrimaryThread()) {
            return operation()
        }

        return runBlocking {
            withContext(coroutineScopeManager.syncContext) {
                operation()
            }
        }
    }

    private fun nextTitleSessionId(): Long {
        // A combined send assigns its identifier to both jobs. Never reuse an
        // earlier standalone subtitle's identifier for a newer pair.
        titleSessionId = maxOf(titleSessionId, subtitleSessionId) + 1
        return titleSessionId
    }

    private fun nextSubtitleSessionId(): Long {
        subtitleSessionId = maxOf(titleSessionId, subtitleSessionId) + 1
        return subtitleSessionId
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
