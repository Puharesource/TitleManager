package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeVersionModule
import dev.tarkan.titlemanager.bukkit.plugin.CustomTransformations
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.engine.animation.AnimationEngine
import dev.tarkan.titlemanager.minecraft.authoring.ActionbarSource
import dev.tarkan.titlemanager.minecraft.authoring.AnnouncementSource
import dev.tarkan.titlemanager.minecraft.authoring.BossBarSource
import dev.tarkan.titlemanager.minecraft.authoring.CountdownSource
import dev.tarkan.titlemanager.minecraft.authoring.DesignValidator
import dev.tarkan.titlemanager.minecraft.authoring.ExtensionSettings
import dev.tarkan.titlemanager.minecraft.authoring.MessageLibrary
import dev.tarkan.titlemanager.minecraft.authoring.PlayerListSource
import dev.tarkan.titlemanager.minecraft.authoring.SidebarSource
import dev.tarkan.titlemanager.minecraft.authoring.SourceException
import dev.tarkan.titlemanager.minecraft.authoring.SourceValue
import dev.tarkan.titlemanager.minecraft.authoring.SplitWelcomeSource
import dev.tarkan.titlemanager.minecraft.authoring.WelcomeSource
import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import dev.tarkan.titlemanager.minecraft.yaml.YamlReader
import dev.tarkan.titlemanager.minecraft.yaml.internal.readSettingsYaml
import dev.tarkan.titlemanager.text.InlineObject
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.fileSize
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.walk
import kotlin.io.path.writeText

open class ConfigurationException(message: String, cause: Throwable? = null) : IllegalStateException(message, cause)

class ConfigurationLoadException(
    val fileName: String,
    cause: Throwable,
) : ConfigurationException("Failed to load configuration file '$fileName': ${cause.message}", cause)

fun interface ConfigurationResourceProvider {
    fun openResource(path: String): InputStream?
}

class PluginConfigurationResourceProvider(private val plugin: TitleManagerPlugin) : ConfigurationResourceProvider {
    override fun openResource(path: String): InputStream? = plugin.getResource(path)
}

class ConfigurationManager private constructor(
    private val resourceProvider: ConfigurationResourceProvider,
    private val dataFolder: Path,
    transformations: CustomTransformations?,
    private val engine: AnimationEngine?,
    private val defaults: HudDefaults = HudDefaults(),
) {
    constructor(resourceProvider: ConfigurationResourceProvider, dataFolder: Path) : this(resourceProvider, dataFolder, null, null)
    constructor(resourceProvider: ConfigurationResourceProvider, dataFolder: Path, engine: AnimationEngine) : this(resourceProvider, dataFolder, null, engine)
    constructor(plugin: TitleManagerPlugin, dataFolder: Path) :
        this(PluginConfigurationResourceProvider(plugin), dataFolder, plugin.transformations, null)

    internal constructor(plugin: TitleManagerPlugin, module: RuntimeVersionModule) :
        this(PluginConfigurationResourceProvider(plugin), plugin.dataFolder.toPath(), plugin.transformations, null, HudDefaults(module))

    internal companion object {
        const val ADVANCED_CONFIGURATION_FILE_NAME = ConfigurationFiles.ADVANCED_CONFIGURATION_FILE_NAME
        const val PLAYER_LIST_CONFIGURATION_FILE_NAME = ConfigurationFiles.PLAYER_LIST_CONFIGURATION_FILE_NAME
        const val PLACEHOLDER_CONFIGURATION_FILE_NAME = ConfigurationFiles.PLACEHOLDER_CONFIGURATION_FILE_NAME
        const val WELCOME_TITLE_CONFIGURATION_FILE_NAME = ConfigurationFiles.WELCOME_TITLE_CONFIGURATION_FILE_NAME
        const val WELCOME_ACTIONBAR_CONFIGURATION_FILE_NAME = ConfigurationFiles.WELCOME_ACTIONBAR_CONFIGURATION_FILE_NAME
        const val SCOREBOARD_CONFIGURATION_FILE_NAME = ConfigurationFiles.SCOREBOARD_CONFIGURATION_FILE_NAME
        const val GRADIENTS_CONFIGURATION_FILE_NAME = ConfigurationFiles.GRADIENTS_CONFIGURATION_FILE_NAME
        const val ANNOUNCER_CONFIGURATION_FILE_NAME = ConfigurationFiles.ANNOUNCER_CONFIGURATION_FILE_NAME

        private val retiredAdvancedKeys = setOf("preventDuplicatePackets", "threadPoolSize", "databaseConnectionString")

        val CONFIGURATION_FILE_NAMES = ConfigurationFiles.SPLIT_CONFIGURATION_FILE_NAMES
    }

    internal val sources = ConfigurationSources()
    private val staged = mutableMapOf<String, String>()
    internal val transformationIds = transformations?.identities().orEmpty()
    internal val inputs: ConfigurationInputs
    internal val sidebarFile: String
    internal val announcementsFile: String
    internal val namedStyles: NamedStyles
    private val retiredSettings: Map<String, List<String>>
    internal val global: GlobalConfiguration?
    internal val updateTrack get() = if (advancedConfiguration.checkForUpdates) global?.general?.updateTrack ?: ReleaseTrack.STABLE else null
    internal val apiOnly get() = global?.mode == InstalledMode.API_ONLY
    internal val requestsEnabled get() = advancedConfiguration.usingConfig || apiOnly
    val advancedConfiguration: AdvancedConfiguration
    val playerListConfiguration: PlayerListConfiguration
    internal val placeholderFile: String
    val placeholderConfiguration: PlaceholderConfiguration
    internal val welcomes: WelcomeCatalog?
    val welcomeTitleConfiguration: SplitTitles
    val actionbarConfiguration: ActionbarConfiguration
    val bossBarsConfiguration: BossBarsConfiguration
    val welcomeActionbarConfiguration: SplitActionbars
    internal val loadedSidebar: ScoreboardConfiguration?
    internal val sidebarLimit: SourceException?
    val scoreboardConfiguration get() = loadedSidebar ?: throw ConfigurationLoadException(sidebarFile, checkNotNull(sidebarLimit))
    val gradientsConfiguration: GradientsConfiguration
    val announcerConfiguration: AnnouncerConfiguration
    internal val announcements: AnnouncementCatalog
    val countdownsConfiguration: CountdownConfiguration
    internal val countdownMessages: Map<String, CountdownMessages>
    internal val references = referenceValidator()
    internal val shadowSources = mutableSetOf<String>()
    internal val graphics = mutableSetOf<Pair<String, InlineObject>>()
    private val sections = mutableMapOf<String, ExtensionSettings>()
    val extensionSettings: Map<String, ExtensionSettings> get() = sections
    internal val extensionDiagnostics get() = sections.values.flatMap { it.diagnostics }
    internal val warnings: List<String>

    init {
        val initial = ConfigurationInputs(dataFolder)
        val migrator = LegacyConfigurationMigrator(resourceProvider, dataFolder)
        val migration = migrator.prepare(initial)
        if (migration != null) staged.putAll(migration.files)
        inputs = if (migration != null) ConfigurationInputs(dataFolder, staged.keys) else initial
        sidebarFile = inputs[SCOREBOARD_CONFIGURATION_FILE_NAME]
        announcementsFile = inputs[ANNOUNCER_CONFIGURATION_FILE_NAME]

        val existing = inputs.supplied.isNotEmpty() || migration != null ||
            dataFolder.resolve("animations").let { it.isDirectory() && it.listDirectoryEntries("*.txt").isNotEmpty() }
        val welcome = dataFolder.resolve(ConfigurationFiles.WELCOME_CONFIGURATION_FILE_NAME)
        val styles = dataFolder.resolve(ConfigurationFiles.STYLES_CONFIGURATION_FILE_NAME)
        val fresh = !existing && !(styles.isRegularFile() && styles.fileSize() > 0)
        val split = WELCOME_TITLE_CONFIGURATION_FILE_NAME in inputs.supplied || WELCOME_ACTIONBAR_CONFIGURATION_FILE_NAME in inputs.supplied
        val unified = fresh || welcome.name in staged || (inputs.modern && !split) || (welcome.exists() && welcome.fileSize() > 0)
        val globals = if (inputs.modern || fresh) {
            readConfiguration(ConfigurationFiles.GLOBAL_FILE_NAME, false) { GlobalSettings(settings(it)) }
        } else {
            null
        }
        global = globals?.config
        val (advanced, retired) = if (globals != null && ADVANCED_CONFIGURATION_FILE_NAME !in inputs.supplied) {
            globals.defaults to emptyList()
        } else {
            readConfiguration(ADVANCED_CONFIGURATION_FILE_NAME, existing) { file ->
                val root = settings(file)
                val retired = root.entries.keys.filter { it in retiredAdvancedKeys }
                val active = SourceValue.Mapping(root.location, root.entries - retiredAdvancedKeys)
                (globals?.advanced(active) ?: active.decodeSettings<AdvancedConfiguration>()) to retired
            }
        }
        retiredSettings = buildMap {
            if (retired.isNotEmpty()) put(ADVANCED_CONFIGURATION_FILE_NAME, retired)
            val file = inputs[ConfigurationFiles.HOOKS_CONFIGURATION_FILE_NAME]
            if (file in inputs.supplied) {
                val keys = readConfiguration(file, false) {
                    val fields = settings(it).entries
                    for ((key, value) in fields) {
                        if (key != "combatLogX") value.fail("Unknown property '$key'.")
                    }
                    fields.keys.toList()
                }
                if (keys.isNotEmpty()) put(file, keys)
            }
        }
        val selected = inputs[ConfigurationFiles.PLACEHOLDERS_FILE_NAME]
        placeholderFile = if (selected in inputs.supplied || global != null) selected else PLACEHOLDER_CONFIGURATION_FILE_NAME
        placeholderConfiguration = readConfiguration(placeholderFile, false) {
            val root = settings(it)
            if ("refreshIntervals" in root.entries && "refreshIntervalsMilliseconds" in root.entries) {
                root.entries.getValue("refreshIntervals").fail("Use either refreshIntervals or refreshIntervalsMilliseconds.")
            }
            when {
                placeholderFile == ConfigurationFiles.PLACEHOLDERS_FILE_NAME -> root.decodeSettings<ReusablePlaceholders>().resolve(global?.formatting ?: FormattingSettings())
                globals != null -> globals.placeholders(root)
                else -> root.decodeSettings<PlaceholderConfiguration>()
            }
        }
        placeholderConfiguration.sourceFile = placeholderFile
        placeholderConfiguration.transformations = transformations
        if (global?.mode == InstalledMode.STANDARD) {
            for (file in listOf(ConfigurationFiles.STYLES_CONFIGURATION_FILE_NAME, ConfigurationFiles.ICONS_CONFIGURATION_FILE_NAME)) {
                val target = dataFolder.resolve(file)
                if (!target.exists()) staged[file] = resourceProvider.readDefaultConfiguration(file)
            }
        }
        namedStyles = NamedStyles(dataFolder, advanced) { if (it.name in staged || it.exists()) settings(document(it)) else null }
        advancedConfiguration = advanced.copy(fontFallbacks = namedStyles.fallbacks)
        val legacy = advancedConfiguration.textFormat == TextFormat.LEGACY
        val mode = TextMode.valueOf(advancedConfiguration.textFormat.name)
        gradientsConfiguration = readConfiguration(GRADIENTS_CONFIGURATION_FILE_NAME)
        defaults.glacierAvailable = gradientsConfiguration.findGradient("glacier") != null
        playerListConfiguration = readConfiguration(PLAYER_LIST_CONFIGURATION_FILE_NAME, legacy) { file ->
            PlayerListConfiguration(PlayerListSource(readSource(file)).resolve(mode, inheritWorlds = global != null))
        }
        actionbarConfiguration = readConfiguration(ConfigurationFiles.ACTIONBAR_CONFIGURATION_FILE_NAME, legacy) { file ->
            ActionbarConfiguration(ActionbarSource(readSource(file)).resolve(mode))
        }
        countdownsConfiguration = readConfiguration(ConfigurationFiles.COUNTDOWNS_CONFIGURATION_FILE_NAME, false) { file ->
            CountdownConfiguration(CountdownSource(readSource(file)))
        }
        bossBarsConfiguration = readConfiguration(ConfigurationFiles.BOSS_BARS_CONFIGURATION_FILE_NAME, legacy) { file ->
            BossBarsConfiguration(
                BossBarSource(readSource(file)),
                countdownsConfiguration.design,
                modern = global != null,
                automaticDisplays = advancedConfiguration.usingConfig,
            )
        }
        val library = MessageLibrary(actionbarConfiguration.design, bossBarsConfiguration.design, countdownsConfiguration.design)
        val adapter = MessageAdapter(bossBarsConfiguration, actionbarConfiguration)
        if (unified) {
            welcomes = readConfiguration(welcome.name, false) {
                WelcomeCatalog(WelcomeSource(readSource(it)).resolve(library), bossBarsConfiguration, adapter)
            }
            // Keep the non-null split configuration API and listeners inert without writing any files.
            val disabled = "enabled: false\nfirstJoin: {enabled: false}\nworlds: {}"
            val inactive = SplitWelcomeSource(YamlReader.read(welcome.name, disabled))
            welcomeTitleConfiguration = SplitTitles(inactive.titles())
            welcomeActionbarConfiguration = SplitActionbars(inactive.actionbars())
        } else {
            welcomes = null
            welcomeTitleConfiguration = readConfiguration(WELCOME_TITLE_CONFIGURATION_FILE_NAME, legacy) {
                SplitTitles(SplitWelcomeSource(readSource(it)).titles())
            }
            welcomeActionbarConfiguration = readConfiguration(WELCOME_ACTIONBAR_CONFIGURATION_FILE_NAME, false) {
                SplitActionbars(SplitWelcomeSource(readSource(it)).actionbars())
            }
        }
        // Keep reporting unrelated problems alongside legacy overflows. Never activate an invalid layout.
        var limit: SourceException? = null
        loadedSidebar = readConfiguration(sidebarFile, legacy) { file ->
            try {
                ScoreboardConfiguration(readSidebar(file), advancedConfiguration.textFormat, namedStyles)
            } catch (failure: SourceException) {
                if (failure.diagnostic.code != "sidebar.limit" || !failure.location.path.endsWith("content") || !advancedConfiguration.usingConfig) throw failure
                limit = failure
                null
            }
        }
        sidebarLimit = limit
        announcerConfiguration = readConfiguration(announcementsFile, legacy) {
            AnnouncerConfiguration(AnnouncementSource(readSource(it)).resolve(library))
        }
        announcements = try {
            AnnouncementCatalog(announcerConfiguration.design, adapter, announcementsFile)
        } catch (error: Exception) {
            throw ConfigurationLoadException(announcementsFile, error)
        }
        countdownMessages = try {
            countdownsConfiguration.resolveMessages(announcements)
        } catch (error: Exception) {
            throw ConfigurationLoadException(ConfigurationFiles.COUNTDOWNS_CONFIGURATION_FILE_NAME, error)
        }
        for (display in allBossBarDisplays) {
            val id = display.progress.countdown ?: continue
            if (id !in countdownsConfiguration.definitions) {
                throw ConfigurationException("${inputs[display.file]}: ${display.path}.progress.countdown: unknown Countdown '$id'")
            }
        }
        warnings = buildList {
            legacyScriptWarning(dataFolder)?.let(::add)
            if (migration != null) addAll(migration.warnings)
            addAll(defaults.notices)
            addAll(formattingWarnings(dataFolder))
            addAll(announcements.warnings)
            if (welcomes != null) {
                addAll(welcomes.warnings)
                for (file in listOf(WELCOME_TITLE_CONFIGURATION_FILE_NAME, WELCOME_ACTIONBAR_CONFIGURATION_FILE_NAME)) {
                    if (dataFolder.resolve(file).exists()) add("welcome.yml: Ignoring $file while the unified Welcome is present.")
                }
            }
            if (advancedConfiguration.usingConfig && !bossBarsConfiguration.acceptsRequests && announcerConfiguration.enabled &&
                announcements.schedules.values.any { schedule -> schedule.enabled && schedule.messages.any { it.message.bossBar != null } }
            ) {
                add("$announcementsFile: Scheduled Boss bars are skipped. Set enabled: true in boss-bars.yml to show them.")
            }
        }
        // Decode the entire candidate, including protected files, before the first installation write.
        if (limit == null) {
            if (migration != null) {
                migrator.commit(migration)
                staged.keys.removeAll(migration.files.keys)
            }
            for ((file, text) in staged) {
                val target = dataFolder.resolve(file)
                try {
                    if (target.exists()) {
                        require(target.isEmptyConfiguration()) { "File changed during validation. Retry installation." }
                        target.replaceValidated(target.readText(), text)
                    } else {
                        target.writeText(text, options = arrayOf(CREATE_NEW))
                    }
                } catch (failure: Exception) {
                    throw ConfigurationLoadException(file, failure)
                }
            }
        }
        staged.clear()
    }

    internal fun retiredWarnings(warned: MutableSet<String> = mutableSetOf()): List<String> = buildList {
        for ((file, keys) in retiredSettings) {
            val present = keys.filter(warned::add)
            if (present.isNotEmpty()) add("Ignoring retired settings in $file. You can remove ${present.joinToString()}.")
        }
    }

    internal val allBossBarDisplays get() = buildList {
        if (apiOnly) {
            bossBarsConfiguration.allDisplays.filterTo(this) { it.bar.type != BossBarType.PERSISTENT }
        } else {
            addAll(bossBarsConfiguration.allDisplays)
            addAll(welcomes?.bossBars.orEmpty())
        }
        fun collect(entry: AnnouncementEntry) {
            entry.message.bossBar?.let { add(it.displays.base) }
        }
        announcements.messages.values.forEach(::collect)
        for (schedule in announcements.schedules.values) {
            schedule.defaultBossBar?.let { add(it.displays.base) }
            schedule.messages.forEach(::collect)
        }
        for (messages in countdownMessages.values) {
            messages.milestones.values.forEach(::collect)
            messages.onComplete?.let(::collect)
            messages.onCancel?.let(::collect)
        }
    }.distinctBy { it.path }

    internal fun referenceValidator() = DesignValidator(engine)

    private fun ensureDataFolderExists() {
        if (!dataFolder.exists()) {
            dataFolder.createDirectories()
        }
    }

    private inline fun <reified T> readConfiguration(path: String, legacy: Boolean = false): T = readConfiguration(path, legacy) { file ->
        settings(file).decodeSettings<T>()
    }

    private fun readSidebar(file: Document): SidebarSource {
        val source = readSource(file)
        val fields = source.mapping()
        if (global == null || "rows" in fields || "content" in fields) return SidebarSource(source)

        // Partial modern files use the shipped rows without importing example worlds or overriding explicit switches.
        val format = fields["textFormat"]?.text() ?: advancedConfiguration.textFormat.name.lowercase()
        val defaults = bundledConfiguration(SCOREBOARD_CONFIGURATION_FILE_NAME, legacy = format == "legacy")
        val rows = YamlReader.read(SCOREBOARD_CONFIGURATION_FILE_NAME, defaults).mapping().getValue("rows")
        return SidebarSource(SourceValue.Mapping(source.location, fields + ("rows" to rows)))
    }

    private class Document(val name: String, val text: String)

    private fun document(file: Path) = Document(file.name, sources.read(file, staged[file.name] ?: file.readText()))

    // Keep requests available without silently installing example messages, bars or schedules.
    private fun absentDocument(path: String) = Document(
        path,
        when (path) {
            GRADIENTS_CONFIGURATION_FILE_NAME -> resourceProvider.readDefaultConfiguration(path)
            SCOREBOARD_CONFIGURATION_FILE_NAME -> "enabled: false\nrows: []"
            PLAYER_LIST_CONFIGURATION_FILE_NAME, ConfigurationFiles.WELCOME_CONFIGURATION_FILE_NAME -> "enabled: false"
            else -> "{}"
        },
    )

    private fun readSource(file: Document) = YamlReader.read(file.name, file.text).also { readExtensions(file.name, it) }

    private fun readExtensions(name: String, source: SourceValue) {
        if ("extensions" in source.mapping()) sections[name] = ExtensionSettings(source, engine)
    }

    private fun settings(file: Document): SourceValue.Mapping {
        val root = readSettingsYaml(file.name, file.text)
        if ("extensions" !in root.entries) return root
        readExtensions(file.name, root)
        return SourceValue.Mapping(root.location, root.entries - "extensions")
    }

    private fun bundledConfiguration(path: String, legacy: Boolean): String {
        val source = resourceProvider.readDefaultConfiguration(path, legacy)
        if (legacy && path == SCOREBOARD_CONFIGURATION_FILE_NAME && gradientsConfiguration.findGradient("sunset") == null) {
            return source.replace("\${cycle:sunset}", "&7")
        }
        return source
    }

    private fun stageDefault(path: String, file: Path, legacy: Boolean) {
        if (path !in staged && path !in inputs.supplied && (!file.exists() || file.isEmptyConfiguration())) {
            val original = if (file.exists()) file.readText() else ""
            val source = bundledConfiguration(path, legacy)
            val text = if (legacy) source else defaults.adapt(path, source)
            staged[path] = if (original.isEmpty()) text else "$original\n$text"
        }
    }

    private inline fun <T> readConfiguration(path: String, legacy: Boolean, decode: (Document) -> T): T {
        try {
            ensureDataFolderExists()

            val configurationFile = dataFolder.resolve(path)

            if (path != ConfigurationFiles.GLOBAL_FILE_NAME && apiOnly && path !in inputs.supplied &&
                (!configurationFile.exists() || configurationFile.isEmptyConfiguration())
            ) {
                return decode(absentDocument(path))
            }

            stageDefault(path, configurationFile, legacy)
            return decode(document(configurationFile))
        } catch (exception: ConfigurationException) {
            throw exception
        } catch (exception: Exception) {
            throw ConfigurationLoadException(path, exception)
        }
    }
}

internal fun legacyScriptWarning(dataFolder: Path): String? {
    val scripts = dataFolder.resolve(ConfigurationFiles.SCRIPTS_DIRECTORY_NAME)
    if (!scripts.isDirectory()) return null
    val present = Files.walk(scripts).use { paths -> paths.anyMatch { Files.isRegularFile(it) } }
    if (!present) return null
    return "Legacy files in scripts/ are ignored and never executed. Replace script calls with supported animations."
}
