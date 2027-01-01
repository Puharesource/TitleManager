package dev.tarkan.titlemanager.bukkit.context

import dev.tarkan.titlemanager.animation.Animation
import dev.tarkan.titlemanager.animation.AnimationTimeline
import dev.tarkan.titlemanager.animation.PlaybackClock
import dev.tarkan.titlemanager.animation.StaticAnimation
import dev.tarkan.titlemanager.animation.TimelineAnimation
import dev.tarkan.titlemanager.animation.VariableReader
import dev.tarkan.titlemanager.animation.VariableUpdates
import dev.tarkan.titlemanager.animation.firstFrame
import dev.tarkan.titlemanager.animation.mapFrames
import dev.tarkan.titlemanager.animation.snapshotVariables
import dev.tarkan.titlemanager.bukkit.animation.BossBarAnimations
import dev.tarkan.titlemanager.bukkit.animation.HudFrame
import dev.tarkan.titlemanager.bukkit.animation.MiniMessageAnimations
import dev.tarkan.titlemanager.bukkit.animation.animationPlaceholders
import dev.tarkan.titlemanager.bukkit.api.ActionbarSuspension
import dev.tarkan.titlemanager.bukkit.api.BossBarDisplay
import dev.tarkan.titlemanager.bukkit.api.BossBarSession
import dev.tarkan.titlemanager.bukkit.api.Sidebar
import dev.tarkan.titlemanager.bukkit.api.TitleManagerSessionType
import dev.tarkan.titlemanager.bukkit.api.internal.toComponent
import dev.tarkan.titlemanager.bukkit.api.internal.toRichText
import dev.tarkan.titlemanager.bukkit.configuration.AnnouncementChatLine
import dev.tarkan.titlemanager.bukkit.configuration.ChatClick
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationChanges
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.MAX_SCOREBOARD_LINES
import dev.tarkan.titlemanager.bukkit.configuration.MessageActionbar
import dev.tarkan.titlemanager.bukkit.configuration.SidebarField
import dev.tarkan.titlemanager.bukkit.configuration.SidebarTemplate
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.configuration.checkSidebarField
import dev.tarkan.titlemanager.bukkit.configuration.prepare
import dev.tarkan.titlemanager.bukkit.configuration.sidebarField
import dev.tarkan.titlemanager.bukkit.diagnostics.LimitedSidebar
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilityStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeSidebar
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeThreadingMode
import dev.tarkan.titlemanager.bukkit.diagnostics.SidebarScore
import dev.tarkan.titlemanager.bukkit.diagnostics.SidebarText
import dev.tarkan.titlemanager.bukkit.extensions.color
import dev.tarkan.titlemanager.bukkit.integration.ExternalPolls
import dev.tarkan.titlemanager.bukkit.integration.ExternalRefresh
import dev.tarkan.titlemanager.bukkit.integration.ExternalRefresh.Frame
import dev.tarkan.titlemanager.bukkit.integration.legacyAnimation
import dev.tarkan.titlemanager.bukkit.integration.legacyInsertion
import dev.tarkan.titlemanager.bukkit.integration.restoreInsertions
import dev.tarkan.titlemanager.bukkit.plugin.PlaceholderValue
import dev.tarkan.titlemanager.bukkit.plugin.PlayerSnapshot
import dev.tarkan.titlemanager.bukkit.plugin.PlayerVariable
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.BossBarSupport
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.ExternalLookupCosts
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.ExternalLookupCosts.Outcome
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.RuntimeDiagnosticsService
import dev.tarkan.titlemanager.bukkit.plugin.playerAnimationParser
import dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.sendLegacySpigotChat
import dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.sendSpigotChat
import dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.spigotSupportsShadows
import dev.tarkan.titlemanager.bukkit.text.ComponentSerializer
import dev.tarkan.titlemanager.bukkit.text.RecipientPortrait
import dev.tarkan.titlemanager.bukkit.text.toComponent
import dev.tarkan.titlemanager.bukkit.titles.BukkitTitleRoute
import dev.tarkan.titlemanager.bukkit.titles.BukkitTitles
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.minecraft.authoring.SplitActionbar
import dev.tarkan.titlemanager.minecraft.hud.actionbar.ActionbarTimeline
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarDefinition
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarLine
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarRowPlan
import dev.tarkan.titlemanager.minecraft.hud.title.ActiveTitle
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.animation.AnimationParser
import dev.tarkan.titlemanager.parser.placeholder.animation.AnimationPlaceholderRegistry
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import dev.tarkan.titlemanager.text.InlineObject
import dev.tarkan.titlemanager.text.RichText
import dev.tarkan.titlemanager.text.toMinecraft
import dev.tarkan.titlemanager.text.toPortable
import dev.tarkan.titlemanager.time.Timing
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.job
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
import java.io.Closeable
import java.lang.ref.WeakReference
import java.time.Duration
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.EmptyCoroutineContext
import dev.tarkan.titlemanager.engine.text.RichText as PortableText
import dev.tarkan.titlemanager.minecraft.hud.title.Title as PortableTitle

@OptIn(FlowPreview::class)
data class PlayerContext(val player: Player, val plugin: TitleManagerPlugin) :
    Closeable,
    PlaybackClock,
    VariableReader {
    override suspend fun <T> readVariables(read: () -> T): T = callRuntime(RuntimeThreadingMode.MAIN_THREAD, read)

    override fun elapsedMilliseconds() = plugin.elapsedMilliseconds()

    // A connection can span several configuration reloads. Bind lazy dependencies
    // to the current runtime without replacing session handles or their clocks.
    internal class Runtime(
        services: TitleManagerPlugin.InstalledRuntime,
        val configuration: ConfigurationManager,
        val serverTime: ServerTime,
        val intermediaryParser: IntermediaryParser,
        val variables: VariablePlaceholderRegistry<PlayerContext>,
        val animations: AnimationPlaceholderRegistry<PlayerContext>,
        val animationParser: AnimationParser<PlayerContext>,
        animationFiles: Map<String, String>,
        val staticText: Lazy<StaticHudText>,
        val frames: Lazy<SharedAnimationFrames>,
        diagnostics: Lazy<RuntimeDiagnosticsService>,
    ) {
        val sharedFrames by frames
        val builtIns by services.inputs
        val staticHudText by staticText
        val diagnostics by diagnostics
        val placeholders = configuration.placeholderConfiguration
        val coroutineScopeManager by services.scope
        val bossBarAnimations by lazy {
            BossBarAnimations(variables, placeholders, configuration.gradientsConfiguration, animationFiles, intermediaryParser, miniMessageAnimations)
        }
        val miniMessageAnimations by lazy {
            MiniMessageAnimations(variables, placeholders, configuration.gradientsConfiguration, animationFiles, intermediaryParser, configuration.namedStyles)
        }
        val persistentParser by lazy {
            lateinit var parser: AnimationParser<PlayerContext>
            val sources = animationPlaceholders(configuration.gradientsConfiguration, animationFiles, intermediaryParser) { parser }
            parser = playerAnimationParser(variables, sources, placeholders, persistent = true)
            parser
        }
        val advancedConfiguration = configuration.advancedConfiguration
        val playerStorage = services.storage
        val runtimeVersionModule = services.adapter
        val externalPlaceholderIntegration by services.external
    }

    @Volatile private var runtime = plugin.runtime.settings
    private val sharedFrames get() = runtime.sharedFrames
    private val builtIns get() = runtime.builtIns
    private val staticHudText get() = runtime.staticHudText
    private val diagnostics get() = runtime.diagnostics
    private val placeholders get() = runtime.placeholders
    private val variables get() = runtime.variables

    @Volatile private var closed = false
    private fun session(capability: String) = plugin.hudObserver?.session(player.name, capability) ?: EmptyCoroutineContext

    private val coroutineScopeManager get() = runtime.coroutineScopeManager
    private val intermediaryParser get() = runtime.intermediaryParser
    private val miniMessageAnimations get() = runtime.miniMessageAnimations
    private val animationParser get() = runtime.animationParser
    internal fun icons() = miniMessageAnimations.icons(this)
    internal val namedStyles get() = miniMessageAnimations.namedStyles
    internal val countdowns get() = plugin.activeCountdowns
    internal fun countdownDefinition(name: String) = runtime.configuration.run {
        if (requestsEnabled) countdownsConfiguration.definitions[name] else null
    }
    internal val actionbarConfiguration get() = runtime.configuration.actionbarConfiguration
    private val advancedConfiguration get() = runtime.advancedConfiguration
    private val scoreboardConfiguration get() = runtime.configuration.scoreboardConfiguration
    private val playerListConfiguration get() = runtime.configuration.playerListConfiguration
    private val playerStorage get() = runtime.playerStorage
    private val runtimeVersionModule get() = runtime.runtimeVersionModule
    private val externalPlaceholderIntegration get() = runtime.externalPlaceholderIntegration

    internal fun expandExternal(token: String) = requestValue(token).display

    internal fun requestValue(token: String) = samplingWindow?.value(token) ?: sampleProvider(token)

    internal val uuid by lazy { player.uniqueId.toString() }
    private var snapshot: PlayerSnapshot? = null

    @Volatile private var external: ProviderSamples? = null

    // A provider-only refresh should not construct the lazy readers for every player attribute.
    @Synchronized
    private fun providerSamples(): ProviderSamples {
        val tick = player.ticksLived
        return external?.takeIf { it.tick == tick } ?: ProviderSamples(tick).also { external = it }
    }

    private class ProviderSamples(val tick: Int) {
        private val values = LinkedHashMap<String, PlaceholderValue>(4)

        @Synchronized
        fun value(token: String, resolve: () -> PlaceholderValue): PlaceholderValue {
            values[token]?.let { return it }
            if (values.size >= 64) values.remove(values.keys.first())
            return resolve().also { values[token] = it }
        }
    }

    @Synchronized
    internal fun playerSnapshot(): PlayerSnapshot {
        val tick = player.ticksLived
        return snapshot?.takeIf { it.tick == tick } ?: PlayerSnapshot(tick, this).also { snapshot = it }
    }

    private var sidebar: RuntimeSidebar? = null
    private var installedSidebar: InstalledSidebar? = null
    private var configuredList = false
    private var configuredSidebar = false
    private var playerListSessionId = 0L
    private var scoreboardSessionId = 0L
    private var titleSessionId = 0L
    private var subtitleSessionId = 0L
    private var actionbarSessionId = 0L
    private var playerListSession: PlayerListSession? = null
    private var playerListJob: Job? = null
    private var scoreboardJob: Job? = null
    private var titleJob: Job? = null
    private var subtitleJob: Job? = null
    private var pendingWelcome: Job? = null
    private var welcomeSessionId: Long? = null
    private var backgroundPlayback: DisplayPlayback? = null
    private val actionbarSuspensions = mutableMapOf<Any, Plugin>()
    internal val actionbarSuspended get() = actionbarSuspensions.isNotEmpty()
    private var foreground: ActionbarDisplay? = null
    private var visibleActionbar: ActionbarDisplay? = null

    fun hasScoreboard(): Boolean = sidebar?.isAppliedTo(player) ?: false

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
        installedSidebar?.close()
        installedSidebar = null
        configuredSidebar = false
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

    fun getScoreboardTitle(): String? = sidebar?.title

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

    private fun PortableText.hasCustomElement(): Boolean = (element != null && element !is InlineObject) || children.any { it.hasCustomElement() }

    private var titles: BukkitTitles? = null

    private inner class InstalledTitles : BukkitTitleRoute {
        override fun support(player: Player): Support {
            val status = runtimeVersionModule.titleStatus(player) ?: return Support(SupportLevel.UNAVAILABLE, "No Title route")
            val level = when {
                status.status != RuntimeCapabilityStatus.AVAILABLE -> SupportLevel.UNAVAILABLE
                !runtimeVersionModule.supportsTitleTiming -> SupportLevel.DEGRADED
                else -> SupportLevel.FULL
            }
            return Support(level, status.detail)
        }

        override fun show(player: Player, title: ActiveTitle) {
            val frame = title.title
            val times = Title.Times.times(
                Duration.ofMillis(frame.fadeIn * 50L),
                Duration.ofMillis(frame.stay * 50L),
                Duration.ofMillis(frame.fadeOut * 50L),
            )
            val top = literal(frame.text.toMinecraft())
            val bottom = frame.subtitle?.let { literal(it.toMinecraft()) } ?: Component.empty()
            if (frame.text.hasCustomElement() || frame.subtitle?.hasCustomElement() == true) {
                plugin.hudFormatting.inlineIssue("Using fallback text for a custom inline element in a Title.")
            }
            deliverTitle(Title.title(top, bottom, times))
        }

        override fun clear(player: Player) = runtimeVersionModule.clearTitleAndSubtitle(player)
    }

    private fun deliverTitle(title: PortableTitle): Support {
        val adapter = titles ?: BukkitTitles(player, InstalledTitles()).also { titles = it }
        return adapter.show(title, player.ticksLived.toLong())
    }

    internal fun showTitle(title: PortableTitle): Pair<Long, Support> {
        val result = plugin.hudFormatting.deliveryReport { deliverTitle(title) }
        check(result.level == SupportLevel.FULL || result.level == SupportLevel.DEGRADED) { result.reason }
        titleJob?.cancel()
        if (subtitleJob !== titleJob) subtitleJob?.cancel()
        // The two slots share a completed producer so partial command replacements use
        // the same cancellation rules as a finished animation. No expiry task is needed.
        titleJob = Job().apply { complete() }
        subtitleJob = titleJob
        return nextTitleSessionId().also { subtitleSessionId = it } to result
    }

    fun sendTitle(title: RichText, timing: Timing): Long {
        requireRuntimeCapability(RuntimeCapability.TITLES)
        val times = timing.toTitleTimes(null)
        val message = PortableTitle(
            title.toPortable(),
            null,
            (times.fadeIn().toMillis() / 50).toInt(),
            (times.stay().toMillis() / 50).toInt(),
            (times.fadeOut().toMillis() / 50).toInt(),
        )
        val sessionId = nextTitleSessionId()
        subtitleSessionId = sessionId
        titleJob?.cancel()
        if (subtitleJob !== titleJob) subtitleJob?.cancel()
        titleJob = coroutineScopeManager.scope.launch {
            callRuntime(runtimeVersionModule.threadingPolicy.title) {
                if (!closed && titleSessionId == sessionId && subtitleSessionId == sessionId) deliverTitle(message)
            }
        }
        subtitleJob = titleJob
        return sessionId
    }

    // String APIs and commands stay legacy. Configuration callers pass their
    // feature override, with null meaning the global setting in advanced.yml.
    fun sendTitle(title: String, timing: Timing = Timing.default, delay: Long = 0, exactTiming: Boolean = false, format: TextFormat? = TextFormat.LEGACY): Long {
        requireRuntimeCapability(RuntimeCapability.TITLES)

        val start = messageStart(delay, title)
        val titleAnimation = createAnimation(title, format, timing, start)
        val sessionId = nextTitleSessionId()

        cancelTitleJob()
        titleJob = coroutineScopeManager.scope.launch(session(RuntimeCapability.TITLES), start) {
            if (titleAnimation.refreshWhileVisible) {
                playLiveTitle(titleAnimation, null, timing, delay, exactTiming, format)
                return@launch
            }
            titleAnimation.flowWithTimings(this@PlayerContext)
                .timedFrames(delay)
                .collectFrames("\${" in title) { (timings, title) ->
                    deliver(title.hasRequests) {
                        sendTitleTimes(timings.toTitleTimes(timing.takeIf { exactTiming }))
                        sendTitle(title.component(format))
                    }
                }
        }

        return sessionId
    }

    fun sendSubtitle(subtitle: String, timing: Timing = Timing.default, delay: Long = 0, exactTiming: Boolean = false, format: TextFormat? = TextFormat.LEGACY): Long {
        requireRuntimeCapability(RuntimeCapability.TITLES)

        val start = messageStart(delay, subtitle)
        val subtitleAnimation = createAnimation(subtitle, format, timing, start)
        val sessionId = nextSubtitleSessionId()

        cancelSubtitleJob()
        subtitleJob = coroutineScopeManager.scope.launch(session(RuntimeCapability.TITLES), start) {
            if (subtitleAnimation.refreshWhileVisible) {
                playLiveTitle(null, subtitleAnimation, timing, delay, exactTiming, format)
                return@launch
            }
            subtitleAnimation.flowWithTimings(this@PlayerContext)
                .timedFrames(delay)
                .collectFrames("\${" in subtitle) { (timings, title) ->
                    deliver(title.hasRequests) {
                        sendTitleTimes(timings.toTitleTimes(timing.takeIf { exactTiming }))
                        sendSubtitle(title.component(format))
                    }
                }
        }

        return sessionId
    }

    fun sendTitleAndSubtitle(title: String, subtitle: String, timing: Timing, delay: Long = 0, exactTiming: Boolean = false, format: TextFormat? = TextFormat.LEGACY): Long = sendTitleAndSubtitle(title, subtitle, timing, TitleManagerDuration.milliseconds(delay), exactTiming, format, null)

    internal fun sendTitleAndSubtitle(
        title: String,
        subtitle: String,
        timing: Timing,
        delay: TitleManagerDuration = TitleManagerDuration.milliseconds(0),
        exactTiming: Boolean,
        format: TextFormat?,
        delivered: (() -> Unit)?,
        subtitleFormat: TextFormat? = format,
    ): Long {
        requireRuntimeCapability(RuntimeCapability.TITLES)

        val sessionId = nextTitleSessionId()
        subtitleSessionId = sessionId
        if (delay.quantity > 0) {
            cancelTitleJob()
            cancelSubtitleJob()
        } else {
            // The new packet sequence replaces both lines, including any empty subtitle.
            titleJob?.cancel()
            if (subtitleJob !== titleJob) subtitleJob?.cancel()
        }
        // The unified Welcome timer already dispatched to the server thread on the due tick.
        val start = if (delivered != null) CoroutineStart.UNDISPATCHED else messageStart(delay.quantity, title, subtitle)
        titleJob = coroutineScopeManager.scope.launch(session(RuntimeCapability.TITLES), start) {
            val milliseconds = if (delay.clock == TitleManagerDuration.Clock.ELAPSED) {
                delay.quantity
            } else {
                awaitTicks(delay.quantity)
                0L
            }
            val titleAnimation = createAnimation(title, format, timing, start)
            val subtitleAnimation = createAnimation(subtitle, subtitleFormat, timing, start)
            if (delivered != null || titleAnimation.refreshWhileVisible || subtitleAnimation.refreshWhileVisible) {
                playLiveTitle(titleAnimation, subtitleAnimation, timing, milliseconds, exactTiming, format, delivered, subtitleFormat)
                return@launch
            }

            titleAnimation.flowWithTimings(this@PlayerContext)
                .combine(subtitleAnimation.flowWithTimings(this@PlayerContext)) { titleFlow, subtitleFlow -> titleFlow to subtitleFlow }
                .timedFrames(milliseconds)
                .collectFrames("\${" in title || "\${" in subtitle) { (title, subtitle) ->
                    deliver(title.item.hasRequests || subtitle.item.hasRequests) {
                        showTitle(
                            Title.title(
                                title.item.component(format),
                                subtitle.item.component(subtitleFormat),
                                maxOf(title.timing, subtitle.timing).toTitleTimes(timing.takeIf { exactTiming }),
                            ),
                            delivered,
                        )
                    }
                }
        }

        subtitleJob = titleJob

        return sessionId
    }

    // A Bukkit callback cannot read a coroutine context from a synchronous frame renderer.
    // Scope the binding to that callback, including nested dispatch and cancellation.
    private var sampling: BuiltInPlaceholders.Inputs? = null
    private var samplingWindow: ExternalRefresh.Window? = null

    internal inline fun <T> sampling(window: ExternalRefresh.Window?, block: () -> T): T {
        val previous = samplingWindow
        samplingWindow = window
        return try {
            block()
        } finally {
            samplingWindow = previous
        }
    }

    internal fun currentInput(id: String, data: String?): String? = if (Bukkit.isPrimaryThread()) sampling?.current(id, data) else null

    // Read live timelines only on the server thread. A job owns its task through replacement and reload.
    private suspend fun onDisplayTicks(interval: TitleManagerDuration = TitleManagerDuration.milliseconds(0), immediate: Boolean = false, update: (Long) -> Boolean) = suspendCancellableCoroutine<Unit> { continuation ->
        val first = if (immediate) plugin.nanoTime() else null
        if (immediate && !update(0L)) {
            continuation.resumeWith(Result.success(Unit))
            return@suspendCancellableCoroutine
        }
        val timer = object : BukkitRunnable() {
            private var start: Long? = first
            private var ticks = 0L
            private var last = -interval.quantity

            override fun run() {
                if (!continuation.isActive) return
                val origin = start ?: plugin.nanoTime().also { start = it }
                val elapsed = plugin.elapsedMillisSince(origin)
                val now = if (interval.clock == TitleManagerDuration.Clock.TICKS) ticks++ else elapsed
                if (now - last < interval.quantity) return
                last = now
                val previous = sampling
                sampling = continuation.context[VariableUpdates] as? BuiltInPlaceholders.Inputs
                try {
                    val observer = plugin.hudObserver
                    if (observer == null) {
                        if (update(elapsed)) return
                    } else if (observer.inSession(continuation.context) { update(elapsed) }) {
                        return
                    }
                    cancel()
                    continuation.resumeWith(Result.success(Unit))
                } catch (failure: Throwable) {
                    cancel()
                    continuation.resumeWith(Result.failure(failure))
                } finally {
                    sampling = previous
                }
            }
        }.runTaskTimer(plugin, 1L, 1L)
        continuation.invokeOnCancellation { timer.cancel() }
    }

    private suspend fun playLiveTitle(
        title: TimelineAnimation<PlayerContext, HudFrame>?,
        subtitle: TimelineAnimation<PlayerContext, HudFrame>?,
        timing: Timing,
        wait: Long,
        exactTiming: Boolean,
        format: TextFormat?,
        delivered: (() -> Unit)? = null,
        subtitleFormat: TextFormat? = format,
    ) {
        delay(wait)
        val top = title?.let { DisplayPlayback(it, format, loop = false) }
        val bottom = subtitle?.let { DisplayPlayback(it, subtitleFormat, loop = false) }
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
            val current = top?.currentTitle("Title")
            val caption = bottom?.currentTitle("subtitle")
            if (current != lastTitle || caption != lastSubtitle) {
                val remaining = Title.Times.times(
                    Duration.ofMillis((fadeIn - elapsed).coerceAtLeast(0)),
                    Duration.ofMillis((stayEnd - maxOf(elapsed, fadeIn)).coerceAtLeast(0)),
                    Duration.ofMillis((end - maxOf(elapsed, stayEnd)).coerceAtLeast(0)),
                )
                updateTitle(current, caption, lastTitle, lastSubtitle, remaining)
                delivered?.invoke()
                lastTitle = current
                lastSubtitle = caption
            }
            title?.refreshWhileVisible == true || subtitle?.refreshWhileVisible == true ||
                top?.hasMoreFrames == true || bottom?.hasMoreFrames == true
        }
    }

    private fun updateTitle(current: Component?, caption: Component?, lastTitle: Component?, lastSubtitle: Component?, remaining: Title.Times) {
        val bothChanged = current != lastTitle && caption != lastSubtitle
        if (current != null && caption != null && (bothChanged || runtimeVersionModule.sendsBothTitleLines(player))) {
            runtimeVersionModule.showTitle(player, Title.title(current, caption, remaining))
        } else {
            runtimeVersionModule.sendTitleTimes(player, remaining)
            if (current != null && current != lastTitle) runtimeVersionModule.sendTitle(player, current)
            if (caption != null && caption != lastSubtitle) runtimeVersionModule.sendSubtitle(player, caption)
        }
    }

    fun sendActionbar(
        message: String,
        delay: Long = 0,
        format: TextFormat? = TextFormat.LEGACY,
        lifetime: ActionbarLifetime = ActionbarLifetime.Native,
        animationMode: ActionbarAnimationMode = ActionbarAnimationMode.LOOP,
        messageId: String? = null,
    ): Long = sendActionbar(message, delay, format, lifetime, animationMode, messageId, null)

    private fun sendActionbar(
        message: String,
        delay: Long,
        format: TextFormat?,
        lifetime: ActionbarLifetime,
        animationMode: ActionbarAnimationMode,
        messageId: String?,
        delivered: (() -> Unit)?,
    ): Long {
        requireRuntimeCapability(RuntimeCapability.ACTIONBAR)

        val start = if (lifetime == ActionbarLifetime.Native && delivered == null) {
            messageStart(delay, message)
        } else {
            CoroutineStart.DEFAULT
        }
        val animation = createAnimation(message, format, start = start)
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
        val updated = if (native && !animation.refreshWhileVisible && delivered == null) {
            null
        } else {
            DisplayPlayback(
                animation,
                format,
                !native && mode == ActionbarAnimationMode.LOOP,
                actionbarConfiguration.updateInterval,
                requests = if (native) null else actionbarWindow(),
            )
        }
        playback = updated
        // An edit to a running timeline needs no second first-frame job.
        if (updated != null && timer != null) {
            if (!actionbarSuspended) timer?.present(updated.current())
            return
        }
        val start = if (delivered != null) CoroutineStart.UNDISPATCHED else CoroutineStart.DEFAULT
        // Delayed and animated sends may still have frames due after a configuration reload.
        val manager = if (updated != null || delay > 0 || source?.contains("\${") == true) {
            plugin.actionbarJobs
        } else {
            coroutineScopeManager
        }
        job = manager.scope.launch(session(RuntimeCapability.ACTIONBAR), start) {
            if (updated != null) {
                delay(delay)
                send()
                return@launch
            }
            animation.flow(this@PlayerContext)
                .timedFrames(delay)
                .collectFrames(source?.contains("\${") == true) { frame ->
                    deliver(frame.hasRequests) {
                        send(frame.component(format))
                    }
                }
        }
    }

    // One handoff and at most one newer frame per animated field. Sample the
    // pending value on Bukkit's thread, after any delay in its task queue.
    private suspend fun <T : Any> Flow<T>.collectFrames(
        streaming: Boolean,
        action: suspend (T) -> Unit,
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

    // A pending change owns one cancellable task. Static displays need no ticking job.
    private suspend fun awaitTicks(ticks: Long, onDue: (() -> Unit)? = null) {
        var remaining = ticks
        while (remaining > 0) {
            val chunk = minOf(remaining, Int.MAX_VALUE.toLong())
            suspendCancellableCoroutine<Unit> { continuation ->
                val task = plugin.server.scheduler.runTaskLater(
                    plugin,
                    Runnable {
                        if (!continuation.isActive) return@Runnable
                        // A pending Welcome is already on Bukkit's thread at its deadline.
                        // Dispatching back here through a worker would cost another tick.
                        continuation.resumeWith(
                            runCatching {
                                if (remaining == chunk) onDue?.invoke()
                                Unit
                            },
                        )
                    },
                    chunk,
                )
                continuation.invokeOnCancellation { task.cancel() }
            }
            remaining -= chunk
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

    private fun messageStart(delay: Long, first: String, second: String = "") = if (delay == 0L && ("%{" in first || "%{" in second) && Bukkit.isPrimaryThread()) {
        // A new explicit application can follow a provider change in this same server tick.
        external = null
        CoroutineStart.UNDISPATCHED
    } else {
        CoroutineStart.DEFAULT
    }

    private fun Animation<PlayerContext, String>.prepare(start: CoroutineStart, source: String): Animation<PlayerContext, String> {
        if (start != CoroutineStart.UNDISPATCHED || this !is TimelineAnimation) return this
        if ("\${" in source) return snapshotVariables(this@PlayerContext)
        // Capture authored raw tokens in the same server turn as the direct variables.
        return StaticAnimation(
            singleIterationFramesWithTimings(this@PlayerContext).map {
                it.copy(item = it.item.expandPlaceholders())
            },
        )
    }

    // Keep formatting and packet preparation off the server thread. A mixed
    // animation can change as we wait for Bukkit, so keep its newest input.
    private suspend fun <T : Any> Flow<T>.collectPersistent(
        streaming: Boolean,
        action: suspend (T, ReceiveChannel<T>?) -> Unit,
    ) {
        if (!streaming) return collect { action(it, null) }
        coroutineScope {
            val pending = conflate().produceIn(this)
            for (frame in pending) action(frame, pending)
        }
    }

    private var polls: ExternalPolls? = null

    internal fun externalWindow() = externalRefresh().Window({ player.ticksLived.toLong() }) { sampleProvider(it) }

    // Actionbars take fresh samples at the display cadence unless a request opts into an override.
    private fun actionbarWindow() = if (placeholders.intervals.isEmpty()) {
        null
    } else {
        externalRefresh().Window({ player.ticksLived.toLong() }, overridesOnly = true) { sampleProvider(it) }
    }

    private fun externalRefresh() = ExternalRefresh(
        placeholders.intervals,
        plugin::elapsedMilliseconds,
        coroutineScopeManager.deadlines,
        polls ?: ExternalPolls(coroutineScopeManager, ::lookup).also { polls = it },
    )

    // Persistent fields have no expiration. A completed flow leaves its last
    // value available to combine without keeping a timer or a collector alive.
    private inner class PersistentField(
        source: String,
        owner: Job,
        inputs: BuiltInPlaceholders.Inputs?,
        external: ExternalRefresh,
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
                val animation = shared?.prepared?.playback ?: animationParser.legacyAnimation(line)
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
            if (playback == null) {
                action()
            } else {
                playback.deliver(action)
            }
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
                rendered = plugin.hudFormatting.adapt(frame.color().restoreInsertions())
                previous = frame
            }
            return rendered
        }
    }

    // After the first frame, wait only when there is a pending change. Newer frames
    // replace that change during the wait, including when a server tick stalls.
    private fun <T : Any> Flow<T>.tickFrames(interval: TitleManagerDuration): Flow<T> {
        if (interval.clock != TitleManagerDuration.Clock.TICKS) return this
        return flow {
            coroutineScope {
                val pending = this@tickFrames.conflate().produceIn(this)
                var first = true
                for (value in pending) {
                    if (!first) awaitTicks(interval.quantity)
                    emit(pending.tryReceive().getOrNull() ?: value)
                    first = false
                }
            }
        }
    }

    // A busy animation may have no quiet interval, especially when two
    // Player list fields change independently. Keep the latest value but
    // count the interval from the first pending change until delivery.
    private fun <T : Any> Flow<T>.displayFrames(
        interval: TitleManagerDuration,
        animated: Boolean,
        mustFlush: (T) -> Boolean,
    ): Flow<T> {
        if (interval.clock == TitleManagerDuration.Clock.TICKS) return tickFrames(interval)
        var first = true
        var pendingSince = Long.MIN_VALUE
        val frames = debounce { value ->
            when {
                first || mustFlush(value) -> {
                    first = false
                    0L
                }

                !animated -> interval.quantity

                else -> {
                    val now = plugin.elapsedMilliseconds()
                    if (pendingSince == Long.MIN_VALUE) pendingSince = now
                    (interval.quantity - (now - pendingSince)).coerceAtLeast(0L)
                }
            }
        }
        return if (animated) frames.onEach { pendingSince = Long.MIN_VALUE } else frames
    }

    // A raw or fractional clock can emit every tick. Trailing debounce alone
    // never delivers those updates if the configured interval exceeds a tick.
    private fun clockDeadline(interval: TitleManagerDuration, first: String, second: String = ""): (() -> Boolean)? {
        if (interval.clock == TitleManagerDuration.Clock.TICKS || interval.quantity <= 50L || !(first.hasClock() || second.hasClock())) return null
        var last = plugin.elapsedMilliseconds()
        return {
            val now = plugin.elapsedMilliseconds()
            (now - last >= interval.quantity).also { due -> if (due) last = now }
        }
    }

    private fun String.hasClock() = "%{" in this && contains("-time}", ignoreCase = true)

    private fun startLegacyPlayerList(
        header: String,
        footer: String,
        interval: TitleManagerDuration,
    ): Long {
        requirePlayerListCapability()

        val sessionId = nextPlayerListSessionId()

        playerListJob?.cancel()
        playerListSession = null
        val inputs = if ("%{" in header || "%{" in footer) {
            callRuntimeBlocking(RuntimeThreadingMode.MAIN_THREAD) { builtIns.bind(this, listOf(header, footer)) }
        } else {
            null
        }
        playerListJob = coroutineScopeManager.scope.launch(session(RuntimeCapability.PLAYER_LIST) + (inputs ?: EmptyCoroutineContext)) {
            val delivery = runtimeVersionModule.createPlayerList { text ->
                val parsed = component(text)
                // Adjacent spans can repeat the same RGB color with distinct color objects.
                if (parsed.children().isNotEmpty() && (text.contains("§x", ignoreCase = true) || text.contains("§#"))) {
                    parsed.compact()
                } else {
                    parsed
                }
            }
            val clockDue = clockDeadline(interval, header, footer)
            val external = externalRefresh()
            val top = PersistentField(header, coroutineContext.job, inputs, external)
            val bottom = PersistentField(footer, coroutineContext.job, inputs, external)
            val immediate = top.settled && bottom.settled
            top.frames
                .combine(bottom.frames) { headerFlow, footerFlow -> headerFlow to footerFlow }
                .displayFrames(interval, top.animated || bottom.animated) {
                    immediate || it.first.mustFlush(interval.quantity) || it.second.mustFlush(interval.quantity) ||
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
        interval: TitleManagerDuration,
        clockDue: (() -> Boolean)?,
        send: (String) -> Unit,
    ) {
        var delivered: String? = null
        frames.displayFrames(interval, animated) {
            settled || it.mustFlush(interval.quantity) || clockDue?.invoke() == true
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

    private fun startLegacySidebar(
        title: String,
        content: List<SidebarRowPlan>,
        interval: TitleManagerDuration,
    ) {
        val target = checkNotNull(sidebar)
        val lines = content.map { (it.text.sidebarField.input as Sidebar.Formatted).source }
        val inputs = if ("%{" in title || lines.any { "%{" in it }) {
            callRuntimeBlocking(RuntimeThreadingMode.MAIN_THREAD) { builtIns.bind(this, lines + title) }
        } else {
            null
        }
        scoreboardJob = coroutineScopeManager.scope.launch(session(RuntimeCapability.SIDEBAR) + (inputs ?: EmptyCoroutineContext)) {
            val external = externalRefresh()
            for ((index, line) in lines.withIndex()) {
                ensureActive()

                this.launch {
                    val row = PersistentField(line, coroutineContext.job, inputs, external)
                    row.collectSidebar(interval, clockDeadline(interval, line)) {
                        if (!target.set(index + 1, it, content[index].numeric != null)) {
                            plugin.hudFormatting.visibleScores()
                        }
                    }
                }
            }

            val heading = PersistentField(title, coroutineContext.job, inputs, external)
            heading.collectSidebar(interval, clockDeadline(interval, title)) {
                target.title = it
            }
        }.also { job ->
            if (inputs != null) job.invokeOnCompletion { inputs.close() }
        }
    }

    private fun lookup(token: String, provider: String = ExternalLookupCosts.providerName(token)) = sampleProvider(token, provider).display

    // Cache a failed sample for the same refresh as a successful one. A broken
    // expansion must not cancel the display or throw again for each occurrence.
    private inline fun providerCall(read: () -> PlaceholderValue): PlaceholderValue? = try {
        read()
    } catch (failure: CancellationException) {
        throw failure
    } catch (_: Exception) {
        null
    } catch (_: LinkageError) {
        null
    }

    private fun providerFallback(token: String) = when (token) {
        "%{balance}" -> "no-econ"
        "%{group}" -> "no-perms"
        else -> token
    }

    private fun sampleProvider(token: String, provider: String = ExternalLookupCosts.providerName(token)) = providerSamples().value(token) {
        val start = System.nanoTime()
        var outcome = Outcome.SUCCESS
        val value = providerCall {
            when (token) {
                "%{balance}", "%{group}" -> {
                    plugin.hudObserver?.lookup()
                    val variable = variables[token.substring(2, token.lastIndex)] as PlayerVariable
                    variable.value(null, this).also { if (!it.available) outcome = Outcome.MISSING }
                }

                else -> {
                    val text = externalPlaceholderIntegration.resolve(player, token)
                    outcome = when {
                        text == null -> Outcome.MISSING
                        text.isEmpty() || text == token -> Outcome.UNRESOLVED
                        else -> Outcome.SUCCESS
                    }
                    PlaceholderValue(text ?: token, available = outcome == Outcome.SUCCESS)
                }
            }
        } ?: run {
            outcome = Outcome.FAILED
            PlaceholderValue(providerFallback(token), available = false)
        }
        diagnostics.externalCosts.record(provider, System.nanoTime() - start, outcome)
        value
    }

    // One-shot messages resolve fresh values and deliver in the same server turn.
    private suspend inline fun deliver(needsLookup: Boolean, crossinline action: suspend () -> Unit) {
        if (needsLookup) {
            coroutineScopeManager.onMain { action() }
        } else {
            action()
        }
    }

    private fun component(text: String): Component {
        plugin.hudObserver?.conversion()
        return ComponentSerializer.deserialize(text)
    }

    fun setPlayerListHeaderAndFooter(
        header: String,
        footer: String,
        updateIntervalMilliseconds: Long? = null,
        format: TextFormat? = TextFormat.LEGACY,
    ): Long = startPlayerList(header, footer, updateIntervalMilliseconds?.let(TitleManagerDuration::milliseconds) ?: playerListConfiguration.updateInterval, format, configured = false)

    private fun launchDisplay(
        capability: String,
        fields: List<String>,
        start: suspend kotlinx.coroutines.CoroutineScope.() -> Unit,
    ): Job {
        val inputs = if (fields.any { "%{" in it }) {
            callRuntimeBlocking(RuntimeThreadingMode.MAIN_THREAD) { builtIns.bind(this, fields) }
        } else {
            null
        }
        return coroutineScopeManager.scope.launch(session(capability) + (inputs ?: EmptyCoroutineContext), block = start)
            .also { job -> if (inputs != null) job.invokeOnCompletion { inputs.close() } }
    }

    private fun startPlayerList(
        header: String,
        footer: String,
        interval: TitleManagerDuration,
        format: TextFormat?,
        configured: Boolean,
    ): Long {
        configuredList = configured
        if ((format ?: advancedConfiguration.textFormat) == TextFormat.LEGACY &&
            !requiresLivePlayback(header) && !requiresLivePlayback(footer)
        ) {
            return startLegacyPlayerList(header, footer, interval)
        }
        requirePlayerListCapability()
        playerListJob?.cancel()
        val output = PlayerListSession(
            { text, field -> delivery(text, field, runtimeVersionModule.supportsPlayerListFonts(player)) },
            { top, bottom -> runtimeVersionModule.sendPlayerListHeaderAndFooter(player, top, bottom) },
        )
        playerListSession = output

        val sessionId = nextPlayerListSessionId()

        playerListJob = launchDisplay(RuntimeCapability.PLAYER_LIST, listOf(header, footer)) {
            val inputs = coroutineContext[VariableUpdates] as? BuiltInPlaceholders.Inputs
            val top = PlayerListField(header, format, inputs)
            val bottom = PlayerListField(footer, format, inputs)
            if (top.live || bottom.live) {
                val requests by lazy { externalWindow() }
                val currentHeader by lazy { top.sample(requests) }
                val currentFooter by lazy { bottom.sample(requests) }
                onDisplayTicks(interval) {
                    if (output !== playerListSession) return@onDisplayTicks false
                    output.update(currentHeader(), currentFooter())
                    true
                }
                return@launchDisplay
            }

            top.frames()
                .combine(bottom.frames()) { first, second -> first to second }
                .displayFrames(interval, animated = false) { false }
                .collect { (first, second) ->
                    deliver(first.hasRequests || second.hasRequests) {
                        val headerText = top.render(first)
                        val footerText = bottom.render(second)
                        callRuntime(runtimeVersionModule.threadingPolicy.playerList) {
                            if (output === playerListSession) output.update(headerText, footerText)
                        }
                    }
                }
        }

        return sessionId
    }

    private inner class PlayerListField(
        private val source: String,
        private val format: TextFormat?,
        inputs: BuiltInPlaceholders.Inputs?,
    ) {
        private val animation = createAnimation(source, format, persistent = true)
        val live = animation.refreshWhileVisible || (placeholders.usesTickRefresh && ExternalRefresh.token.containsMatchIn(source)) || "\${" in source
        private val fixed = !live && ('%' !in source || inputs?.refresh(source) == BuiltInPlaceholders.Refresh.ONCE)

        // Start on the first display tick, when the connection's input snapshot is available.
        fun sample(requests: ExternalRefresh.Window): () -> Component {
            val playback = DisplayPlayback(animation, format, loop = true, requests = requests, source = source)
            if (!fixed) return playback::current
            val value = playback.current()
            return { value }
        }

        fun frames(): Flow<HudFrame> {
            val frames = animation.flow(this@PlayerContext, isInfinite = true)
            return if (fixed) frames.take(1) else frames.distinctUntilChanged()
        }

        private var previous: HudFrame? = null
        private lateinit var rendered: Component

        // Only render frames that survived the display interval.
        fun render(frame: HudFrame): Component {
            if (frame != previous) {
                rendered = frame.persistentComponent(source, format)
                previous = frame
            }
            return rendered
        }
    }

    fun setScoreboard(
        title: String,
        content: List<String>,
        updateIntervalMilliseconds: Long? = null,
    ): Long {
        val references = runtime.configuration.references
        references.checkSidebarField("title", title)
        val builder = SidebarDefinition.legacyBuilder().heading(SidebarField(Sidebar.Formatted(title)))
        content.forEachIndexed { index, line ->
            if ('$' in line || '%' in line) references.checkSidebarField("content[$index]", line)
            builder.row(SidebarLine(SidebarField(Sidebar.Formatted(line))))
        }
        return startSidebar(SidebarTemplate(builder.build(), TextFormat.LEGACY), updateIntervalMilliseconds?.let(TitleManagerDuration::milliseconds) ?: scoreboardConfiguration.updateInterval)
    }

    internal fun showSidebar(definition: SidebarDefinition, inputs: Placeholders<Player>): Pair<Long, Support> {
        requireSidebarCapability()
        val id = nextScoreboardSessionId()
        cancelScoreboardJob()
        giveScoreboard()
        val board = checkNotNull(sidebar)
        val display = InstalledSidebar(player, plugin, board, runtimeVersionModule.displayName, inputs, coroutineScopeManager) { text, field ->
            val component = literal(text.toMinecraft())
            if (text.hasCustomElement()) plugin.hudFormatting.inlineIssue("Using fallback text for a custom inline element in a Sidebar.")
            delivery(component, field, board.supportsFonts)
        }
        installedSidebar = display
        return try {
            id to display.update(definition)
        } catch (failure: Throwable) {
            if (installedSidebar === display) removeScoreboard()
            throw failure
        }
    }

    internal fun currentSidebar(id: Long): InstalledSidebar? = if (closed || id != scoreboardSessionId) null else installedSidebar

    fun setScoreboard(layout: Sidebar): Long {
        val settings = layout.prepare(scoreboardConfiguration, runtime.configuration.references, ::literal, plugin.logger::warning)
        return startSidebar(settings, scoreboardConfiguration.updateInterval)
    }

    private fun requiresLivePlayback(source: String): Boolean {
        if (placeholders.usesTickRefresh && (ExternalRefresh.token.containsMatchIn(source) || "\${" in source)) return true
        if ("%{" !in source && "\${" !in source) return false
        return runtime.persistentParser.legacyAnimation(intermediaryParser.parseLine(source)).refreshWhileVisible
    }

    private fun SidebarRowPlan.canUseLegacyPlayback(): Boolean {
        val label = text.sidebarField.input as? Sidebar.Formatted ?: return false
        return value == null && (numeric == null || numeric?.style == nativeScoreStyle) && !requiresLivePlayback(label.source)
    }

    private fun startSidebar(config: SidebarTemplate, interval: TitleManagerDuration): Long {
        requireSidebarCapability()
        require(interval.quantity > 0) { "Scoreboard update interval must be greater than zero milliseconds" }

        val sessionId = nextScoreboardSessionId()
        cancelScoreboardJob()
        giveScoreboard()
        val target = checkNotNull(sidebar)
        val layout = config.definition.layout(target.supportsCustomScores)
        layout.warning?.let(plugin.hudFormatting::inlineIssue)
        val title = layout.heading.sidebarField.input
        // Preserve the adapter's bottom-first update order, including repeated and empty rows.
        val content = List(layout.rowCount) { layout.row(layout.rowCount - it - 1) }
        if (config.textFormat == TextFormat.LEGACY && title is Sidebar.Formatted &&
            !requiresLivePlayback(title.source) && content.all { it.canUseLegacyPlayback() }
        ) {
            startLegacySidebar(title.source, content, interval)
            return sessionId
        }
        val output = SidebarSession(target, plugin.hudFormatting::visibleScores)
        val fields = (content.flatMap { listOfNotNull(it.text.sidebarField.input, it.value?.sidebarField?.input) } + title)
            .filterIsInstance<Sidebar.Formatted>().map { it.source }
        scoreboardJob = launchDisplay(RuntimeCapability.SIDEBAR, fields) {
            // Sample all live columns together, without queuing a previous tick's text for delivery.
            val updates = mutableListOf<() -> Unit>()
            for ((index, line) in content.withIndex()) {
                ensureActive()
                val rows = sidebarRows(line, config)
                if (rows.live) {
                    updates += { output.row(index + 1, rows.current()) }
                } else {
                    launch {
                        // A continuously changing column may never leave a quiet interval.
                        // Keep the latest frame while the previous update is on screen.
                        rows.frames.tickFrames(interval).conflate().collect { row ->
                            callRuntime(runtimeVersionModule.threadingPolicy.sidebar) { output.row(index + 1, row) }
                            if (interval.clock == TitleManagerDuration.Clock.ELAPSED) delay(interval.quantity)
                        }
                    }
                }
            }

            val heading = sidebarText(title, config, "Sidebar heading")
            if (heading.live) updates += { output.heading(heading.current()) }
            if (updates.isNotEmpty()) {
                launch {
                    onDisplayTicks(interval) {
                        updates.forEach { it() }
                        true
                    }
                }
            }
            if (heading.live) return@launchDisplay
            heading.frames
                .displayFrames(interval, animated = false) { false }
                .collect { titleText ->
                    callRuntime(runtimeVersionModule.threadingPolicy.sidebar) { output.heading(titleText) }
                }
        }

        return sessionId
    }

    private fun sidebarRows(line: SidebarRowPlan, config: SidebarTemplate): SidebarFrames<RenderedRow> {
        val text = sidebarText(line.text.sidebarField.input, config)
        val right = line.value
        if (right != null) {
            val values = sidebarText(right.sidebarField.input, config, "Sidebar value").map { it.component }
            return text.combine(values) { label, component ->
                when {
                    !line.custom -> RenderedRow(inlineRow(label, component), SidebarScore.Native)
                    component == Component.empty() -> RenderedRow(label, SidebarScore.Blank)
                    else -> RenderedRow(label, SidebarScore.Fixed(component))
                }
            }
        }

        val numeric = line.numeric
        val score = when {
            numeric == null -> SidebarScore.Blank
            numeric.style == nativeScoreStyle -> SidebarScore.Native
            else -> SidebarScore.Styled(delivery(literal(numeric.toMinecraft()), "Sidebar score", sidebar?.supportsFonts == true).style())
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
        val job = playerListJob ?: return
        job.cancel()

        if (player.isOnline) {
            callRuntimeBlocking(runtimeVersionModule.threadingPolicy.playerList) {
                runtimeVersionModule.sendPlayerListHeaderAndFooter(player, Component.empty(), Component.empty())
            }
        }
        if (playerListJob === job) {
            playerListJob = null
            playerListSession = null
        }
    }

    fun cancelTitleJob() {
        val job = titleJob ?: return
        val shared = subtitleJob === job
        job.cancel()

        if (player.isOnline) {
            callRuntimeBlocking(runtimeVersionModule.threadingPolicy.title) {
                if (shared) {
                    titles?.clear() ?: runtimeVersionModule.clearTitleAndSubtitle(player)
                } else {
                    runtimeVersionModule.sendTitle(player, Component.empty())
                }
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

    fun cancelSession(type: TitleManagerSessionType, sessionId: Long) {
        if (closed) return
        // Check ownership on the same thread that clears the display. A replacement
        // may have arrived while an off-thread caller was waiting for Bukkit.
        callRuntimeBlocking(RuntimeThreadingMode.MAIN_THREAD) {
            if (closed) return@callRuntimeBlocking
            when (type) {
                TitleManagerSessionType.BOSS_BAR -> Unit

                // Managed by BossBarSession.
                TitleManagerSessionType.TITLE -> cancelTitleSession(sessionId)

                TitleManagerSessionType.ACTIONBAR -> cancelActionbarSession(sessionId)

                TitleManagerSessionType.PLAYER_LIST -> if (playerListSessionId == sessionId) cancelPlayerListJob()

                TitleManagerSessionType.SIDEBAR -> if (scoreboardSessionId == sessionId) cancelScoreboardJob()
            }
        }
    }

    internal fun suspendActionbar(owner: Plugin): ActionbarSuspension {
        require(owner.isEnabled) { "Actionbar suspension requires an enabled plugin" }
        val request = Any()
        actionbarSuspensions[request] = owner
        // A caller can retain its handle past disconnect.
        val connection = WeakReference(this)
        return ActionbarSuspension {
            val current = connection.get() ?: return@ActionbarSuspension
            if (current.actionbarSuspensions.remove(request) != null) current.resumeActionbarIfReady()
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
        if (titleSessionId == sessionId && (!runtimeVersionModule.sendsBothTitleLines(player) || subtitleSessionId <= sessionId)) {
            cancelTitleJob()
        }
    }

    internal fun cancelSubtitleSession(sessionId: Long) {
        if (subtitleSessionId == sessionId && (!runtimeVersionModule.sendsBothTitleLines(player) || titleSessionId <= sessionId)) {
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

    internal fun richText(format: TextFormat?) = (format ?: advancedConfiguration.textFormat) != TextFormat.LEGACY

    internal fun liveIcon(source: String, format: TextFormat?) = (format ?: advancedConfiguration.textFormat) != TextFormat.LEGACY && miniMessageAnimations.hasLiveIcon(source)

    internal fun fixedBarField(source: String) = runtime.bossBarAnimations.fixed(source)

    internal fun bossBarAnimation(source: String, format: TextFormat?, numeric: Boolean) = runtime.bossBarAnimations.timeline(this, source, format ?: advancedConfiguration.textFormat, numeric)

    // A named Boss bar and its Welcome or Announcement replacement share the same native bar.
    // Choose a transport that can carry either label before showing the first one.
    internal fun modernBar(format: TextFormat?): Boolean {
        fun modern(mode: TextFormat?) = (mode ?: advancedConfiguration.textFormat) != TextFormat.LEGACY
        val announcer = runtime.configuration.announcerConfiguration
        val welcomes = runtime.configuration.welcomes
        return modern(format) || modern(announcer.textFormat) ||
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
        playerListSession?.let { output ->
            callRuntimeBlocking(runtimeVersionModule.threadingPolicy.playerList) { output.refreshFonts() }
        }
        installedSidebar?.refreshFonts(advancedConfiguration.fontFallbacks.filterValues { it.packId == id }.keys)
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

    private fun delivery(text: Component, surface: String, fonts: Boolean) = plugin.hudFormatting.delivery(
        text,
        surface,
        fonts,
        advancedConfiguration.fontFallbacks,
        loadedPacks.value,
        portrait,
        objectLimitation,
        shadowLimitation,
    )

    internal fun bossBarText(frame: HudFrame, format: TextFormat?) = delivery(frame.component(format), "Boss bar", plugin.paperComponents != null)

    internal var awaitingPreferences = false
    internal var enteredWorldWhileLoading = false

    // An integration can request a bar before our join listener or while startup storage is pending.
    internal var optionalBossBarsVisible = playerStorage.cached(player.uniqueId)?.isBossBarEnabled == true
    private val bossBars = mutableSetOf<BossBarSession>()
    private fun onMainThread(action: () -> Unit) = callRuntimeBlocking(RuntimeThreadingMode.MAIN_THREAD, action)

    fun showBossBar(display: BossBarDisplay): BossBarSession = callRuntimeBlocking(RuntimeThreadingMode.MAIN_THREAD) {
        val support = BossBarSupport(player.server)
        if (!support.available) throw UnsupportedOperationException(support.diagnostics.render())
        NativeBossBar(player, display, support.linkedEffects, ::onMainThread, bossBars::remove)
            .also(bossBars::add)
    }

    internal fun reload(changes: ConfigurationChanges) {
        runtime = plugin.runtime.settings
        if (changes.rendering) {
            snapshot = null
            external = null
        }
        if (changes.changedFonts.isNotEmpty()) installedSidebar?.refreshFonts(changes.changedFonts)
        if (awaitingPreferences) return
        // An unseen unified Welcome is withdrawn. Split-file messages already
        // accepted on this connection keep their original delay and lifetime.
        discardUnseenWelcomeActionbar()
        if (changes.actionbar) refreshBackgroundActionbar()
        if (changes.playerList) setConfigPlayerList()
        if (changes.sidebar) setConfigScoreboard()
    }

    override fun close() {
        closed = true
        bossBars.toList().forEach(BossBarSession::close)
        pendingWelcome?.cancel()
        cancelTitleJob()
        cancelSubtitleJob()
        cancelPlayerListJob()
        cancelScoreboardJob()
        val wasVisible = visibleActionbar != null
        stopActionbar()
        if (wasVisible) clearActionbar()
        actionbarSuspensions.clear()
        titles?.close()
        runtimeVersionModule.release(player)
    }

    fun setConfigScoreboard() {
        if (sidebar != null && !configuredSidebar) return
        if (!advancedConfiguration.usingConfig || !playerStorage.get(player).isSidebarEnabled) return cancelScoreboardJob()

        val config = scoreboardConfiguration.worlds.getOrDefault(player.world.name, scoreboardConfiguration)
        if (!config.enabled) return cancelScoreboardJob()

        startSidebar(config.layout, config.updateInterval)
        configuredSidebar = true
    }

    internal fun sendWelcomeActionbar(bar: MessageActionbar, format: TextFormat?, delivered: () -> Unit) {
        welcomeSessionId = sendActionbar(
            bar.text,
            delay = 0,
            delivered = delivered,
            format = if (bar.reference == null) format else bar.namedFormat,
            lifetime = bar.definition.lifetime,
            animationMode = bar.definition.animationMode ?: ActionbarAnimationMode.LOOP,
            messageId = bar.reference,
        )
    }

    internal fun sendWelcomeActionbar(config: SplitActionbar, format: TextFormat?) {
        val lifetime = config.duration?.let { ActionbarLifetime.Timed(it) } ?: ActionbarLifetime.Native
        val wait = config.delay
        // Preserve the original native animation delay when there is nothing to hide.
        if (wait.quantity == 0L || (wait.clock == TitleManagerDuration.Clock.ELAPSED && lifetime == ActionbarLifetime.Native && visibleActionbar == null)) {
            welcomeSessionId = sendActionbar(config.title, delay = wait.quantity, format = format, lifetime = lifetime)
            return
        }

        // Keep the current message visible until the Welcome is due.
        pendingWelcome = plugin.actionbarJobs.scope.launch {
            fun show() {
                welcomeSessionId = sendActionbar(config.title, format = format, lifetime = lifetime)
            }
            if (wait.clock == TitleManagerDuration.Clock.TICKS) {
                awaitTicks(wait.quantity, ::show)
            } else {
                delay(wait.quantity)
                withContext(plugin.actionbarJobs.syncContext) { show() }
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
        } else {
            null
        }
        backgroundPlayback = background?.let {
            val format = actionbarConfiguration.textFormat
            DisplayPlayback(
                createAnimation(it.text, format),
                format,
                it.animationMode == ActionbarAnimationMode.LOOP,
                it.updateInterval,
                requests = actionbarWindow(),
            )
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
        if (playerListJob != null && !configuredList) return
        if (!advancedConfiguration.usingConfig || !playerStorage.get(player).isPlayerListEnabled) return cancelPlayerListJob()

        val config = playerListConfiguration.worlds.getOrDefault(player.world.name, playerListConfiguration)
        if (!config.enabled) return cancelPlayerListJob()

        startPlayerList(config.header, config.footer, config.updateInterval, playerListConfiguration.textFormat, configured = true)
    }

    /** Resolve chat once, without starting playback or reading values from later frames. */
    fun renderChatFrame(source: String, format: TextFormat? = null): RichText {
        val frame = createAnimation(source, format).firstFrame(this) ?: return RichText("")
        val mode = format ?: advancedConfiguration.textFormat
        return if (mode == TextFormat.LEGACY) {
            ComponentSerializer.deserialize(frame.source.expandLegacy()).toRichText()
        } else {
            frame.render(mode, this).toRichText()
        }
    }

    fun sendChatFrame(source: String, format: TextFormat? = null) = sendChatFrame(AnnouncementChatLine(source), format ?: advancedConfiguration.textFormat)

    internal fun sendChatFrame(line: AnnouncementChatLine, format: TextFormat) {
        val formatting = plugin.hudFormatting
        fun render(source: String) = delivery(
            renderChatFrame(source, format).toComponent(formatting),
            "Announcement chat",
            plugin.paperComponents != null || formatting.modernColors,
        )
        var message = render(line.text)
        line.hover?.let { message = message.hoverEvent(render(it)) }
        line.click?.let { click ->
            val frame = animationParser.legacyAnimation(intermediaryParser.parseLine(click.value)).firstFrame(this)
            val value = frame?.expandPlaceholders()?.restoreInsertions() ?: return@let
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

    private fun createAnimation(line: String, format: TextFormat?, timing: Timing = Timing.default, start: CoroutineStart = CoroutineStart.DEFAULT, persistent: Boolean = false): TimelineAnimation<PlayerContext, HudFrame> {
        val parsedLine = intermediaryParser.parseLine(line, timing)

        val mode = format ?: advancedConfiguration.textFormat
        if (mode != TextFormat.LEGACY) {
            if (!persistent) return miniMessageAnimations.parse(parsedLine, mode)
            return staticHudText.animation(line, mode) { miniMessageAnimations.parse(parsedLine, mode, persistent = true) }
        }
        val parser = if (persistent) runtime.persistentParser else animationParser
        val animation = parser.legacyAnimation(parsedLine)
        val prepared = if (animation.refreshWhileVisible) animation else animation.prepare(start, line)
        return prepared.mapFrames(::HudFrame)
    }

    /** A live column samples both sides of its row together. Other rows keep their animation cadence. */
    private class SidebarFrames<T>(val frames: Flow<T>, val live: Boolean, val current: () -> T) {
        constructor(literal: T) : this(flowOf(literal), false, { literal })

        fun <R> map(transform: (T) -> R) = SidebarFrames(frames.map { transform(it) }, live) { transform(current()) }

        fun <U, R> combine(other: SidebarFrames<U>, transform: (T, U) -> R) = SidebarFrames(frames.combine(other.frames) { left, right -> transform(left, right) }, live || other.live) {
            transform(current(), other.current())
        }
    }

    private fun sidebarText(input: Sidebar.Content, config: SidebarTemplate, field: String = "Sidebar row"): SidebarFrames<SidebarText> {
        val source = sidebarFrames(input, config)
        val fonts = sidebar?.supportsFonts == true
        // Static columns keep their last frame so a late pack report can change the font.
        val frames = if (!source.live && fonts && advancedConfiguration.fontFallbacks.values.any { it.packId != null }) {
            SidebarFrames(source.frames.combine(loadedPacks) { text, _ -> text }, false, source.current)
        } else {
            source
        }
        return frames.map { text ->
            if (text is SidebarText.Legacy) {
                text
            } else {
                SidebarText.Styled(delivery(text.component, field, fonts))
            }
        }
    }

    private fun sidebarFrames(input: Sidebar.Content, config: SidebarTemplate): SidebarFrames<SidebarText> = when (input) {
        is Sidebar.Literal -> SidebarFrames(SidebarText.Styled(config.literals.getValue(input)))

        is Sidebar.Formatted -> {
            val format = config.textFormat
            val animation = createAnimation(input.source, format, persistent = true)
            val playback by lazy { DisplayPlayback(animation, format, loop = true, requests = externalWindow(), source = input.source) }
            fun render(text: HudFrame): SidebarText = if (format == TextFormat.LEGACY) {
                SidebarText.Legacy(text.source.hudText())
            } else {
                SidebarText.Styled(text.persistentComponent(input.source, format))
            }
            val frames = animation.flow(this, isInfinite = true).map {
                if (it.hasRequests) coroutineScopeManager.onMain { render(it) } else render(it)
            }
            val filtered = frames.distinctUntilChanged()
            val external = format == TextFormat.LEGACY && (
                ExternalRefresh.token.containsMatchIn(input.source) ||
                    "%{money}" in input.source || "%{group-name}" in input.source
                )
            SidebarFrames(filtered, external || animation.refreshWhileVisible || "\${" in input.source) {
                if (format == TextFormat.LEGACY) render(playback.currentText()) else SidebarText.Styled(playback.current())
            }
        }
    }

    private fun HudFrame.persistentComponent(field: String, override: TextFormat?): Component {
        val format = override ?: advancedConfiguration.textFormat
        return if (format == TextFormat.LEGACY) {
            component(format)
        } else {
            staticHudText.component(field, format, this) { component(format) }
        }
    }

    private fun HudFrame.component(override: TextFormat?): Component {
        val format = override ?: advancedConfiguration.textFormat
        if (format == TextFormat.LEGACY) return component(source.hudText())
        plugin.hudObserver?.render()
        val rich = render(format, this@PlayerContext).toRichText()
        plugin.hudObserver?.conversion()
        return rich.toComponent(plugin.hudFormatting)
    }

    private fun String.hudText(): String {
        plugin.hudObserver?.render()
        return plugin.hudFormatting.adapt(expandLegacy())
    }

    private fun String.expandLegacy(): String = expandPlaceholders().color().restoreInsertions()

    private fun String.expandPlaceholders(): String = ExternalRefresh.token.replace(this) { lookup(it.value).legacyInsertion() }

    private fun Timing.toTitleTimes(commandTiming: Timing?): Title.Times {
        // Keep the existing one-second overlap for static animation frames.
        val overlap = if (this != commandTiming && fadeInMilliseconds == 0u && fadeOutMilliseconds == 0u) 1000L else 0L
        return Title.Times.times(
            Duration.ofMillis(fadeInMilliseconds.toLong()),
            Duration.ofMillis(stayMilliseconds.toLong() + overlap),
            Duration.ofMillis(fadeOutMilliseconds.toLong()),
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

    private fun Component.titleLine(surface: String) = delivery(this, surface, runtimeVersionModule.supportsTitleFonts(player))

    private fun deliverTitle(title: Title) {
        runtimeVersionModule.showTitle(
            player,
            Title.title(
                title.title().titleLine("Title"),
                title.subtitle().titleLine("subtitle"),
                title.times(),
            ),
        )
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
        val interval: TitleManagerDuration = TitleManagerDuration.milliseconds(0),
        private val requests: ExternalRefresh.Window? = null,
        private val source: String? = null,
    ) {
        private var start: Long = plugin.nanoTime()
        private val timeline by lazy {
            AnimationTimeline.fromTimedItems(
                animation.singleIterationRenderers(this@PlayerContext, loop),
            )
        }
        val hasMoreFrames get() = timeline.frames.size > 1
        val lastFrameStart get() = timeline.frames.lastOrNull()?.startMilliseconds ?: 0L
        private var lastText: HudFrame? = null
        private var component: Component = Component.empty()
        private val frameDriven = source?.contains("\${") == true && !animation.refreshWhileVisible
        private var sampledAt = Long.MIN_VALUE
        private var sampled: HudFrame? = null

        fun restart() {
            start = plugin.nanoTime()
        }

        fun currentText(): HudFrame {
            val elapsed = plugin.elapsedMillisSince(start)
            val period = timeline.totalMilliseconds
            val position = if (loop && period != null && period > 0) elapsed % period else elapsed
            val selected = timeline.latestFrameAtOrBefore(position) ?: return HudFrame("")
            val frameStart = elapsed - position + selected.startMilliseconds
            val frame = if (frameDriven && sampledAt == frameStart) {
                checkNotNull(sampled)
            } else {
                sampling(requests) { selected.item() }.also {
                    sampledAt = frameStart
                    sampled = it
                }
            }
            return if (requests != null && !richText(format)) frame.resolveRequests(requests, legacy = true) else frame
        }

        private var titleSource: Component? = null
        private var converted: Component? = null

        fun currentTitle(surface: String): Component {
            val source = current()
            if (source != titleSource) {
                converted = source.titleLine(surface)
                titleSource = source
            }
            return checkNotNull(converted)
        }

        fun current(): Component {
            val frame = currentText()
            val text = if (requests != null && richText(format)) frame.resolveRequests(requests) else frame
            // PlaceholderAPI substitutions are resolved during component conversion.
            if (text != lastText || text.hasRequests) {
                component = sampling(requests) {
                    if (source != null) text.persistentComponent(source, format) else text.component(format)
                }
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
        val suspended: Boolean,
    )

    internal fun actionbarStatus(): ActionbarStatus {
        val current = foreground
        val timer = current?.timer
        val visible = visibleActionbar
        val frame = if (actionbarSuspended) current?.source?.let { Component.text(it) } else timer?.lastSent
        return ActionbarStatus(
            current?.messageId,
            frame,
            current?.lifetime,
            timer?.remaining(),
            !actionbarSuspended && visible !== current && visible?.timer != null,
            actionbarSuspended,
        )
    }

    private inner class ActionbarDisplay(
        val lifetime: ActionbarLifetime,
        var playback: DisplayPlayback? = null,
        var source: String? = null,
        val messageId: String? = null,
        val format: TextFormat? = null,
        val mode: ActionbarAnimationMode = ActionbarAnimationMode.LOOP,
        var delivered: (() -> Unit)? = null,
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
                current.present(nativeFrame ?: checkNotNull(playback).current(), nativeFrame != null)
            }
        }
    }

    // Start when the first frame is due, even while another plugin controls the display.
    private inner class ActionbarTimer(private val display: ActionbarDisplay) : Runnable {
        var lastSent: Component? = null
        private var lastSample = 0L
        private val start = plugin.nanoTime()
        private val timeline = ActionbarTimeline()

        // The native frame producer already runs in an observed session. Managed playback
        // samples and refreshes on Bukkit callbacks outside its initial coroutine.
        private val playbackSession = if (display.playback != null) session(RuntimeCapability.ACTIONBAR) else null
        private var ticks = 0L
        val task = plugin.server.scheduler.runTaskTimer(plugin, this, 1L, 1L)

        // Updating a live value does not buy another three seconds of native visibility.
        private fun nativeRemaining(elapsed: Long): Long {
            display.playback?.let { timeline.nativeFrame(it.lastFrameStart) }
            return timeline.nativeRemaining(elapsed)
        }

        fun remaining(): TitleManagerDuration? = when (val lifetime = display.lifetime) {
            ActionbarLifetime.Native -> TitleManagerDuration.milliseconds(
                nativeRemaining(plugin.elapsedMillisSince(start)),
            )

            ActionbarLifetime.Persistent -> null

            is ActionbarLifetime.Timed -> when (lifetime.duration.clock) {
                TitleManagerDuration.Clock.TICKS -> TitleManagerDuration.ticks((lifetime.duration.quantity - ticks).coerceAtLeast(0))

                TitleManagerDuration.Clock.ELAPSED -> TitleManagerDuration.milliseconds(
                    (lifetime.duration.quantity - plugin.elapsedMillisSince(start)).coerceAtLeast(0),
                )
            }
        }

        fun resume() = update(resuming = true)

        fun present(frame: Component, nativeFrame: Boolean = false) {
            val elapsed = plugin.elapsedMillisSince(start)
            if (nativeFrame) timeline.nativeFrame(elapsed)
            if (!actionbarSuspended) {
                runtimeVersionModule.sendActionBar(player, delivery(frame, "Actionbar", plugin.hudFormatting.modernColors))
                timeline.delivered(elapsed)
                display.delivered?.invoke()
                display.delivered = null
            }
            lastSent = frame
        }

        override fun run() {
            ticks++
            val observer = plugin.hudObserver
            if (observer != null && playbackSession != null) {
                observer.inSession(playbackSession) { update(resuming = false) }
            } else {
                update(resuming = false)
            }
        }

        private fun update(resuming: Boolean) {
            if (visibleActionbar !== display || display.timer !== this) return
            val lifetime = display.lifetime
            val elapsed = plugin.elapsedMillisSince(start)
            if (lifetime == ActionbarLifetime.Native) {
                updateNative(elapsed, resuming)
            } else if (lifetime is ActionbarLifetime.Timed && expired(lifetime.duration, elapsed)) {
                when (lifetime.expiration) {
                    ActionbarLifetime.Expiration.CLEAR -> finishForeground(clear = !resuming)

                    ActionbarLifetime.Expiration.FADE -> {
                        // Allow an explicit clear during the client's 60-tick lifetime.
                        if (!timeline.visible(elapsed)) finishForeground(clear = false)
                    }
                }
            } else if (!actionbarSuspended) {
                updatePlayback(elapsed, resuming)
            }
        }

        private fun sampleDue(interval: TitleManagerDuration, elapsed: Long, resuming: Boolean): Boolean {
            val now = if (interval.clock == TitleManagerDuration.Clock.TICKS) ticks else elapsed
            if (!resuming && now - lastSample < interval.quantity) return false
            lastSample = now
            return true
        }

        private fun updatePlayback(elapsed: Long, resuming: Boolean) {
            val playback = checkNotNull(display.playback)
            val current = if (sampleDue(playback.interval, elapsed, resuming)) {
                playback.current()
            } else {
                lastSent ?: return
            }
            if (resuming || current != lastSent || timeline.refreshDue(elapsed)) present(current)
        }

        private fun updateNative(elapsed: Long, resuming: Boolean) {
            val live = display.playback
            if (nativeRemaining(elapsed) > 0) {
                if (live != null && !actionbarSuspended && sampleDue(live.interval, elapsed, resuming)) {
                    val frame = live.current()
                    if (resuming || frame != lastSent) present(frame)
                } else if (resuming) {
                    lastSent?.let(::present)
                }
                return
            }
            if (live != null) {
                finishForeground(clear = timeline.visible(elapsed))
                return
            }
            endNativePlayback(elapsed)
        }

        private fun endNativePlayback(elapsed: Long) {
            task.cancel()
            display.timer = null
            visibleActionbar = null
            if (display.job?.isCompleted == true) foreground = null
            if (player.isOnline && !showBackground(restore = true) && timeline.visible(elapsed)) clearActionbar()
        }

        private fun expired(duration: TitleManagerDuration, elapsed: Long) = when (duration.clock) {
            TitleManagerDuration.Clock.TICKS -> ticks >= duration.quantity
            TitleManagerDuration.Clock.ELAPSED -> elapsed >= duration.quantity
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
            "Runtime module '${runtimeVersionModule.displayName}' does not support capability '$capability': $statusDescription",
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
