package dev.tarkan.titlemanager.bukkit.plugin

import dev.tarkan.titlemanager.bukkit.animation.BossBarAnimations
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
import dev.tarkan.titlemanager.bukkit.configuration.ActionbarConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.AdvancedConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.AnnouncerConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.BossBarsConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.CountdownScope
import dev.tarkan.titlemanager.bukkit.configuration.GradientsConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.HooksConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.PlaceholderConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.PlayerListConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.RuntimeConfigurationValidator
import dev.tarkan.titlemanager.bukkit.configuration.ScoreboardConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.configuration.WelcomeActionbarConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.WelcomeTitleConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.validatePlayback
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
import dev.tarkan.titlemanager.bukkit.lifecycle.TransactionalTitleManagerReloader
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
import dev.tarkan.titlemanager.parser.placeholder.animation.AnimationPlaceholderRegistry
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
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
    private var reloading: PlayerContextManager? = null
    private var reloadingAnnouncer: AnnouncerService? = null
    private var activeCountdowns: CountdownService? = null
    private var reloadingCountdowns: CountdownService? = null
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
        try {
            enablePlugin()
        } catch (failure: Throwable) {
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

    private fun enablePlugin() {
        configurationFailureRuntimeCapabilities = null
        val configurationManager = ConfigurationManager(this, dataFolder.toPath())
        configurationManager.warnings.forEach(logger::warning)
        configurationManager.extensionDiagnostics.forEach { logger.warning("${it.location}: ${it.message}") }
        val retired = configurationManager.retiredAdvancedSettings.filter(warnedRetiredSettings::add)
        if (retired.isNotEmpty()) {
            logger.warning("Ignoring retired settings in advanced.yml. You can remove ${retired.joinToString()}.")
        }
        val clock = serverClock()
        configurationManager.placeholderConfiguration.simpleDateFormat.timeZone = TimeZone.getTimeZone(clock.zone)
        val serverTime = ServerTime(clock, configurationManager.placeholderConfiguration.simpleDateFormat)
        val versionModuleSelector = createVersionModuleSelector()
        val runtimeVersionModule = versionModuleSelector.select(server, RuntimeServerVersion.from(server), paperComponents)
        val runtimeCapabilityRegistry = RuntimeCapabilityRegistry(runtimeVersionModule)
        val runtimeCapabilities = runtimeCapabilityRegistry.normalRuntime(server)
        configurationFailureRuntimeCapabilities = runtimeCapabilities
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

        val animationFiles = animationsFolder
            .listDirectoryEntries("*.txt")
            .filter { !it.isDirectory() }

        val configuredBars = configurationManager.bossBarsConfiguration
        val showBars = configuredBars.enabled && configurationManager.advancedConfiguration.usingConfig &&
            runtimeCapabilities.isAvailable(RuntimeCapability.BOSS_BAR)
        if (configuredBars.enabled && configurationManager.advancedConfiguration.usingConfig && !showBars) {
            logger.warning("boss-bars.yml: Skipping configured bars. ${runtimeCapabilities.status(RuntimeCapability.BOSS_BAR)?.render()}")
        }

        if (reloading != null && formatter.isInitialized()) hudFormatting.resetWarnings()
        playerRuntime = lazy { PlayerContext.Runtime() }
        val playerStorage = CachedPlayerStorage(openPersistence())
        activeStorage = playerStorage
        koin = startKoin {
            modules(
                module {
                    single<TitleManagerPlugin> { this@TitleManagerPlugin }
                    single<TitleManagerReloader> { createReloader() }
                    single<TitleManagerApi> { DefaultTitleManagerApi { this@TitleManagerPlugin.koin.koin.get() } }

                    single<ConfigurationManager>(createdAtStart = true) { configurationManager }
                    single<AdvancedConfiguration>(createdAtStart = true) { configurationManager.advancedConfiguration }
                    single<PlayerListConfiguration>(createdAtStart = true) { configurationManager.playerListConfiguration }
                    single<PlaceholderConfiguration>(createdAtStart = true) { configurationManager.placeholderConfiguration }
                    single<WelcomeTitleConfiguration>(createdAtStart = true) { configurationManager.welcomeTitleConfiguration }
                    single<ActionbarConfiguration> { configurationManager.actionbarConfiguration }
                    single<BossBarsConfiguration> { configuredBars }
                    single<WelcomeActionbarConfiguration>(createdAtStart = true) { configurationManager.welcomeActionbarConfiguration }
                    single<ScoreboardConfiguration>(createdAtStart = true) { configurationManager.scoreboardConfiguration }
                    single<GradientsConfiguration>(createdAtStart = true) { configurationManager.gradientsConfiguration }
                    single<AnnouncerConfiguration>(createdAtStart = true) { configurationManager.announcerConfiguration }
                    single<HooksConfiguration>(createdAtStart = true) { configurationManager.hooksConfiguration }

                    single<PlayerStorage> { playerStorage }

                    single { CoroutineScopeManager(this@TitleManagerPlugin, createAsyncDispatcher(), coroutineExceptionHandler()) }
                    singleOf(::PlayerContextManager)
                    singleOf(::StaticHudText)
                    singleOf(::SharedAnimationFrames)
                    single { BuiltInPlaceholders(get(), get(), get(), get(), serverTime, get()) }
                    single<IntermediaryParser>(createdAtStart = true) { IntermediaryParser(50u) }

                    single<VariablePlaceholderRegistry<PlayerContext>>(createdAtStart = true) {
                        variablePlaceholders(
                            configurationManager,
                            serverTime,
                            { hudFormatting },
                            isVaultEconomyAvailable,
                            isVaultPermissionGroupsAvailable,
                            onWarning = this@TitleManagerPlugin.logger::warning,
                        ) { this@TitleManagerPlugin.koin.koin }
                    }

                    single<AnimationPlaceholderRegistry<PlayerContext>>(createdAtStart = true) {
                        animationPlaceholders(
                            configurationManager.gradientsConfiguration,
                            animationFiles,
                            koin.get<IntermediaryParser>(),
                        ) { koin.get<AnimationParser<PlayerContext>>() }
                    }

                    single<AnimationParser<PlayerContext>>(createdAtStart = true) { playerAnimationParser(get(), get(), get()) }
                    single { BossBarAnimations(get(), get(), get(), animationFiles, get(), get()) }
                    single { MiniMessageAnimations(get(), get(), get(), animationFiles, get(), configurationManager.namedStyles) }
                    single { RuntimeAnimationDiagnostics(animationFiles.size) }
                    single<VersionModuleSelector> { versionModuleSelector }
                    single<RuntimeVersionModule> { runtimeVersionModule }
                    single<RuntimeCapabilityRegistry> { runtimeCapabilityRegistry }
                    single<UpdateClient> { createUpdateClient() }
                    singleOf(::UpdateService)
                    singleOf(::RuntimeDiagnosticsService)
                    singleOf(::MetricsService)

                    single { AnnounceSubCommand(get(), get(), get(), ::commandSucceeded) }
                    singleOf(::TitleSubCommand)
                    singleOf(::ActionbarSubCommand)
                    singleOf(::BossBarSubCommand)
                    single { CountdownSubCommand(get(), { getOrNull() }, ::commandSucceeded) }
                    singleOf(::SidebarSubCommand)
                    singleOf(::PlayerListSubCommand)
                    singleOf(::TitleBroadcastSubCommand)
                    singleOf(::TitleMessageSubCommand)
                    singleOf(::ActionbarBroadcastSubCommand)
                    singleOf(::ListAnimationsSubCommand)
                    single { ActionbarMessageSubCommand(get(), get(), get()) }
                    singleOf(::DiagnosticsSubCommand)
                    singleOf(::ReloadSubCommand)
                    singleOf(::VersionSubCommand)
                    singleOf(::SidebarToggleSubCommand)
                    singleOf(::PlayerListToggleSubCommand)
                    singleOf(::WelcomeTitleToggleSubCommand)
                    singleOf(::WelcomeActionbarToggleSubCommand)
                    singleOf(::TitleManagerCommand)
                    single { createExternalPlaceholderIntegration() }
                    single { BungeeCordService(this@TitleManagerPlugin) }
                    single {
                        val format = configurationManager.announcerConfiguration.textFormat
                            ?: configurationManager.advancedConfiguration.textFormat
                        val displays = BukkitAnnouncementDisplays(get(), format, runtimeCapabilities)
                        reloadingAnnouncer?.also { it.attach(configurationManager, get(), displays) }
                            ?: AnnouncerService(get(), get(), get(), displays)
                    }
                    if (configurationManager.advancedConfiguration.usingConfig) {
                        // No service, timers or listeners for empty installations until the
                        // first ad hoc command. Resume existing timers before attaching displays.
                        val needed = configurationManager.countdownsConfiguration.definitions.isNotEmpty() ||
                            reloadingCountdowns != null || dataFolder.resolve("countdown-state.json").isFile
                        single(createdAtStart = needed) {
                            CountdownService(get(), configurationManager, get(), clock, reloadingCountdowns)
                                .also { activeCountdowns = it }
                        }
                    }
                    if (isVaultEconomyAvailable || isVaultPermissionGroupsAvailable) {
                        single { VaultIntegration(this@TitleManagerPlugin, configurationManager.placeholderConfiguration) }
                    }

                    singleOf(::PlayerContextListener)
                    singleOf(::ConfiguredDisplaysListener)
                    singleOf(::BossBarFeatureListener)
                    singleOf(::UpdateNotificationListener)
                },
            )
        }

        koinStarted = true

        val advancedConfiguration = koin.koin.get<AdvancedConfiguration>()
        if (advancedConfiguration.debug) {
            logger.info(
                "Debug mode enabled: runtimeModule=${runtimeVersionModule.id}, " +
                    "usingConfig=${advancedConfiguration.usingConfig}, " +
                    "usingBungeeCord=${advancedConfiguration.usingBungeeCord}",
            )
        }

        server.pluginManager.registerEvents(koin.koin.get<PlayerContextListener>(), this)

        if (advancedConfiguration.usingConfig) {
            if (configurationManager.countdownsConfiguration.definitions.values.any { it.scope == CountdownScope.PLAYER }) {
                server.pluginManager.registerEvents(koin.koin.get<CountdownService>(), this)
            }
            server.pluginManager.registerEvents(koin.koin.get<ConfiguredDisplaysListener>(), this)
        }
        server.pluginManager.registerEvents(koin.koin.get<BossBarFeatureListener>(), this)

        if (advancedConfiguration.usingBungeeCord) {
            koin.koin.get<BungeeCordService>().start()
        }
        koin.koin.get<UpdateService>().start()
        koin.koin.get<MetricsService>()
        server.pluginManager.registerEvents(koin.koin.get<UpdateNotificationListener>(), this)

        val playerContextManager = koin.koin.get<PlayerContextManager>()

        bossBars.configure(configuredBars.takeIf { showBars }, playerContextManager, activeCountdowns)
        runBlocking {
            for (player in server.onlinePlayers) {
                val playerInfo = playerStorage.load(player.uniqueId)
                reloading?.let { playerContextManager.adopt(player, it) }
                val context = playerContextManager.getContext(player)
                context.refreshBackgroundActionbar()

                context.optionalBossBarsVisible = playerInfo.isBossBarEnabled
                bossBars.join(context)

                if (advancedConfiguration.usingConfig && playerInfo.isPlayerListEnabled) {
                    context.setConfigPlayerList()
                }

                if (advancedConfiguration.usingConfig && playerInfo.isSidebarEnabled) {
                    context.setConfigScoreboard()
                }
            }
        }

        if (advancedConfiguration.usingConfig) koin.koin.get<AnnouncerService>().start()

        val command = koin.koin.get<TitleManagerCommand>()
        getCommand("titlemanager")?.setExecutor(command)
        getCommand("titlemanager")?.setTabCompleter(command)
        server.servicesManager.register(TitleManagerApi::class.java, koin.koin.get(), this, ServicePriority.Normal)
        if (installedServices == null) installedServices = TitleManagerProvider.install(this, koin.koin.get())
        configurationFailure = null
        configurationFailureRuntimeCapabilities = null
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
        createReloader().reload()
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

    private fun createReloader() = TransactionalTitleManagerReloader(
        isRuntimeStarted = { koinStarted },
        validateConfiguration = {
            val candidate = ConfigurationManager(this, dataFolder.toPath())
            // Check registrations even when displays are disabled. Reject unavailable
            // capabilities and providers before tearing down the running displays.
            candidate.validatePlayback(dataFolder.toPath())
            RuntimeConfigurationValidator(
                vaultEconomyAvailable = isServicePresent(VAULT_ECONOMY_CLASS),
                vaultPermissionGroupsAvailable = hasVaultPermissionGroupSupport(),
            ).validate(candidate, koin.koin.get<RuntimeCapabilityRegistry>().normalRuntime(server))
        },
        disableRuntime = {
            if (koinStarted) {
                reloading = koin.koin.get<PlayerContextManager>()
                reloadingCountdowns = activeCountdowns
                reloadingAnnouncer = koin.koin.get<AnnouncerService>()
            }
            stopRuntime()
        },
        enableRuntime = {
            try {
                onEnable()
            } finally {
                // Any players no longer online must not retain jobs or suspensions.
                reloading?.close()
                reloading = null
                reloadingCountdowns = null
                reloadingAnnouncer = null
            }
        },
    )

    private fun closeRuntimeResources() {
        val advancedConfiguration = koin.koin.get<AdvancedConfiguration>()

        reloadingAnnouncer?.detach() ?: koin.koin.get<AnnouncerService>().close()
        koin.koin.get<PlayerContextListener>().close()
        koin.koin.get<BossBarFeatureListener>().close()
        koin.koin.get<UpdateNotificationListener>().close()

        if (advancedConfiguration.usingConfig) {
            koin.koin.get<ConfiguredDisplaysListener>().close()
            activeCountdowns?.let { countdowns ->
                if (reloadingCountdowns == null) countdowns.save()
                countdowns.close()
                activeCountdowns = null
            }
        }

        koin.koin.get<BungeeCordService>().close()
        if (reloading != null) {
            koin.koin.get<PlayerContextManager>().detachRuntime()
        } else {
            koin.koin.get<PlayerContextManager>().close()
            actionbarScope?.close()
            actionbarScope = null
        }
        koin.koin.get<BuiltInPlaceholders>().close()
        koin.koin.get<RuntimeVersionModule>().close()
        koin.koin.get<CoroutineScopeManager>().close()
    }
}
