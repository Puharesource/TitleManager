package dev.tarkan.titlemanager.bukkit.metrics

import dev.tarkan.titlemanager.bukkit.animation.DefaultAnimationFiles
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationFiles
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.RuntimeConfigurationValidator
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import org.bstats.bukkit.Metrics
import org.bstats.charts.SimplePie
import org.bukkit.configuration.file.YamlConfiguration
import java.nio.file.Files
import java.nio.file.Path

class MetricsService internal constructor(
    private val plugin: TitleManagerPlugin,
    private val shared: Path,
    private val start: () -> Metrics = { Metrics(plugin, BSTATS_PLUGIN_ID) },
) : AutoCloseable {
    private val defaults by lazy { DefaultAnimationFiles.bundled(plugin::getResource, legacy = false) }
    private val legacyDefaults by lazy { DefaultAnimationFiles.bundled(plugin::getResource, legacy = true) }
    private var client: Metrics? = null
    val enabled get() = client != null
    internal var status = "unavailable"
        private set

    @Volatile
    private var snapshot = emptyMap<String, String>()

    internal fun configure(settings: ConfigurationManager, validator: RuntimeConfigurationValidator, animations: Map<String, String>) {
        try {
            if (!participating()) {
                close()
                return
            }
            val custom = animations.any { (name, source) -> defaults[name] != source && legacyDefaults[name] != source }
            snapshot = settings.charts(validator, custom)
            if (client == null) {
                val metrics = start()
                client = metrics
                for (id in snapshot.keys) {
                    metrics.addCustomChart(SimplePie(id) { snapshot.getValue(id) })
                }
            }
            status = "active"
        } catch (failure: Exception) {
            unavailable(failure)
        } catch (failure: LinkageError) {
            unavailable(failure)
        }
    }

    // Match bStats' default on first run. Unlike loadConfiguration, load throws on unreadable YAML.
    private fun participating(): Boolean {
        if (Files.notExists(shared)) return true
        val settings = YamlConfiguration()
        settings.load(shared.toFile())
        if (!settings.isSet("enabled")) return true
        require(settings.isBoolean("enabled"))
        return settings.getBoolean("enabled")
    }

    private fun unavailable(failure: Throwable) {
        close()
        status = "unavailable"
        plugin.logger.warning("bStats unavailable (${failure.javaClass.simpleName}). Check bStats/config.yml and use the packaged plugin.")
    }

    override fun close() {
        val previous = client
        client = null
        status = "disabled"
        previous?.shutdown()
    }

    companion object {
        const val BSTATS_PLUGIN_ID = 7318
    }
}

private fun ConfigurationManager.charts(validator: RuntimeConfigurationValidator, customAnimations: Boolean): Map<String, String> {
    val automatic = advancedConfiguration.usingConfig
    val background = actionbarConfiguration.background != null || actionbarConfiguration.worldBackgrounds.values.any { it != null }
    return mapOf(
        "servers_using_config" to automatic.toString(),
        "servers_using_player_list" to (automatic && playerListConfiguration.enabled).toString(),
        "servers_using_scoreboard" to (automatic && scoreboardConfiguration.enabled).toString(),
        "servers_using_bungeecord_features" to advancedConfiguration.usingBungeeCord.toString(),
        "servers_using_announcer" to (automatic && announcerConfiguration.enabled).toString(),
        "servers_using_welcomes" to (automatic && validator.isWelcomeConfigured(this)).toString(),
        "servers_using_background_actionbar" to (automatic && background).toString(),
        "servers_using_boss_bars" to bossBarsConfiguration.automatic.toString(),
        "servers_using_countdowns" to countdownsConfiguration.definitions.isNotEmpty().toString(),
        "servers_using_placeholderapi" to validator.requestsPlaceholderApi.toString(),
        "servers_using_vault" to validator.requestsVault.toString(),
        "servers_using_legacy_config" to hasLegacyConfiguration().toString(),
        "servers_using_custom_animations" to customAnimations.toString(),
        "text_format" to advancedConfiguration.textFormat.name.lowercase(),
    )
}

private fun ConfigurationManager.hasLegacyConfiguration(): Boolean = global == null || welcomes == null ||
    ConfigurationFiles.ADVANCED_CONFIGURATION_FILE_NAME in inputs.supplied ||
    inputs.supplied.any { it in ConfigurationFiles.historicalNames.values } ||
    loadedSidebar?.rows == null || loadedSidebar.worlds.values.any { it.rows == null } ||
    announcerConfiguration.announcements.isNotEmpty()
