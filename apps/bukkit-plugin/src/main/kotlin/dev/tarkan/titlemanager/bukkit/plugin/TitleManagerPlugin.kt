package dev.tarkan.titlemanager.bukkit.plugin

import dev.tarkan.titlemanager.bukkit.animation.DefaultAnimationFiles
import dev.tarkan.titlemanager.bukkit.animation.animationPlaceholders
import dev.tarkan.titlemanager.bukkit.announcer.AnnouncementHistoryStore
import dev.tarkan.titlemanager.bukkit.announcer.AnnouncerService
import dev.tarkan.titlemanager.bukkit.announcer.BukkitAnnouncementDisplays
import dev.tarkan.titlemanager.bukkit.api.PlaceholderTransformationRegistry
import dev.tarkan.titlemanager.bukkit.api.internal.install
import dev.tarkan.titlemanager.bukkit.command.CountdownSubCommand
import dev.tarkan.titlemanager.bukkit.command.SafeModeReloadResult
import dev.tarkan.titlemanager.bukkit.command.SafeModeTitleManagerCommand
import dev.tarkan.titlemanager.bukkit.command.TitleManagerCommand
import dev.tarkan.titlemanager.bukkit.command.ToggleSubCommand
import dev.tarkan.titlemanager.bukkit.command.actionbar.ActionbarBroadcastSubCommand
import dev.tarkan.titlemanager.bukkit.command.actionbar.ActionbarMessageSubCommand
import dev.tarkan.titlemanager.bukkit.command.actionbar.ActionbarSubCommand
import dev.tarkan.titlemanager.bukkit.command.bossbar.BossBarSubCommand
import dev.tarkan.titlemanager.bukkit.command.playerlist.PlayerListSubCommand
import dev.tarkan.titlemanager.bukkit.command.sidebar.SidebarSubCommand
import dev.tarkan.titlemanager.bukkit.command.subcommands.AnnounceSubCommand
import dev.tarkan.titlemanager.bukkit.command.subcommands.DiagnosticsSubCommand
import dev.tarkan.titlemanager.bukkit.command.subcommands.ListAnimationsSubCommand
import dev.tarkan.titlemanager.bukkit.command.subcommands.ReloadSubCommand
import dev.tarkan.titlemanager.bukkit.command.subcommands.VersionSubCommand
import dev.tarkan.titlemanager.bukkit.command.title.TitleBroadcastSubCommand
import dev.tarkan.titlemanager.bukkit.command.title.TitleMessageSubCommand
import dev.tarkan.titlemanager.bukkit.command.title.TitleSubCommand
import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationChanges
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.CountdownScope
import dev.tarkan.titlemanager.bukkit.configuration.RuntimeConfigurationValidator
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.configuration.validatePlayback
import dev.tarkan.titlemanager.bukkit.configuration.validateReferences
import dev.tarkan.titlemanager.bukkit.context.BossBarActivations
import dev.tarkan.titlemanager.bukkit.context.BuiltInPlaceholders
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.context.ServerTime
import dev.tarkan.titlemanager.bukkit.context.SharedAnimationFrames
import dev.tarkan.titlemanager.bukkit.context.StaticHudText
import dev.tarkan.titlemanager.bukkit.countdown.CountdownService
import dev.tarkan.titlemanager.bukkit.countdown.CountdownStore
import dev.tarkan.titlemanager.bukkit.countdown.OwnedCountdowns
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeServerVersion
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeVersionModule
import dev.tarkan.titlemanager.bukkit.integration.BungeeCordService
import dev.tarkan.titlemanager.bukkit.integration.ExternalPlaceholderIntegration
import dev.tarkan.titlemanager.bukkit.integration.VaultIntegration
import dev.tarkan.titlemanager.bukkit.integration.VaultSupport
import dev.tarkan.titlemanager.bukkit.lifecycle.TitleManagerReloader
import dev.tarkan.titlemanager.bukkit.listeners.BossBarFeatureListener
import dev.tarkan.titlemanager.bukkit.listeners.ConfiguredDisplaysListener
import dev.tarkan.titlemanager.bukkit.listeners.PlayerContextListener
import dev.tarkan.titlemanager.bukkit.listeners.UpdateNotificationListener
import dev.tarkan.titlemanager.bukkit.metrics.MetricsService
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.RuntimeAnimationDiagnostics
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.RuntimeCapabilities
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.RuntimeCapabilityRegistry
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.RuntimeDiagnosticsService
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.VersionModuleSelector
import dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.PaperComponents
import dev.tarkan.titlemanager.bukkit.service.InstalledDisplayRuntime
import dev.tarkan.titlemanager.bukkit.storage.CachedPlayerStorage
import dev.tarkan.titlemanager.bukkit.storage.PlayerStorage
import dev.tarkan.titlemanager.bukkit.storage.SaveDiagnostics
import dev.tarkan.titlemanager.bukkit.storage.SqlitePlayerStore
import dev.tarkan.titlemanager.bukkit.storage.schema.PlayerInfo
import dev.tarkan.titlemanager.bukkit.text.HudFormatting
import dev.tarkan.titlemanager.bukkit.update.ReleaseIndexClient
import dev.tarkan.titlemanager.bukkit.update.UpdateClient
import dev.tarkan.titlemanager.bukkit.update.UpdateService
import dev.tarkan.titlemanager.minecraft.storage.PlayerPersistence
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.animation.AnimationParser
import dev.tarkan.titlemanager.parser.placeholder.animation.AnimationPlaceholderRegistry
import dev.tarkan.titlemanager.selection.SelectionHistory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import org.bukkit.entity.Player
import org.bukkit.event.HandlerList
import org.bukkit.plugin.ServicePriority
import org.bukkit.plugin.java.JavaPlugin
import java.time.Clock
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name

/** Optional observations of HUD work. Only the simulator installs an observer. */
interface HudObserver {
    fun session(player: String, capability: String): kotlin.coroutines.CoroutineContext
    fun <T> inSession(context: kotlin.coroutines.CoroutineContext, work: () -> T): T = work()
    fun lookup()
    fun pendingHandoffs(count: Int) {}
    fun sample() {}
    fun playerSnapshot() {}
    fun countdownPulse() {}
    fun countdownWake() {}
    fun formatInput() {}
    fun render()
    fun frame()
    fun conversion()
}

open class TitleManagerPlugin : JavaPlugin() {
    var hudObserver: HudObserver? = null
        protected set

    internal var versionModuleSelectorFactory: () -> VersionModuleSelector = { VersionModuleSelector.fromServiceLoader() }
    internal var metricsFactory = { MetricsService(this, sharedMetricsConfiguration()) }
    internal var updateClientFactory: () -> UpdateClient = { ReleaseIndexClient() }

    private val ownedTimers = lazy { OwnedCountdowns(this, serverClock()) }
    internal val ownedCountdowns by ownedTimers
    internal val activeOwnedCountdowns get() = ownedTimers.takeIf { it.isInitialized() }?.value
    val bossBars = BossBarActivations(this)

    private var active: InstalledRuntime? = null
    internal val runtime get() = checkNotNull(active) { "TitleManager runtime is closed" }
    val adapterId get() = runtime.adapter.id
    val hudWarning get() = runtime.settings.diagnostics.hudWarning
    fun playerContext(player: Player) = runtime.contexts.getContext(player)

    /** Created once per enable. A reload only replaces settings and invalidated caches. */
    internal inner class InstalledRuntime(
        val adapter: RuntimeVersionModule,
        val storage: PlayerStorage,
    ) {
        lateinit var settings: PlayerContext.Runtime
        val contexts = PlayerContextManager(this@TitleManagerPlugin)
        val displays = InstalledDisplayRuntime {
            check(active === this) { "TitleManager runtime is closed" }
            contexts
        }
        val scope = lazy { CoroutineScopeManager(this@TitleManagerPlugin, createAsyncDispatcher(), coroutineExceptionHandler()) }
        val workers by scope
        val updates = UpdateService(this@TitleManagerPlugin, scope, lazy(::createUpdateClient))
        val reporting = lazy(metricsFactory)
        val metrics by reporting
        val external = lazy { createExternalPlaceholderIntegration() }
        val network = lazy { BungeeCordService(this@TitleManagerPlugin) }
        val inputs = lazy {
            BuiltInPlaceholders(
                this@TitleManagerPlugin,
                settings.intermediaryParser,
                settings.variables,
                settings.advancedConfiguration,
                settings.serverTime,
                workers,
            )
        }
        var connections: PlayerContextListener? = null
        var notifications: UpdateNotificationListener? = null
    }

    private val formatter = lazy { HudFormatting(RuntimeServerVersion.from(server), logger::warning) }
    internal val hudFormatting by formatter

    private var installedServices: AutoCloseable? = null
    private var activeAnnouncer: AnnouncerService? = null
    val announcer: AnnouncerService get() = checkNotNull(activeAnnouncer) { "Announcement service is closed" }
    private var configuredDisplays: ConfiguredDisplaysListener? = null
    private var bossBarListener: BossBarFeatureListener? = null
    private var configuredCountdowns: Lazy<CountdownService>? = null
    val countdowns: CountdownService get() = checkNotNull(configuredCountdowns) { "Configured Countdowns are disabled" }.value
    internal val activeCountdowns get() = configuredCountdowns?.takeIf { it.isInitialized() }?.value
    private var actionbarScope: CoroutineScopeManager? = null
    internal val actionbarJobs: CoroutineScopeManager
        get() = actionbarScope ?: CoroutineScopeManager(this, createAsyncDispatcher(), coroutineExceptionHandler())
            .also { actionbarScope = it }

    private val warnedRetiredSettings = mutableSetOf<String>()
    protected var configurationFailure: ConfigurationException? = null
        private set
    private var configurationFailureRuntimeCapabilities: RuntimeCapabilities? = null

    internal var transformations: CustomTransformations? = null
        private set

    private fun transformationRegistry() = transformations ?: CustomTransformations().also {
        server.servicesManager.register(PlaceholderTransformationRegistry::class.java, it, this, ServicePriority.Normal)
        transformations = it
    }

    override fun onLoad() {
        // Dependent plugins can register during onLoad, before configuration validation.
        transformationRegistry()
    }

    internal var saves = SaveDiagnostics()
        private set

    override fun onEnable() {
        saves = SaveDiagnostics()
        var adapter: RuntimeVersionModule? = null
        try {
            val registry = transformationRegistry()
            registry.activate()
            server.pluginManager.registerEvents(registry, this)
            val selector = createVersionModuleSelector()
            adapter = selector.select(server, RuntimeServerVersion.from(server), paperComponents)
            applyConfiguration(ConfigurationManager(this, adapter), adapter)
        } catch (failure: Throwable) {
            if (active == null) runCatching { adapter?.close() }.onFailure(failure::addSuppressed)
            if (failure !is ConfigurationException) {
                runCatching { shutdown() }.onFailure(failure::addSuppressed)
                throw failure
            }
            if (active != null) runCatching { stopRuntime() }.onFailure(failure::addSuppressed)
            enterSafeMode(failure)
        }
    }

    val pluginVersion: String
        get() = pluginMetaVersion() ?: pluginDescriptionVersion()

    internal open fun openPersistence(): PlayerPersistence<PlayerInfo, SelectionHistory> {
        val folder = dataFolder
        val log = logger
        val diagnostics = saves
        return PlayerPersistence.owned({ SqlitePlayerStore(folder, log, diagnostics) }) { error ->
            log.warning("Cannot save player data: ${error.message}")
        }
    }

    private fun applyConfiguration(
        configurationManager: ConfigurationManager,
        runtimeVersionModule: RuntimeVersionModule,
    ) {
        val previous = active?.settings
        val starting = previous == null
        val clock = serverClock()
        configurationManager.placeholderConfiguration.simpleDateFormat.timeZone = TimeZone.getTimeZone(clock.zone)
        val serverTime = ServerTime(clock, configurationManager.placeholderConfiguration.simpleDateFormat)
        val runtimeCapabilityRegistry = RuntimeCapabilityRegistry(runtimeVersionModule)
        val runtimeCapabilities = runtimeCapabilityRegistry.normalRuntime(server)
        if (starting) configurationFailureRuntimeCapabilities = runtimeCapabilities
        val vaultSupport = VaultSupport(server)

        val validator = RuntimeConfigurationValidator(
            vaultEconomyAvailable = vaultSupport.hasEconomy,
            vaultPermissionGroupsAvailable = vaultSupport.hasGroups,
        )
        validator.validate(configurationManager, runtimeCapabilities)

        val animationFiles = loadAnimations(configurationManager, validator)
        val changes = ConfigurationChanges(previous?.configuration, configurationManager)
        val advancedConfiguration = configurationManager.advancedConfiguration
        val parser = IntermediaryParser(50u)
        val variables = variablePlaceholders(
            configurationManager,
            serverTime,
            { hudFormatting },
            vaultSupport.hasEconomy,
            vaultSupport.hasGroups,
            onWarning = logger::warning,
            bungee = lazy { runtime.network.value },
            vault = lazy { VaultIntegration(this, configurationManager.placeholderConfiguration) },
        )
        lateinit var playback: AnimationParser<PlayerContext>
        val animations = animationPlaceholders(configurationManager.gradientsConfiguration, animationFiles, parser) { playback }
        playback = playerAnimationParser(variables, animations, configurationManager.placeholderConfiguration)

        // Acquire resources only once the candidate has passed validation.
        val services = active ?: InstalledRuntime(runtimeVersionModule, CachedPlayerStorage(openPersistence(), saves)).also { active = it }
        val staticText = if (previous == null || changes.playerList || changes.sidebar) {
            lazy { StaticHudText(this, configurationManager) }
        } else {
            previous.staticText
        }
        val frames = if (previous == null || changes.rendering) lazy { SharedAnimationFrames(this, playback) } else previous.frames
        PendingStores().use { stores ->
            stores.prepare(configurationManager, changes)
            services.settings = PlayerContext.Runtime(
                services, configurationManager, serverTime, parser, variables, animations, playback, animationFiles, staticText, frames,
                lazy {
                    RuntimeDiagnosticsService(
                        this,
                        configurationManager,
                        animations,
                        runtimeCapabilityRegistry,
                        RuntimeAnimationDiagnostics(animationFiles.size),
                        services.updates,
                        services.metrics,
                    )
                },
            )
            if (services.inputs.isInitialized()) services.inputs.value.configure(variables, advancedConfiguration, serverTime)
            if (!starting && formatter.isInitialized()) hudFormatting.resetWarnings()
            reportConfiguration(configurationManager, runtimeVersionModule.id)
            configureIntegrations(configurationManager, changes)
            configureDisplays(configurationManager, runtimeCapabilities, changes, clock, starting, stores)
        }

        val command = commands(configurationManager, animations)
        getCommand("titlemanager")?.setExecutor(command)
        getCommand("titlemanager")?.setTabCompleter(command)
        if (installedServices == null) installedServices = install(this, services.displays)
        services.metrics.configure(configurationManager, validator, animationFiles)
        configurationFailure = null
        configurationFailureRuntimeCapabilities = null
    }

    private fun loadAnimations(configurationManager: ConfigurationManager, validator: RuntimeConfigurationValidator): Map<String, String> {
        val folder = dataFolder.toPath()
        val legacy = configurationManager.advancedConfiguration.textFormat == TextFormat.LEGACY
        val bundled = if (configurationManager.apiOnly) {
            DefaultAnimationFiles.bundled(::getResource, legacy)
        } else {
            DefaultAnimationFiles.copyMissingTo(folder, ::getResource, legacy)
            emptyMap()
        }
        val assets = folder.resolve(DefaultAnimationFiles.ANIMATIONS_DIRECTORY_NAME)
        val paths = if (assets.isDirectory()) assets.listDirectoryEntries("*.txt").filter { !it.isDirectory() } else emptyList()
        val animationFiles = configurationManager.sources.assets(paths, bundled)
        configurationManager.validateReferences(animationFiles, validator)
        configurationManager.validatePlayback(animationFiles)
        return animationFiles
    }

    private fun commands(config: ConfigurationManager, animations: AnimationPlaceholderRegistry<PlayerContext>): TitleManagerCommand {
        val scopes = runtime.workers
        val contexts = runtime.contexts
        val storage = runtime.storage
        val titles = TitleBroadcastSubCommand(this, contexts)
        val title = TitleMessageSubCommand(this, contexts)
        val bars = ActionbarBroadcastSubCommand(this, contexts, config.actionbarConfiguration)
        val bar = ActionbarMessageSubCommand(this, contexts, config.actionbarConfiguration)
        val toggles = ToggleSubCommand(this, storage, contexts)
        return TitleManagerCommand(
            config.placeholderConfiguration,
            toggles,
            TitleSubCommand(scopes, titles, title, toggles.title),
            AnnounceSubCommand(scopes, config, announcer, ::commandSucceeded),
            ActionbarSubCommand(
                scopes,
                bars,
                bar,
                toggles.actionbar,
                this,
                contexts,
                config.actionbarConfiguration,
            ),
            BossBarSubCommand(this, scopes, toggles.bossBar, config.bossBarsConfiguration),
            CountdownSubCommand(scopes, { configuredCountdowns?.value }, ::commandSucceeded),
            SidebarSubCommand(scopes, toggles.sidebar),
            PlayerListSubCommand(scopes, toggles.playerList),
            titles, title, bars, bar,
            ListAnimationsSubCommand(animations),
            DiagnosticsSubCommand(runtime.settings.diagnostics),
            ReloadSubCommand(TitleManagerReloader(::reload)),
            VersionSubCommand(this, runtime.updates),
            scopes,
        )
    }

    private fun reportConfiguration(configurationManager: ConfigurationManager, moduleId: String) {
        val advancedConfiguration = configurationManager.advancedConfiguration
        configurationManager.warnings.forEach(logger::warning)
        configurationManager.retiredWarnings(warnedRetiredSettings).forEach(logger::warning)
        configurationManager.extensionDiagnostics.forEach { logger.warning("${it.location}: ${it.message}") }
        if (advancedConfiguration.debug) {
            logger.info(
                "Debug mode enabled: runtimeModule=$moduleId, " +
                    "usingConfig=${advancedConfiguration.usingConfig}, " +
                    "usingBungeeCord=${advancedConfiguration.usingBungeeCord}",
            )
        }
    }

    private fun configureIntegrations(configurationManager: ConfigurationManager, changes: ConfigurationChanges) {
        val advancedConfiguration = configurationManager.advancedConfiguration
        if (changes.bungee) {
            if (advancedConfiguration.usingBungeeCord) {
                runtime.network.value.start()
            } else if (runtime.network.isInitialized()) {
                runtime.network.value.close()
            }
        }
        if (changes.updates) {
            runtime.updates.configure(configurationManager.updateTrack)
            runtime.notifications?.close()
            runtime.notifications = if (advancedConfiguration.checkForUpdates) UpdateNotificationListener(this, runtime.workers, runtime.updates) else null
        }
    }

    /** Acquire imports before publishing settings. Each service takes ownership only on success. */
    private inner class PendingStores : AutoCloseable {
        private var history: AnnouncementHistoryStore? = null
        private var timers: CountdownStore? = null

        fun prepare(candidate: ConfigurationManager, changes: ConfigurationChanges) {
            if (!candidate.advancedConfiguration.usingConfig) return
            if (changes.announcements && activeAnnouncer?.hasStore != true) {
                val schedules = candidate.announcements.schedules.filterValues { it.persistSelection }.keys
                if (schedules.isNotEmpty()) {
                    history = open("announcement-history.json") { AnnouncementHistoryStore(dataFolder, logger, schedules, saves) }
                }
            }
            if (changes.countdowns && activeCountdowns?.hasStore != true &&
                (candidate.countdownsConfiguration.definitions.values.any { it.persistent } || dataFolder.resolve("countdown-state.json").isFile)
            ) {
                timers = open("countdown-state.json") { CountdownStore(dataFolder.toPath(), logger, saves) }
            }
        }

        private fun <T> open(source: String, load: () -> T): T = try {
            load()
        } catch (failure: Exception) {
            throw ConfigurationException("Cannot load saved state. Check $source and data/titlemanager.sqlite.", failure)
        }

        fun takeHistory() = history.also { history = null }
        fun takeTimers() = timers.also { timers = null }

        override fun close() {
            timers.use { history?.close() }
        }
    }

    private fun configureDisplays(
        configurationManager: ConfigurationManager,
        runtimeCapabilities: RuntimeCapabilities,
        changes: ConfigurationChanges,
        clock: Clock,
        starting: Boolean,
        stores: PendingStores,
    ) {
        val advancedConfiguration = configurationManager.advancedConfiguration
        val playerContextManager = runtime.contexts
        if (changes.announcements) {
            val format = configurationManager.announcerConfiguration.textFormat ?: advancedConfiguration.textFormat
            val displays = BukkitAnnouncementDisplays(playerContextManager, format, runtimeCapabilities)
            activeAnnouncer = activeAnnouncer?.also {
                it.detach()
                it.attach(configurationManager, playerContextManager, displays)
            } ?: AnnouncerService(this, configurationManager, playerContextManager, displays)
        }
        if (starting) {
            runtime.connections = PlayerContextListener(this, runtime.workers, playerContextManager, runtime.storage, runtime.inputs)
        }
        if (changes.countdowns) configureTimers(configurationManager, clock, stores.takeTimers())
        val playerStorage = runtime.storage
        configureWelcomes(configurationManager, playerContextManager, playerStorage, changes.welcome)
        if (starting) {
            bossBarListener = BossBarFeatureListener(this, runtime.workers, playerContextManager, playerStorage)
        }

        if (changes.bossBars) configureBossBars(configurationManager, runtimeCapabilities, playerContextManager)
        for (player in server.onlinePlayers) {
            val context = playerContextManager.getContext(player)
            if (starting) loadPreferences(context) { reloadPlayer(context, changes) } else reloadPlayer(context, changes)
        }
        if (advancedConfiguration.usingConfig) {
            if (changes.announcements) announcer.start(stores.takeHistory()) else announcer.restartLegacy()
        }
    }

    private fun reloadPlayer(context: PlayerContext, changes: ConfigurationChanges) {
        context.reload(changes)
        if (changes.bossBars && !context.awaitingPreferences) bossBars.join(context)
    }

    internal fun loadJoiningPlayer(context: PlayerContext) {
        loadPreferences(context) {
            configuredDisplays?.applyDisplays(context.player, joining = !context.enteredWorldWhileLoading)
            bossBars.join(context)
        }
    }

    private fun loadPreferences(context: PlayerContext, ready: () -> Unit) {
        val services = runtime
        val player = context.player
        val id = player.uniqueId
        context.enteredWorldWhileLoading = false
        context.awaitingPreferences = true
        // Enqueue the read before a quit can retire this visit. Only the storage worker touches the store.
        services.workers.scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val result = runCatching { services.storage.load(id) }
            // Even a synchronously failed read must wait until enable has finished before disabling.
            yield()
            services.workers.onMain {
                if (active !== services || services.contexts.current(player) !== context || server.getPlayer(id) !== player) return@onMain
                result.exceptionOrNull()?.let { failure ->
                    logger.severe("Cannot load player preferences for $id: ${failure.message}")
                    server.pluginManager.disablePlugin(this@TitleManagerPlugin)
                    return@onMain
                }
                context.awaitingPreferences = false
                context.optionalBossBarsVisible = services.storage.get(id).isBossBarEnabled
                ready()
            }
        }
    }

    private fun configureWelcomes(
        configurationManager: ConfigurationManager,
        playerContextManager: PlayerContextManager,
        playerStorage: PlayerStorage,
        changed: Boolean,
    ) {
        bossBars.discardUnseenWelcomes()
        if (changed) {
            configuredDisplays?.close()
            configuredDisplays = null
            if (configurationManager.advancedConfiguration.usingConfig) {
                configuredDisplays = ConfiguredDisplaysListener(this, runtime.workers, configurationManager, playerContextManager, playerStorage)
            }
        } else {
            configuredDisplays?.cancelPendingVisits()
        }
    }

    private fun configureBossBars(
        configurationManager: ConfigurationManager,
        runtimeCapabilities: RuntimeCapabilities,
        playerContextManager: PlayerContextManager,
    ) {
        val configuredBars = configurationManager.bossBarsConfiguration
        val supported = runtimeCapabilities.isAvailable(RuntimeCapability.BOSS_BAR)
        if (configuredBars.automatic && !supported) {
            logger.warning("boss-bars.yml: Skipping configured bars. ${runtimeCapabilities.status(RuntimeCapability.BOSS_BAR)?.render()}")
        }
        bossBars.configure(configuredBars.takeIf { supported && it.acceptsRequests }, playerContextManager)
    }

    private fun configureTimers(configurationManager: ConfigurationManager, clock: Clock, prepared: CountdownStore?) {
        // A mode change retires configured timers only. Other plugins own independent timelines.
        val current = activeCountdowns
        val timers = current?.takeIf { configurationManager.requestsEnabled && it.apiOnly == configurationManager.apiOnly }
        if (timers == null) current?.use { it.save() }
        configuredCountdowns = null
        if (!configurationManager.requestsEnabled) return

        timers?.detach(configurationManager.countdownsConfiguration)
        val definitions = configurationManager.countdownsConfiguration.definitions
        fun startTimers() = CountdownService(this, configurationManager, announcer, clock, timers, prepared).also { service ->
            if (definitions.values.any { it.scope == CountdownScope.PLAYER }) {
                server.pluginManager.registerEvents(service, this)
            }
        }
        val automatic = !configurationManager.apiOnly && (definitions.isNotEmpty() || dataFolder.resolve("countdown-state.json").isFile)
        configuredCountdowns = if (automatic || timers != null) lazyOf(startTimers()) else lazy(::startTimers)
    }

    private fun enterSafeMode(exception: ConfigurationException) {
        configurationFailure = exception
        logger.severe("TitleManager started in safe mode: ${exception.message}")
        getCommand("titlemanager")?.setExecutor(
            SafeModeTitleManagerCommand(
                pluginVersion,
                exception,
                reload = {
                    reload()
                    SafeModeReloadResult(
                        recovered = active != null,
                        failureMessage = configurationFailure?.message,
                    )
                },
                diagnosticsSnapshot = {
                    RuntimeDiagnosticsService.safeModeSnapshot(
                        pluginVersion = pluginVersion,
                        server = server,
                        validationError = configurationFailure?.message ?: exception.message ?: "Unknown configuration error.",
                        runtimeCapabilities = configurationFailureRuntimeCapabilities ?: RuntimeCapabilityRegistry().safeModeRuntime(),
                    )
                },
            ),
        )
    }

    override fun onDisable() = shutdown()

    private fun shutdown() {
        try {
            try {
                installedServices?.close()
                installedServices = null
                bossBars.shutdown()
                activeOwnedCountdowns?.shutdown()
            } finally {
                stopRuntime()
            }
        } finally {
            transformations?.let {
                it.close()
                server.servicesManager.unregister(PlaceholderTransformationRegistry::class.java, it)
                transformations = null
            }
        }
    }

    private fun stopRuntime() {
        transformations?.let { HandlerList.unregisterAll(it) }
        val services = active ?: return
        try {
            services.storage.use {
                services.scope.takeIf { it.isInitialized() }?.value.use {
                    AutoCloseable(services.adapter::close).use {
                        closeRuntimeResources()
                    }
                }
            }
        } finally {
            active = null
        }
    }

    fun reload() {
        val services = active
        if (services != null) {
            applyConfiguration(ConfigurationManager(this, services.adapter), services.adapter)
        } else {
            stopRuntime()
            onEnable()
        }
    }

    open fun welcomeSeed(player: java.util.UUID, context: String): Long? = null

    open val welcomeVariant: String? get() = null

    open fun unavailableWelcomeVariant(variant: String, context: String) = Unit

    open fun announcementSeed(scheduleId: String): Long? = null

    protected open fun serverApiClassLoader(): ClassLoader = org.bukkit.Server::class.java.classLoader

    internal val paperComponents by lazy { PaperComponents.detect(serverApi) }
    internal val serverApi by lazy { serverApiClassLoader() }
    internal val playerState by lazy { PlayerStateReader(serverApi, hudFormatting) }
    internal val absorption by lazy { AbsorptionReader(serverApi, hudFormatting) }

    // An Announcement or Countdown command may produce neither chat feedback nor a HUD packet.
    protected open fun commandSucceeded() = Unit

    open fun nanoTime(): Long = System.nanoTime()
    fun elapsedMilliseconds(): Long = nanoTime() / 1_000_000

    // Subtract before truncation so a timer never fires at a partial millisecond.
    internal fun elapsedMillisSince(startNanos: Long): Long = (nanoTime() - startNanos) / 1_000_000

    protected open fun serverClock(): Clock = Clock.systemDefaultZone()

    protected open fun sharedMetricsConfiguration() = dataFolder.toPath().resolveSibling("bStats/config.yml")

    protected open fun createUpdateClient(): UpdateClient = updateClientFactory()

    protected open fun createExternalPlaceholderIntegration() = ExternalPlaceholderIntegration(this)

    protected open fun coroutineExceptionHandler(): CoroutineExceptionHandler? = null

    protected open fun createAsyncDispatcher(): CoroutineDispatcher {
        val workers = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(1, 2)
        val threadNumber = AtomicInteger()
        return ThreadPoolExecutor(
            workers,
            workers,
            30,
            TimeUnit.SECONDS,
            ArrayBlockingQueue(4096),
            { task -> Thread(task, "TitleManager HUD ${threadNumber.incrementAndGet()}").apply { isDaemon = true } },
        ) { turn, pool ->
            // Rejection cancels a coroutine. While live, run the turn without
            // waiting for capacity, including when a worker submits child work.
            if (pool.isShutdown) throw RejectedExecutionException()
            turn.run()
        }.apply { allowCoreThreadTimeOut(true) }.asCoroutineDispatcher()
    }

    protected open fun createVersionModuleSelector(): VersionModuleSelector = versionModuleSelectorFactory()

    private fun pluginMetaVersion(): String? {
        val pluginMeta = runCatching { javaClass.getMethod("getPluginMeta").invoke(this) }.getOrNull() ?: return null
        return runCatching { pluginMeta.javaClass.getMethod("getVersion").invoke(pluginMeta) as? String }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun pluginDescriptionVersion(): String = description.version

    private fun closeRuntimeResources() {
        runtime.updates.configure(null)
        activeAnnouncer?.close()
        activeAnnouncer = null
        runtime.connections?.close()
        bossBarListener?.close()
        bossBarListener = null
        runtime.notifications?.close()

        configuredDisplays?.close()
        configuredDisplays = null
        activeCountdowns?.let { it.use { timers -> timers.save() } }
        configuredCountdowns = null

        if (runtime.network.isInitialized()) runtime.network.value.close()
        runtime.contexts.close()
        actionbarScope?.close()
        actionbarScope = null
        if (runtime.inputs.isInitialized()) runtime.inputs.value.close()
        if (runtime.reporting.isInitialized()) runtime.metrics.close()
    }
}
