package dev.tarkan.titlemanager.bukkit.plugin

import dev.tarkan.titlemanager.bukkit.animation.DefaultAnimationFiles
import dev.tarkan.titlemanager.bukkit.animation.MiniMessageAnimations
import dev.tarkan.titlemanager.bukkit.animation.animationPlaceholders
import dev.tarkan.titlemanager.bukkit.announcer.AnnouncerService
import dev.tarkan.titlemanager.bukkit.announcer.BukkitAnnouncementDisplays
import dev.tarkan.titlemanager.bukkit.api.DefaultTitleManagerApi
import dev.tarkan.titlemanager.bukkit.api.PlaceholderTransformationRegistry
import dev.tarkan.titlemanager.bukkit.api.TitleManagerApi
import dev.tarkan.titlemanager.bukkit.api.TitleManagerProvider
import dev.tarkan.titlemanager.bukkit.command.CountdownSubCommand
import dev.tarkan.titlemanager.bukkit.command.SafeModeReloadResult
import dev.tarkan.titlemanager.bukkit.command.SafeModeTitleManagerCommand
import dev.tarkan.titlemanager.bukkit.command.TitleManagerCommand
import dev.tarkan.titlemanager.bukkit.command.actionbar.ActionbarBroadcastSubCommand
import dev.tarkan.titlemanager.bukkit.command.actionbar.ActionbarMessageSubCommand
import dev.tarkan.titlemanager.bukkit.command.actionbar.ActionbarSubCommand
import dev.tarkan.titlemanager.bukkit.command.actionbar.WelcomeActionbarToggleSubCommand
import dev.tarkan.titlemanager.bukkit.command.bossbar.BossBarSubCommand
import dev.tarkan.titlemanager.bukkit.command.playerlist.PlayerListSubCommand
import dev.tarkan.titlemanager.bukkit.command.playerlist.PlayerListToggleSubCommand
import dev.tarkan.titlemanager.bukkit.command.sidebar.SidebarSubCommand
import dev.tarkan.titlemanager.bukkit.command.sidebar.SidebarToggleSubCommand
import dev.tarkan.titlemanager.bukkit.command.subcommands.AnnounceSubCommand
import dev.tarkan.titlemanager.bukkit.command.subcommands.DiagnosticsSubCommand
import dev.tarkan.titlemanager.bukkit.command.subcommands.ListAnimationsSubCommand
import dev.tarkan.titlemanager.bukkit.command.subcommands.ReloadSubCommand
import dev.tarkan.titlemanager.bukkit.command.subcommands.VersionSubCommand
import dev.tarkan.titlemanager.bukkit.command.title.TitleBroadcastSubCommand
import dev.tarkan.titlemanager.bukkit.command.title.TitleMessageSubCommand
import dev.tarkan.titlemanager.bukkit.command.title.TitleSubCommand
import dev.tarkan.titlemanager.bukkit.command.title.WelcomeTitleToggleSubCommand
import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.configuration.AdvancedConfiguration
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
import dev.tarkan.titlemanager.bukkit.countdown.OwnedCountdowns
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeAnimationDiagnostics
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilities
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilityRegistry
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeDiagnosticsService
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeServerVersion
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeVersionModule
import dev.tarkan.titlemanager.bukkit.diagnostics.VersionModuleSelector
import dev.tarkan.titlemanager.bukkit.integration.BungeeCordService
import dev.tarkan.titlemanager.bukkit.integration.ExternalPlaceholderIntegration
import dev.tarkan.titlemanager.bukkit.integration.VaultIntegration
import dev.tarkan.titlemanager.bukkit.lifecycle.TitleManagerReloader
import dev.tarkan.titlemanager.bukkit.listeners.BossBarFeatureListener
import dev.tarkan.titlemanager.bukkit.listeners.ConfiguredDisplaysListener
import dev.tarkan.titlemanager.bukkit.listeners.PlayerContextListener
import dev.tarkan.titlemanager.bukkit.listeners.UpdateNotificationListener
import dev.tarkan.titlemanager.bukkit.metrics.MetricsService
import dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.PaperComponents
import dev.tarkan.titlemanager.bukkit.storage.CachedPlayerStorage
import dev.tarkan.titlemanager.bukkit.storage.PlayerStorage
import dev.tarkan.titlemanager.bukkit.storage.SqlitePlayerStore
import dev.tarkan.titlemanager.bukkit.storage.schema.PlayerInfo
import dev.tarkan.titlemanager.bukkit.text.HudFormatting
import dev.tarkan.titlemanager.bukkit.update.GitHubReleaseUpdateClient
import dev.tarkan.titlemanager.bukkit.update.UpdateClient
import dev.tarkan.titlemanager.bukkit.update.UpdateService
import dev.tarkan.titlemanager.minecraft.storage.PlayerPersistence
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.animation.AnimationParser
import dev.tarkan.titlemanager.selection.SelectionHistory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import org.bukkit.event.HandlerList
import org.bukkit.plugin.ServicePriority
import org.bukkit.plugin.java.JavaPlugin
import org.koin.core.KoinApplication
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module
import java.time.Clock
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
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

    companion object {
        internal var versionModuleSelectorFactory: () -> VersionModuleSelector = { VersionModuleSelector.fromServiceLoader() }
        internal var updateClientFactory: () -> UpdateClient = { GitHubReleaseUpdateClient() }
        private const val VAULT_ECONOMY_CLASS = "net.milkbowl.vault.economy.Economy"
        private const val VAULT_PERMISSION_CLASS = "net.milkbowl.vault.permission.Permission"
    }

    internal val ownedCountdowns by lazy { OwnedCountdowns(this, serverClock()) }
    val bossBars = BossBarActivations(this)

    internal var playerRuntime = lazy { PlayerContext.Runtime() }
        private set

    private val formatter = lazy { HudFormatting(RuntimeServerVersion.from(server), logger::warning) }
    internal val hudFormatting by formatter

    private lateinit var koin: KoinApplication
    private var installedServices: AutoCloseable? = null
    private var koinStarted = false
    private var activeStorage: PlayerStorage? = null
    private var activeAnnouncer: AnnouncerService? = null
    val announcer: AnnouncerService get() = checkNotNull(activeAnnouncer) { "Announcement service is closed" }
    private var configuredDisplays: ConfiguredDisplaysListener? = null
    private var bossBarListener: BossBarFeatureListener? = null
    private var configuredCountdowns: Lazy<CountdownService>? = null
    val countdowns: CountdownService get() = checkNotNull(configuredCountdowns) { "Configured Countdowns are disabled" }.value
    private val activeCountdowns get() = configuredCountdowns?.takeIf { it.isInitialized() }?.value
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

    override fun onEnable() {
        val registry = transformationRegistry()
        registry.activate()
        server.pluginManager.registerEvents(registry, this)
        var adapter: RuntimeVersionModule? = null
        try {
            val configuration = ConfigurationManager(this, dataFolder.toPath())
            val selector = createVersionModuleSelector()
            adapter = selector.select(server, RuntimeServerVersion.from(server), paperComponents)
            applyConfiguration(configuration, selector, adapter)
        } catch (failure: Throwable) {
            if (!koinStarted) runCatching { adapter?.close() }.onFailure(failure::addSuppressed)
            if (activeStorage != null) runCatching { stopRuntime() }.onFailure(failure::addSuppressed)
            if (failure !is ConfigurationException) throw failure
            enterSafeMode(failure)
        }
    }

    val pluginVersion: String
        get() = pluginMetaVersion() ?: pluginDescriptionVersion()

    internal open fun openPersistence(): PlayerPersistence<PlayerInfo, SelectionHistory> {
        val file = dataFolder.resolve("playerinfo.sqlite")
        val log = logger
        return PlayerPersistence.owned({ SqlitePlayerStore(file, log) }) { error ->
            log.warning("Cannot save player data: ${error.message}")
        }
    }

    private fun applyConfiguration(
        configurationManager: ConfigurationManager,
        versionModuleSelector: VersionModuleSelector,
        runtimeVersionModule: RuntimeVersionModule,
    ) {
        val starting = !koinStarted
        val previous = if (starting) null else koin.koin.get<ConfigurationManager>()
        val clock = serverClock()
        configurationManager.placeholderConfiguration.simpleDateFormat.timeZone = TimeZone.getTimeZone(clock.zone)
        val serverTime = ServerTime(clock, configurationManager.placeholderConfiguration.simpleDateFormat)
        val runtimeCapabilityRegistry = RuntimeCapabilityRegistry(runtimeVersionModule)
        val runtimeCapabilities = runtimeCapabilityRegistry.normalRuntime(server)
        if (starting) configurationFailureRuntimeCapabilities = runtimeCapabilities
        val isVaultEconomyAvailable = isServicePresent(VAULT_ECONOMY_CLASS)
        val isVaultPermissionGroupsAvailable = hasVaultPermissionGroupSupport()

        RuntimeConfigurationValidator(
            vaultEconomyAvailable = isVaultEconomyAvailable,
            vaultPermissionGroupsAvailable = isVaultPermissionGroupsAvailable,
        ).validate(configurationManager, runtimeCapabilities)

        val animationsFolder = DefaultAnimationFiles.copyMissingTo(
            dataFolder.toPath(),
            ::getResource,
            configurationManager.advancedConfiguration.textFormat == TextFormat.LEGACY,
        )

        val paths = animationsFolder
            .listDirectoryEntries("*.txt")
            .filter { !it.isDirectory() }

        configurationManager.validateReferences(paths)
        val animationFiles = configurationManager.sources.assets(paths)
        if (!starting) configurationManager.validatePlayback(animationFiles)
        val changes = ConfigurationChanges(previous, configurationManager)
        val advancedConfiguration = configurationManager.advancedConfiguration
        val parser = IntermediaryParser(50u)
        val variables = variablePlaceholders(
            configurationManager,
            serverTime,
            { hudFormatting },
            isVaultEconomyAvailable,
            isVaultPermissionGroupsAvailable,
            onWarning = logger::warning,
        ) { koin.koin }
        lateinit var playback: AnimationParser<PlayerContext>
        val animations = animationPlaceholders(configurationManager.gradientsConfiguration, animationFiles, parser) { playback }
        playback = playerAnimationParser(variables, animations, configurationManager.placeholderConfiguration)

        // Prepare the replacement without touching the live registry or acquiring another
        // connection pool, dispatcher, listener, timer or player session.
        val settings = module {
            single { configurationManager }
            single { advancedConfiguration }
            single { configurationManager.placeholderConfiguration }
            single { configurationManager.gradientsConfiguration }
            single { configurationManager.hooksConfiguration }
            single { parser }
            single { variables }
            single { animations }
            single { playback }
            if (changes.playerList || changes.sidebar) singleOf(::StaticHudText)
            if (changes.rendering) singleOf(::SharedAnimationFrames)
            single { MiniMessageAnimations(get(), get(), get(), animationFiles, get(), configurationManager.namedStyles) }
            single { RuntimeAnimationDiagnostics(animationFiles.size) }
            singleOf(::RuntimeDiagnosticsService)
            if (isVaultEconomyAvailable || isVaultPermissionGroupsAvailable) {
                single { VaultIntegration(this@TitleManagerPlugin, configurationManager.placeholderConfiguration) }
            }

            single { AnnounceSubCommand(get(), configurationManager, announcer, ::commandSucceeded) }
            singleOf(::TitleSubCommand)
            single { ActionbarSubCommand(get(), get(), get(), get(), get(), get(), configurationManager.actionbarConfiguration) }
            single { BossBarSubCommand(this@TitleManagerPlugin, get(), get(), configurationManager.bossBarsConfiguration) }
            single { CountdownSubCommand(get(), { configuredCountdowns?.value }, ::commandSucceeded) }
            singleOf(::SidebarSubCommand)
            singleOf(::PlayerListSubCommand)
            singleOf(::TitleBroadcastSubCommand)
            singleOf(::TitleMessageSubCommand)
            single { ActionbarBroadcastSubCommand(get(), get(), configurationManager.actionbarConfiguration) }
            singleOf(::ListAnimationsSubCommand)
            single { ActionbarMessageSubCommand(get(), get(), configurationManager.actionbarConfiguration) }
            singleOf(::DiagnosticsSubCommand)
            singleOf(::ReloadSubCommand)
            singleOf(::VersionSubCommand)
            singleOf(::SidebarToggleSubCommand)
            singleOf(::PlayerListToggleSubCommand)
            singleOf(::WelcomeTitleToggleSubCommand)
            singleOf(::WelcomeActionbarToggleSubCommand)
            singleOf(::TitleManagerCommand)
        }

        if (starting) {
            val storage = CachedPlayerStorage(openPersistence())
            activeStorage = storage
            val services = module {
                single<TitleManagerPlugin> { this@TitleManagerPlugin }
                single<TitleManagerReloader> { TitleManagerReloader(::reload) }
                single<TitleManagerApi> { DefaultTitleManagerApi { this@TitleManagerPlugin.koin.koin.get() } }
                single<PlayerStorage> { storage }
                single { CoroutineScopeManager(this@TitleManagerPlugin, createAsyncDispatcher(), coroutineExceptionHandler()) }
                singleOf(::PlayerContextManager)
                single { BuiltInPlaceholders(get(), get(), get(), get(), serverTime, get()) }
                single { versionModuleSelector }
                single { runtimeVersionModule }
                single { runtimeCapabilityRegistry }
                single<UpdateClient> { createUpdateClient() }
                singleOf(::UpdateService)
                singleOf(::MetricsService)
                single { createExternalPlaceholderIntegration() }
                single { BungeeCordService(this@TitleManagerPlugin) }
                singleOf(::PlayerContextListener)
                singleOf(::UpdateNotificationListener)
            }
            koin = startKoin { modules(services, settings) }
            koinStarted = true
        } else {
            koin.koin.loadModules(listOf(settings))
            koin.koin.get<BuiltInPlaceholders>().configure(variables, advancedConfiguration, serverTime)
            if (formatter.isInitialized()) hudFormatting.resetWarnings()
        }
        playerRuntime = lazy { PlayerContext.Runtime(animationFiles) }
        reportConfiguration(configurationManager, runtimeVersionModule.id)
        configureIntegrations(configurationManager, changes, starting)
        configureDisplays(configurationManager, runtimeCapabilities, changes, clock, starting)

        val command = koin.koin.get<TitleManagerCommand>()
        getCommand("titlemanager")?.setExecutor(command)
        getCommand("titlemanager")?.setTabCompleter(command)
        if (starting) server.servicesManager.register(TitleManagerApi::class.java, koin.koin.get(), this, ServicePriority.Normal)
        if (installedServices == null) installedServices = TitleManagerProvider.install(this, koin.koin.get())
        configurationFailure = null
        configurationFailureRuntimeCapabilities = null
    }

    private fun reportConfiguration(configurationManager: ConfigurationManager, moduleId: String) {
        val advancedConfiguration = configurationManager.advancedConfiguration
        configurationManager.warnings.forEach(logger::warning)
        configurationManager.extensionDiagnostics.forEach { logger.warning("${it.location}: ${it.message}") }
        val retired = configurationManager.retiredAdvancedSettings.filter(warnedRetiredSettings::add)
        if (retired.isNotEmpty()) {
            logger.warning("Ignoring retired settings in advanced.yml. You can remove ${retired.joinToString()}.")
        }
        if (advancedConfiguration.debug) {
            logger.info(
                "Debug mode enabled: runtimeModule=$moduleId, " +
                    "usingConfig=${advancedConfiguration.usingConfig}, " +
                    "usingBungeeCord=${advancedConfiguration.usingBungeeCord}",
            )
        }
    }

    private fun configureIntegrations(configurationManager: ConfigurationManager, changes: ConfigurationChanges, starting: Boolean) {
        val advancedConfiguration = configurationManager.advancedConfiguration
        if (changes.bungee) {
            if (advancedConfiguration.usingBungeeCord) {
                koin.koin.get<BungeeCordService>().start()
            } else if (!starting) {
                koin.koin.get<BungeeCordService>().close()
            }
        }
        if (changes.updates) koin.koin.get<UpdateService>().configure(advancedConfiguration)
        koin.koin.get<MetricsService>().configure(configurationManager)
    }

    private fun configureDisplays(
        configurationManager: ConfigurationManager,
        runtimeCapabilities: RuntimeCapabilities,
        changes: ConfigurationChanges,
        clock: Clock,
        starting: Boolean,
    ) {
        val advancedConfiguration = configurationManager.advancedConfiguration
        val playerContextManager = koin.koin.get<PlayerContextManager>()
        if (changes.announcements) {
            val format = configurationManager.announcerConfiguration.textFormat ?: advancedConfiguration.textFormat
            val displays = BukkitAnnouncementDisplays(playerContextManager, format, runtimeCapabilities)
            activeAnnouncer = activeAnnouncer?.also {
                it.detach()
                it.attach(configurationManager, playerContextManager, displays)
            } ?: AnnouncerService(this, configurationManager, playerContextManager, displays)
        }
        if (starting) server.pluginManager.registerEvents(koin.koin.get<PlayerContextListener>(), this)
        if (changes.countdowns) configureTimers(configurationManager, clock)
        val playerStorage = checkNotNull(activeStorage)
        configureWelcomes(configurationManager, playerContextManager, playerStorage, changes.welcome)
        if (starting) {
            bossBarListener = BossBarFeatureListener(this, koin.koin.get(), koin.koin.get(), playerStorage)
            server.pluginManager.registerEvents(koin.koin.get<UpdateNotificationListener>(), this)
        }

        if (changes.bossBars) configureBossBars(configurationManager, runtimeCapabilities, playerContextManager)
        for (player in server.onlinePlayers) {
            val context = playerContextManager.getContext(player)
            if (starting) context.optionalBossBarsVisible = runBlocking { playerStorage.load(player.uniqueId) }.isBossBarEnabled
            context.reload(changes)
            if (changes.bossBars) bossBars.join(context)
        }
        if (advancedConfiguration.usingConfig) {
            if (changes.announcements) announcer.start() else announcer.restartLegacy()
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
                configuredDisplays = ConfiguredDisplaysListener(this, koin.koin.get(), configurationManager, playerContextManager, playerStorage)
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
        val showBars = configuredBars.enabled && configurationManager.advancedConfiguration.usingConfig &&
            runtimeCapabilities.isAvailable(RuntimeCapability.BOSS_BAR)
        if (configuredBars.enabled && configurationManager.advancedConfiguration.usingConfig && !showBars) {
            logger.warning("boss-bars.yml: Skipping configured bars. ${runtimeCapabilities.status(RuntimeCapability.BOSS_BAR)?.render()}")
        }
        bossBars.configure(configuredBars.takeIf { showBars }, playerContextManager, activeCountdowns)
    }

    private fun configureTimers(configurationManager: ConfigurationManager, clock: Clock) {
        val timers = activeCountdowns
        if (!configurationManager.advancedConfiguration.usingConfig) {
            timers?.save()
            timers?.close()
            configuredCountdowns = null
        } else {
            timers?.detach()
            fun startTimers() = CountdownService(this, configurationManager, announcer, clock, timers)
            val definitions = configurationManager.countdownsConfiguration.definitions
            val needed = definitions.isNotEmpty() || timers != null || dataFolder.resolve("countdown-state.json").isFile
            configuredCountdowns = if (needed) lazyOf(startTimers()) else lazy(::startTimers)
            if (definitions.values.any { it.scope == CountdownScope.PLAYER }) {
                server.pluginManager.registerEvents(countdowns, this)
            }
        }
    }

    private fun enterSafeMode(exception: ConfigurationException) {
        koinStarted = false
        configurationFailure = exception
        logger.severe("TitleManager started in safe mode: ${exception.message}")
        getCommand("titlemanager")?.setExecutor(
            SafeModeTitleManagerCommand(
                pluginVersion,
                exception,
                reload = {
                    reload()
                    SafeModeReloadResult(
                        recovered = koinStarted,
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

    override fun onDisable() {
        try {
            try {
                installedServices?.close()
                installedServices = null
                bossBars.shutdown()
                ownedCountdowns.shutdown()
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
        activeStorage.use {
            activeStorage = null
            if (!koinStarted) return
            try {
                server.servicesManager.unregister(TitleManagerApi::class.java, koin.koin.get<TitleManagerApi>())
                closeRuntimeResources()
            } finally {
                koinStarted = false
                stopKoin()
            }
        }
    }

    fun reload() {
        if (koinStarted) {
            applyConfiguration(ConfigurationManager(this, dataFolder.toPath()), koin.koin.get(), koin.koin.get())
        } else {
            stopRuntime()
            onEnable()
        }
    }

    open val elapsedTimeSource: kotlin.time.TimeSource get() = kotlin.time.TimeSource.Monotonic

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
    open fun elapsedMilliseconds(): Long = System.nanoTime() / 1_000_000

    protected open fun serverClock(): Clock = Clock.systemDefaultZone()

    protected open fun createUpdateClient(): UpdateClient = updateClientFactory()

    protected open fun createExternalPlaceholderIntegration() = ExternalPlaceholderIntegration(this)

    protected open fun coroutineExceptionHandler(): CoroutineExceptionHandler? = null

    protected open fun createAsyncDispatcher(): CoroutineDispatcher {
        val workers = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(1, 2)
        return ThreadPoolExecutor(
            workers,
            workers,
            30,
            TimeUnit.SECONDS,
            ArrayBlockingQueue(4096),
            Thread.ofPlatform().daemon().name("TitleManager HUD ", 1).factory(),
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

    @Suppress("UNCHECKED_CAST")
    private fun isServicePresent(className: String): Boolean = try {
        val serviceClass = Class.forName(className, false, javaClass.classLoader) as Class<Any>
        server.servicesManager.getRegistration(serviceClass) != null
    } catch (_: ClassNotFoundException) {
        false
    }

    @Suppress("UNCHECKED_CAST")
    private fun hasVaultPermissionGroupSupport(): Boolean {
        return try {
            val serviceClass = Class.forName(VAULT_PERMISSION_CLASS, false, javaClass.classLoader) as Class<Any>
            val provider = server.servicesManager.getRegistration(serviceClass)?.provider ?: return false
            provider.javaClass.getMethod("hasGroupSupport").invoke(provider) == true
        } catch (_: ClassNotFoundException) {
            false
        } catch (_: ReflectiveOperationException) {
            false
        }
    }

    private fun closeRuntimeResources() {
        val advancedConfiguration = koin.koin.get<AdvancedConfiguration>()

        activeAnnouncer?.close()
        activeAnnouncer = null
        koin.koin.get<PlayerContextListener>().close()
        bossBarListener?.close()
        bossBarListener = null
        koin.koin.get<UpdateNotificationListener>().close()

        if (advancedConfiguration.usingConfig) {
            configuredDisplays?.close()
            configuredDisplays = null
            activeCountdowns?.let { countdowns ->
                countdowns.save()
                countdowns.close()
            }
            configuredCountdowns = null
        }

        koin.koin.get<BungeeCordService>().close()
        koin.koin.get<PlayerContextManager>().close()
        actionbarScope?.close()
        actionbarScope = null
        koin.koin.get<BuiltInPlaceholders>().close()
        koin.koin.get<RuntimeVersionModule>().close()
        koin.koin.get<CoroutineScopeManager>().close()
    }
}
