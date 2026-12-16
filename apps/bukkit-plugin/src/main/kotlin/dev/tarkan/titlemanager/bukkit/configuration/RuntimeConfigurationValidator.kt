package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.diagnostics.DiagnosticsStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilities
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilityStatus

class RuntimeConfigurationValidator(
    private val vaultEconomyAvailable: Boolean? = false,
    private val vaultPermissionGroupsAvailable: Boolean? = false
) {
    private companion object {
        private val VARIABLE_PLACEHOLDER_REGEX = """%\{([^}:]+)(?::((?:[^}\\]|\\.)*))?\}""".toRegex()
        private val VAULT_ECONOMY_PLACEHOLDERS = setOf("balance", "money")
        private val VAULT_PERMISSION_PLACEHOLDERS = setOf("group", "group-name")
        private val BUNGEE_CORD_PLACEHOLDERS = setOf("bungeecord-online", "bungeecord-online-players", "server", "server-name")
        private const val MAX_SCOREBOARD_LINES = 15
    }

    fun validate(configurationManager: ConfigurationManager, runtimeCapabilities: RuntimeCapabilities?) {
        val errors = inspect(configurationManager) { name ->
            runtimeCapabilities?.let {
                it.status(name) ?: DiagnosticsStatus(name, RuntimeCapabilityStatus.UNAVAILABLE, "missing")
            }
        }
        if (errors.isNotEmpty()) {
            throw ConfigurationException(
                "Runtime capabilities do not support enabled configuration:\n${errors.joinToString("\n")}"
            )
        }
    }

    internal fun inspect(
        configurationManager: ConfigurationManager,
        onUnchecked: (String) -> Unit = {},
        capabilityStatus: (String) -> DiagnosticsStatus?
    ): List<String> = buildList {
        if (!configurationManager.advancedConfiguration.usingConfig) return@buildList

        fun requireCapability(capability: String, enabled: Boolean, featureName: String) {
            if (!enabled) return
            val status = capabilityStatus(capability)
            val requirement = "$featureName requires capability '$capability'"
            when {
                status == null -> onUnchecked("$requirement. Check /tm diagnostics on the server.")
                status.status != RuntimeCapabilityStatus.AVAILABLE -> add("$requirement, but it is ${status.status} (${status.detail}).")
            }
        }

        requireCapability(
            RuntimeCapability.TITLES,
            isWelcomeTitleConfigured(configurationManager.welcomeTitleConfiguration),
            "welcome-title.yml: Configuration for welcome titles"
        )
        requireCapability(
            RuntimeCapability.ACTIONBAR,
            isWelcomeActionbarConfigured(configurationManager.welcomeActionbarConfiguration),
            "welcome-actionbar.yml: Configuration for welcome actionbars"
        )
        requireCapability(
            RuntimeCapability.PLAYER_LIST,
            isPlayerListConfigured(configurationManager.playerListConfiguration),
            "player-list.yml: Configuration for player-list headers and footers"
        )
        requireCapability(
            RuntimeCapability.SIDEBAR,
            isScoreboardConfigured(configurationManager.scoreboardConfiguration),
            "scoreboard.yml: Configuration for scoreboards"
        )
        requireCapability(
            RuntimeCapability.TITLES,
            isAnnouncerTitleConfigured(configurationManager.announcerConfiguration),
            "announcer.yml: Configuration for announcer titles"
        )
        requireCapability(
            RuntimeCapability.ACTIONBAR,
            isAnnouncerActionbarConfigured(configurationManager.announcerConfiguration),
            "announcer.yml: Configuration for announcer actionbars"
        )

        checkPlaceholders(configurationManager, onUnchecked)
        addScoreboardLineLimitErrors(configurationManager)
    }

    private fun MutableList<String>.checkPlaceholders(
        configurationManager: ConfigurationManager,
        onUnchecked: (String) -> Unit
    ) {
        for ((label, text) in configuredTextValues(configurationManager)) {
            val file = label.substringBefore(' ') + ".yml"
            val names = VARIABLE_PLACEHOLDER_REGEX.findAll(text).map { it.groupValues[1].lowercase() }.distinct()
            for (name in names) {
                val (available, requirement) = when (name) {
                    in VAULT_ECONOMY_PLACEHOLDERS -> vaultEconomyAvailable to "a Vault economy provider"
                    in VAULT_PERMISSION_PLACEHOLDERS -> vaultPermissionGroupsAvailable to "a Vault permission provider with group support"
                    in BUNGEE_CORD_PLACEHOLDERS -> if (configurationManager.advancedConfiguration.usingBungeeCord) {
                        null to "a working BungeeCord connection"
                    } else {
                        false to "usingBungeeCord in advanced.yml"
                    }
                    else -> continue
                }
                when (available) {
                    null -> onUnchecked("$file: Configured $label uses '%{$name}'. Verify $requirement.")
                    false -> add("$file: Configured $label uses unsupported legacy placeholder '%{$name}'. It requires $requirement. Remove or replace it if unavailable.")
                    true -> Unit
                }
            }
        }
    }

    internal fun configuredTextValues(configurationManager: ConfigurationManager): List<Pair<String, String>> {
        val values = mutableListOf<Pair<String, String>>()

        fun addWelcomeTitle(label: String, configuration: WelcomeTitleConfigurationPart) {
            if (configuration.enabled) {
                values += "$label title" to configuration.title
                values += "$label subtitle" to configuration.subtitle
            }
        }

        fun addWelcomeActionbar(label: String, configuration: WelcomeActionbarConfigurationPart) {
            if (configuration.enabled) {
                values += "$label title" to configuration.title
            }
        }

        fun addPlayerList(label: String, configuration: PlayerListConfigurationPart) {
            if (configuration.enabled) {
                values += "$label header" to configuration.header
                values += "$label footer" to configuration.footer
            }
        }

        fun addScoreboard(label: String, configuration: ScoreboardConfigurationPart) {
            if (configuration.enabled) {
                values += "$label title" to configuration.title
                configuration.content.lines().forEachIndexed { index, line -> values += "$label content row ${index + 1}" to line }
            }
        }

        val welcomeTitle = configurationManager.welcomeTitleConfiguration
        addWelcomeTitle("welcome-title", welcomeTitle)
        addWelcomeTitle("welcome-title firstJoin", welcomeTitle.firstJoin)
        welcomeTitle.worlds.forEach { (world, worldConfiguration) ->
            addWelcomeTitle("welcome-title world '$world'", worldConfiguration)
        }

        val welcomeActionbar = configurationManager.welcomeActionbarConfiguration
        addWelcomeActionbar("welcome-actionbar", welcomeActionbar)
        addWelcomeActionbar("welcome-actionbar firstJoin", welcomeActionbar.firstJoin)
        welcomeActionbar.worlds.forEach { (world, worldConfiguration) ->
            addWelcomeActionbar("welcome-actionbar world '$world'", worldConfiguration)
        }

        val playerList = configurationManager.playerListConfiguration
        addPlayerList("player-list", playerList)
        playerList.worlds.forEach { (world, worldConfiguration) ->
            addPlayerList("player-list world '$world'", worldConfiguration)
        }

        val scoreboard = configurationManager.scoreboardConfiguration
        addScoreboard("scoreboard", scoreboard)
        scoreboard.worlds.forEach { (world, worldConfiguration) ->
            addScoreboard("scoreboard world '$world'", worldConfiguration)
        }

        val announcer = configurationManager.announcerConfiguration
        if (announcer.enabled) {
            announcer.announcements.forEach { (name, announcement) ->
                announcement.titles.forEachIndexed { index, title ->
                    values += "announcer '$name' title ${index + 1}" to title
                }
                announcement.actionbar.forEachIndexed { index, actionbar ->
                    values += "announcer '$name' actionbar ${index + 1}" to actionbar
                }
            }
        }

        return values
    }

    private fun MutableList<String>.addScoreboardLineLimitErrors(configurationManager: ConfigurationManager) {
        fun addScoreboard(label: String, configuration: ScoreboardConfigurationPart) {
            if (!configuration.enabled) {
                return
            }

            val lines = configuration.content.lines().size
            if (lines > MAX_SCOREBOARD_LINES) {
                add("scoreboard.yml: Configured $label has $lines lines, but Bukkit sidebars support at most $MAX_SCOREBOARD_LINES lines.")
            }
        }

        val scoreboard = configurationManager.scoreboardConfiguration
        addScoreboard("scoreboard", scoreboard)
        scoreboard.worlds.forEach { (world, worldConfiguration) ->
            addScoreboard("scoreboard world '$world'", worldConfiguration)
        }
    }

    private fun isWelcomeTitleConfigured(configuration: WelcomeTitleConfiguration): Boolean {
        return configuration.enabled || configuration.firstJoin.enabled || configuration.worlds.values.any { it.enabled }
    }

    private fun isWelcomeActionbarConfigured(configuration: WelcomeActionbarConfiguration): Boolean {
        return configuration.enabled || configuration.firstJoin.enabled || configuration.worlds.values.any { it.enabled }
    }

    private fun isPlayerListConfigured(configuration: PlayerListConfiguration): Boolean {
        return configuration.enabled || configuration.worlds.values.any { it.enabled }
    }

    private fun isScoreboardConfigured(configuration: ScoreboardConfiguration): Boolean {
        return configuration.enabled || configuration.worlds.values.any { it.enabled }
    }

    private fun isAnnouncerTitleConfigured(configuration: AnnouncerConfiguration): Boolean {
        return configuration.enabled && configuration.announcements.values.any { it.titles.isNotEmpty() }
    }

    private fun isAnnouncerActionbarConfigured(configuration: AnnouncerConfiguration): Boolean {
        return configuration.enabled && configuration.announcements.values.any { it.actionbar.isNotEmpty() }
    }
}
