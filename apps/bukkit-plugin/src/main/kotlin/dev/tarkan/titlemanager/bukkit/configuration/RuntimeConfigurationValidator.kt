package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.diagnostics.DiagnosticsStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilityStatus
import dev.tarkan.titlemanager.bukkit.integration.externalTokens
import dev.tarkan.titlemanager.bukkit.plugin.ComputedAlias
import dev.tarkan.titlemanager.bukkit.plugin.CountdownPlaceholder
import dev.tarkan.titlemanager.bukkit.plugin.PlaceholderPipeline
import dev.tarkan.titlemanager.bukkit.plugin.compilePipeline
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.RuntimeCapabilities
import dev.tarkan.titlemanager.bukkit.plugin.variablePlaceholders
import dev.tarkan.titlemanager.engine.placeholder.Literal
import dev.tarkan.titlemanager.engine.placeholder.Variable
import dev.tarkan.titlemanager.minecraft.authoring.Diagnostic
import dev.tarkan.titlemanager.minecraft.authoring.Severity
import dev.tarkan.titlemanager.minecraft.authoring.SourceLocation
import dev.tarkan.titlemanager.minecraft.authoring.SourceValue
import dev.tarkan.titlemanager.minecraft.authoring.SplitActionbar
import dev.tarkan.titlemanager.minecraft.authoring.SplitTitle
import dev.tarkan.titlemanager.minecraft.authoring.Stage
import dev.tarkan.titlemanager.minecraft.authoring.requirement
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarDefinition
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import dev.tarkan.titlemanager.parser.IntermediaryParsedAnimationLine
import dev.tarkan.titlemanager.time.Timing

internal data class ConfiguredText(
    val file: String,
    val setting: String,
    val value: String,
    val usage: Usage = Usage.DISPLAY,
    val location: SourceLocation? = null,
) {
    fun source() = SourceValue.Scalar(location ?: SourceLocation(file, setting, null, null), value)

    enum class Usage { DISPLAY, CHAT, CLICK_VALUE }
}

internal const val MAX_SCOREBOARD_LINES = SidebarDefinition.MAX_ROWS

class RuntimeConfigurationValidator(
    private val vaultEconomyAvailable: Boolean? = false,
    private val vaultPermissionGroupsAvailable: Boolean? = false,
) {
    private companion object {
        private val VAULT_ECONOMY_PLACEHOLDERS = setOf("balance", "money")
        private val VAULT_PERMISSION_PLACEHOLDERS = setOf("group", "group-name")
        private val BUNGEE_CORD_PLACEHOLDERS = setOf("bungeecord-online", "bungeecord-online-players", "server", "server-name")
    }

    // One validator per load. Include aliases, fallbacks and reachable animation frames.
    internal var requestsPlaceholderApi = false
        private set
    internal var requestsVault = false
        private set

    fun validate(configurationManager: ConfigurationManager, runtimeCapabilities: RuntimeCapabilities?) {
        val platform = inspect(configurationManager) { name ->
            runtimeCapabilities?.let {
                it.status(name) ?: DiagnosticsStatus(name, RuntimeCapabilityStatus.UNAVAILABLE, "missing")
            }
        }
        val values = configuredTextValues(configurationManager)
        val errors = (platform + inspectPlaceholders(configurationManager, values.map { it.source() }))
            .filter { it.severity == Severity.ERROR }.map { it.message }
        if (errors.isNotEmpty()) {
            throw ConfigurationException(
                "Runtime capabilities do not support enabled configuration:\n${errors.joinToString("\n")}",
            )
        }
    }

    internal fun inspect(
        configurationManager: ConfigurationManager,
        capabilityStatus: (String) -> DiagnosticsStatus?,
    ): List<Diagnostic> = buildList {
        if (!configurationManager.advancedConfiguration.usingConfig) return@buildList

        fun requireCapability(capability: String, enabled: Boolean, file: String, featureName: String) {
            if (!enabled) return
            val status = capabilityStatus(capability)
            val message = "$file: $featureName requires capability '$capability'"
            val support = when {
                status == null -> Support(SupportLevel.UNKNOWN, "$message. Check /tm diagnostics on the server.")
                status.status != RuntimeCapabilityStatus.AVAILABLE -> Support(SupportLevel.UNAVAILABLE, "$message, but it is ${status.status} (${status.detail}).")
                else -> return
            }
            requirement(Stage.PLATFORM, "minecraft:$capability", support, SourceLocation(file, featureName, null, null))?.let { add(it) }
        }

        requireCapability(
            RuntimeCapability.TITLES,
            isWelcomeTitleConfigured(configurationManager.welcomeTitleConfiguration),
            "welcome-title.yml",
            "Configuration for welcome titles",
        )
        requireCapability(
            RuntimeCapability.ACTIONBAR,
            isWelcomeActionbarConfigured(configurationManager.welcomeActionbarConfiguration),
            "welcome-actionbar.yml",
            "Configuration for welcome actionbars",
        )
        val welcomes = configurationManager.welcomes?.enabledMessages.orEmpty()
        requireCapability(RuntimeCapability.TITLES, welcomes.any { it.title != null || it.subtitle != null }, "welcome.yml", "Configuration for welcome titles")
        requireCapability(RuntimeCapability.ACTIONBAR, welcomes.any { it.actionbar != null }, "welcome.yml", "Configuration for welcome actionbars")
        val actionbar = configurationManager.actionbarConfiguration
        requireCapability(
            RuntimeCapability.ACTIONBAR,
            actionbar.background != null || actionbar.worldBackgrounds.values.any { it != null },
            "actionbar.yml",
            "Background Actionbar",
        )
        requireCapability(RuntimeCapability.ACTIONBAR, actionbar.messages.isNotEmpty(), "actionbar.yml", "Named Actionbar messages")
        requireCapability(
            RuntimeCapability.PLAYER_LIST,
            isPlayerListConfigured(configurationManager.playerListConfiguration),
            "player-list.yml",
            "Configuration for player-list headers and footers",
        )
        requireCapability(
            RuntimeCapability.SIDEBAR,
            configurationManager.loadedSidebar?.let(::isScoreboardConfigured) == true,
            configurationManager.sidebarFile,
            "Configuration for scoreboards",
        )
        checkScheduledDisplays(configurationManager, ::requireCapability)
        configurationManager.sidebarLimit?.let { failure ->
            val diagnostic = failure.diagnostic
            add(Diagnostic(diagnostic.code, diagnostic.stage, diagnostic.severity, failure.location, diagnostic.context, failure.message.orEmpty(), null))
        }
    }

    private fun checkScheduledDisplays(configurationManager: ConfigurationManager, requireCapability: (String, Boolean, String, String) -> Unit) {
        requireCapability(
            RuntimeCapability.TITLES,
            isAnnouncerTitleConfigured(configurationManager.announcerConfiguration) ||
                (
                    configurationManager.announcerConfiguration.enabled && configurationManager.announcements.schedules.values.any { schedule ->
                        schedule.enabled && schedule.messages.any { it.message.title != null || it.message.subtitle != null }
                    }
                    ),
            configurationManager.announcementsFile,
            "Configuration for announcer titles",
        )
        requireCapability(
            RuntimeCapability.ACTIONBAR,
            isAnnouncerActionbarConfigured(configurationManager.announcerConfiguration) ||
                (
                    configurationManager.announcerConfiguration.enabled && configurationManager.announcements.schedules.values.any { schedule ->
                        schedule.enabled && schedule.messages.any { it.message.actionbar != null }
                    }
                    ),
            configurationManager.announcementsFile,
            "Configuration for announcer actionbars",
        )

        for ((id, countdown) in configurationManager.countdownMessages) {
            val entries = countdown.milestones.values + listOfNotNull(countdown.onComplete, countdown.onCancel)
            val source = "countdowns.$id"
            requireCapability(RuntimeCapability.TITLES, entries.any { it.message.title != null || it.message.subtitle != null }, "countdowns.yml", source)
            requireCapability(RuntimeCapability.ACTIONBAR, entries.any { it.message.actionbar != null }, "countdowns.yml", source)
        }
    }

    internal fun inspectPlaceholders(
        configurationManager: ConfigurationManager,
        values: List<SourceValue.Scalar>,
    ): List<Diagnostic> = buildList {
        if (values.isEmpty()) return@buildList
        val variables = variablePlaceholders(configurationManager)
        val labels = labels(configurationManager)
        for (value in values) {
            val file = value.location.name
            val label = labels[value.location] ?: value.location.path
            val usage = PlaceholderUsage(configurationManager, value.location, label, this)
            for (node in IntermediaryParsedAnimationLine(Timing.default, value.value).parse()) {
                if (node is Literal) {
                    for (token in externalTokens.findAll(node.text)) usage.papi(token.value)
                }
                if (node !is Variable) continue
                try {
                    val pipeline = variables.compilePipeline(node, configurationManager.placeholderConfiguration)
                    if (pipeline != null) usage.inspect(pipeline, node.id.substringBefore('|').lowercase())
                } catch (failure: IllegalArgumentException) {
                    add(Diagnostic("placeholder.invalid", Stage.SEMANTIC, Severity.ERROR, value.location, node.id, "$file: $label: ${failure.message}", null))
                }
            }
            for (name in usage.names) usage.checkProvider(name)
        }
    }

    private fun labels(configurationManager: ConfigurationManager) = buildMap {
        for (field in configurationManager.loadedSidebar?.text.orEmpty()) put(field.location, field.setting)
        for (field in configurationManager.playerListConfiguration.design.activeFields) put(field.location, "player-list ${field.location.path}")
        val bars = configurationManager.actionbarConfiguration.design
        if (!bars.main.enabled) {
            val worlds = bars.worlds.filterValues { it.enabled && it.text == bars.main.text }
            if (worlds.isNotEmpty()) put(bars.main.text.location, "text inherited by ${worlds.keys.joinToString()}")
        }
    }

    private inner class PlaceholderUsage(
        private val configurationManager: ConfigurationManager,
        private val location: SourceLocation,
        private val label: String,
        private val findings: MutableList<Diagnostic>,
    ) {
        private val file = location.name
        val names = mutableSetOf<String>()
        private val visited = mutableSetOf<Pair<ComputedAlias, Boolean>>()

        private val requests = mutableSetOf<String>()

        fun papi(token: String) {
            if (!requests.add(token)) return
            requestsPlaceholderApi = true
            val key = explicitRequest(token)
            provider("placeholderapi", "$file: Configured $label uses '$key'. Verify PlaceholderAPI and its expansion on the server.")
        }

        private fun provider(key: String, message: String, level: SupportLevel = SupportLevel.UNKNOWN) {
            requirement(Stage.LIVE, key, Support(level, message), location)?.let { findings.add(it) }
        }

        fun inspect(pipeline: PlaceholderPipeline, name: String, hasDefault: Boolean = false) {
            val optional = hasDefault || pipeline.fallback != null
            val alias = pipeline.variable as? ComputedAlias
            if (alias != null) {
                // A surrounding default applies to a single value. Templates handle each part separately.
                val inherited = optional && alias.singleExpression != null
                if (!visited.add(alias to inherited)) return
                for (reference in alias.references) inspect(reference, reference.variable.id, inherited)
                return
            }
            val timer = pipeline.variable as? CountdownPlaceholder
            if (timer != null && timer.name !in configurationManager.countdownsConfiguration.definitions) {
                provider("countdown", "$file: $label uses Countdown '${timer.name}' without a definition in countdowns.yml. Check the name or start it ad hoc.")
            }
            if (name in VAULT_ECONOMY_PLACEHOLDERS || name in VAULT_PERMISSION_PLACEHOLDERS) requestsVault = true
            pipeline.externalRequest?.let { papi("%$it%") }
            if (!optional) names += name
        }

        fun checkProvider(name: String) {
            val (key, available, requirement) = when (name) {
                in VAULT_ECONOMY_PLACEHOLDERS -> Triple("vault-economy", vaultEconomyAvailable, "a Vault economy provider")

                in VAULT_PERMISSION_PLACEHOLDERS -> Triple("vault-groups", vaultPermissionGroupsAvailable, "a Vault permission provider with group support")

                in BUNGEE_CORD_PLACEHOLDERS -> if (configurationManager.advancedConfiguration.usingBungeeCord) {
                    Triple("bungeecord", null, "a working BungeeCord connection")
                } else {
                    val option = if (configurationManager.global == null) "usingBungeeCord in advanced.yml" else "integrations.bungeeCord in config.yml"
                    Triple("bungeecord", false, option)
                }

                else -> return
            }
            when (available) {
                null -> provider(key, "$file: Configured $label uses '%{$name}'. Verify $requirement.")

                false -> {
                    val help = if (key == "bungeecord") {
                        "Remove or replace it if unavailable."
                    } else {
                        "Enable the provider or supply a default such as '%{$name|default:Unknown}'."
                    }
                    provider(key, "$file: Configured $label uses unsupported legacy placeholder '%{$name}'. It requires $requirement. $help", SupportLevel.UNAVAILABLE)
                }

                true -> Unit
            }
        }
    }

    internal fun configuredTextValues(configurationManager: ConfigurationManager): List<ConfiguredText> {
        if (!configurationManager.requestsEnabled) return emptyList()
        val values = mutableListOf<ConfiguredText>()
        val actionbars = configurationManager.actionbarConfiguration.design
        val actions = if (configurationManager.apiOnly) actionbars.messages.values.map { it.text } else actionbars.activeFields
        if (!configurationManager.apiOnly) values += welcomeFields(configurationManager)
        for (field in actions) {
            values += ConfiguredText(field.location.name, field.location.path, field.value, location = field.location)
        }

        values += bossBarFields(configurationManager)
        if (!configurationManager.apiOnly) {
            for (field in configurationManager.playerListConfiguration.design.activeFields) {
                values += ConfiguredText(field.location.name, "player-list ${field.location.path}", field.value, location = field.location)
            }
            values += configurationManager.loadedSidebar?.text.orEmpty()
        }

        values += announcementFields(configurationManager)

        return values.map { text ->
            val file = configurationManager.inputs[text.file]
            if (file == text.file) text else text.copy(file = file)
        }
    }

    private fun bossBarFields(configurationManager: ConfigurationManager) = configurationManager.bossBarsConfiguration.design.activeFields.map { field ->
        ConfiguredText(field.location.name, field.location.path, field.value, location = field.location)
    }

    private fun welcomeFields(configurationManager: ConfigurationManager) = buildList<ConfiguredText> {
        fun addWelcomeTitle(label: String, configuration: SplitTitle) {
            if (configuration.enabled) {
                this += ConfiguredText(ConfigurationFiles.WELCOME_TITLE_CONFIGURATION_FILE_NAME, "$label title", configuration.title)
                this += ConfiguredText(ConfigurationFiles.WELCOME_TITLE_CONFIGURATION_FILE_NAME, "$label subtitle", configuration.subtitle)
            }
        }

        fun addWelcomeActionbar(label: String, configuration: SplitActionbar) {
            if (configuration.enabled) {
                this += ConfiguredText(ConfigurationFiles.WELCOME_ACTIONBAR_CONFIGURATION_FILE_NAME, "$label title", configuration.title)
            }
        }

        this += configurationManager.welcomes?.text.orEmpty()
        val welcomeTitle = configurationManager.welcomeTitleConfiguration
        addWelcomeTitle("welcome-title", welcomeTitle.main)
        addWelcomeTitle("welcome-title firstJoin", welcomeTitle.firstJoin)
        welcomeTitle.worlds.forEach { (world, worldConfiguration) ->
            addWelcomeTitle("welcome-title world '$world'", worldConfiguration)
        }

        val welcomeActionbar = configurationManager.welcomeActionbarConfiguration
        addWelcomeActionbar("welcome-actionbar", welcomeActionbar.main)
        addWelcomeActionbar("welcome-actionbar firstJoin", welcomeActionbar.firstJoin)
        welcomeActionbar.worlds.forEach { (world, worldConfiguration) ->
            addWelcomeActionbar("welcome-actionbar world '$world'", worldConfiguration)
        }
    }

    private fun announcementFields(configurationManager: ConfigurationManager) = buildList<ConfiguredText> {
        val catalog = configurationManager.announcements
        catalog.messages.values.forEach { this += it.text }
        catalog.schedules.values.forEach { schedule ->
            this += schedule.defaultText
            schedule.messages.forEach { this += it.text }
        }
        configurationManager.countdownMessages.values.forEach { countdown ->
            countdown.milestones.values.forEach { this += it.text }
            countdown.onComplete?.let { this += it.text }
            countdown.onCancel?.let { this += it.text }
        }

        val announcer = configurationManager.announcerConfiguration
        if (!configurationManager.apiOnly && announcer.enabled) {
            announcer.announcements.forEach { (name, announcement) ->
                announcement.titles.forEachIndexed { index, title ->
                    this += ConfiguredText(ConfigurationFiles.ANNOUNCER_CONFIGURATION_FILE_NAME, "announcer '$name' title ${index + 1}", title)
                }
                announcement.actionbar.forEachIndexed { index, actionbar ->
                    this += ConfiguredText(ConfigurationFiles.ANNOUNCER_CONFIGURATION_FILE_NAME, "announcer '$name' actionbar ${index + 1}", actionbar)
                }
            }
        }
    }

    internal fun isWelcomeConfigured(settings: ConfigurationManager): Boolean {
        settings.welcomes?.let { return it.enabledMessages.isNotEmpty() }
        return isWelcomeTitleConfigured(settings.welcomeTitleConfiguration) || isWelcomeActionbarConfigured(settings.welcomeActionbarConfiguration)
    }

    private fun isWelcomeTitleConfigured(configuration: SplitTitles): Boolean = configuration.enabled || configuration.firstJoin.enabled || configuration.worlds.values.any { it.enabled }

    private fun isWelcomeActionbarConfigured(configuration: SplitActionbars): Boolean = configuration.enabled || configuration.firstJoin.enabled || configuration.worlds.values.any { it.enabled }

    private fun isPlayerListConfigured(configuration: PlayerListConfiguration): Boolean = configuration.enabled || configuration.worlds.values.any { it.enabled }

    private fun isScoreboardConfigured(configuration: ScoreboardConfiguration): Boolean = configuration.enabled || configuration.worlds.values.any { it.enabled }

    private fun isAnnouncerTitleConfigured(configuration: AnnouncerConfiguration): Boolean = configuration.enabled && configuration.announcements.values.any { it.titles.isNotEmpty() }

    private fun isAnnouncerActionbarConfigured(configuration: AnnouncerConfiguration): Boolean = configuration.enabled && configuration.announcements.values.any { it.actionbar.isNotEmpty() }
}
