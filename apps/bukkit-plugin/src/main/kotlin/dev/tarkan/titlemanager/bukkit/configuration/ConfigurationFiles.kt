package dev.tarkan.titlemanager.bukkit.configuration

import java.nio.file.Path
import java.nio.file.StandardOpenOption.APPEND
import kotlin.io.path.fileSize
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlin.io.path.outputStream
import kotlin.io.path.readText
import kotlin.io.path.useLines

fun isSplitConfigurationFile(name: String): Boolean = name in ConfigurationFiles.acceptedNames

fun isRenamedConfigurationFile(name: String): Boolean = name in ConfigurationFiles.historicalNames || name in ConfigurationFiles.historicalNames.values

internal object ConfigurationFiles {
    const val DEFAULT_CONFIGURATION_DIRECTORY = "DefaultConfigs"
    const val GLOBAL_FILE_NAME = "config.yml"
    const val LEGACY_CONFIGURATION_FILE_NAME = GLOBAL_FILE_NAME
    const val PLACEHOLDERS_FILE_NAME = "placeholders.yml"
    const val LEGACY_BACKUP_SUFFIX = ".legacy-backup"
    const val SCRIPTS_DIRECTORY_NAME = "scripts"
    const val MAX_LEGACY_SCOREBOARD_LINES = 15

    const val ICONS_CONFIGURATION_FILE_NAME = "icons.yml"
    const val STYLES_CONFIGURATION_FILE_NAME = "styles.yml"
    const val ADVANCED_CONFIGURATION_FILE_NAME = "advanced.yml"
    const val PLAYER_LIST_CONFIGURATION_FILE_NAME = "player-list.yml"
    const val PLACEHOLDER_CONFIGURATION_FILE_NAME = "placeholder.yml"
    const val WELCOME_CONFIGURATION_FILE_NAME = "welcome.yml"
    const val WELCOME_TITLE_CONFIGURATION_FILE_NAME = "welcome-title.yml"
    const val ACTIONBAR_CONFIGURATION_FILE_NAME = "actionbar.yml"
    const val BOSS_BARS_CONFIGURATION_FILE_NAME = "boss-bars.yml"
    const val WELCOME_ACTIONBAR_CONFIGURATION_FILE_NAME = "welcome-actionbar.yml"
    const val SCOREBOARD_CONFIGURATION_FILE_NAME = "sidebar.yml"
    const val GRADIENTS_CONFIGURATION_FILE_NAME = "gradients.yml"
    const val ANNOUNCER_CONFIGURATION_FILE_NAME = "announcements.yml"
    const val COUNTDOWNS_CONFIGURATION_FILE_NAME = "countdowns.yml"
    const val HOOKS_CONFIGURATION_FILE_NAME = "integrations.yml"

    val historicalNames = mapOf(
        PLACEHOLDERS_FILE_NAME to PLACEHOLDER_CONFIGURATION_FILE_NAME,
        SCOREBOARD_CONFIGURATION_FILE_NAME to "scoreboard.yml",
        ANNOUNCER_CONFIGURATION_FILE_NAME to "announcer.yml",
        HOOKS_CONFIGURATION_FILE_NAME to "hooks.yml",
    )

    val SPLIT_CONFIGURATION_FILE_NAMES = listOf(
        ADVANCED_CONFIGURATION_FILE_NAME,
        PLAYER_LIST_CONFIGURATION_FILE_NAME,
        PLACEHOLDERS_FILE_NAME,
        WELCOME_TITLE_CONFIGURATION_FILE_NAME,
        WELCOME_ACTIONBAR_CONFIGURATION_FILE_NAME,
        ACTIONBAR_CONFIGURATION_FILE_NAME,
        BOSS_BARS_CONFIGURATION_FILE_NAME,
        SCOREBOARD_CONFIGURATION_FILE_NAME,
        GRADIENTS_CONFIGURATION_FILE_NAME,
        ANNOUNCER_CONFIGURATION_FILE_NAME,
        COUNTDOWNS_CONFIGURATION_FILE_NAME,
    )

    val inputNames = SPLIT_CONFIGURATION_FILE_NAMES + HOOKS_CONFIGURATION_FILE_NAME
    val acceptedNames = inputNames + historicalNames.values +
        listOf(GLOBAL_FILE_NAME, ICONS_CONFIGURATION_FILE_NAME, STYLES_CONFIGURATION_FILE_NAME, WELCOME_CONFIGURATION_FILE_NAME)

    fun defaultResourcePath(fileName: String, legacy: Boolean = false): String = if (legacy) "LegacyConfigs/$fileName" else "$DEFAULT_CONFIGURATION_DIRECTORY/$fileName"

    fun legacyBackupFileName(index: Int? = null): String = buildString {
        append(LEGACY_CONFIGURATION_FILE_NAME)
        append(LEGACY_BACKUP_SUFFIX)
        if (index != null) {
            append('-')
            append(index)
        }
    }
}

/** Snapshot before migration or default creation. Retired names still participate in conflict detection. */
internal class ConfigurationInputs(folder: Path) {
    private val populated = ConfigurationFiles.inputNames.mapNotNull { name ->
        val historical = ConfigurationFiles.historicalNames[name]
        val current = folder.resolve(name).hasSettings()
        val previous = historical != null && folder.resolve(historical).hasSettings()
        when {
            current && previous -> throw ConfigurationException("Both $name and $historical contain settings. Keep settings in one file.")
            current -> name to name
            previous -> name to requireNotNull(historical)
            else -> null
        }
    }.toMap()

    val modern = folder.resolve(ConfigurationFiles.LEGACY_CONFIGURATION_FILE_NAME).hasGlobalSettings()

    val supplied get() = populated.values
    operator fun get(name: String): String = populated[name] ?: name

    private fun Path.hasSettings() = isRegularFile() && !isEmptyConfiguration()
}

internal const val GLOBAL_SCHEMA_VERSION = 1

internal fun Path.hasGlobalSettings(): Boolean {
    if (!isRegularFile() || fileSize() == 0L) return false
    val root = try {
        loadYamlValues(readText()) as? Map<*, *> ?: return false
    } catch (failure: Exception) {
        throw ConfigurationLoadException(name, failure)
    }
    if ("schemaVersion" !in root) return false
    val version = root["schemaVersion"]
    if (version != GLOBAL_SCHEMA_VERSION) {
        throw ConfigurationException("$name: Unsupported schemaVersion '$version'. Use schemaVersion: $GLOBAL_SCHEMA_VERSION.")
    }
    return true
}

// Ignore whitespace and comment-only documents in a renamed pair. Stop at the
// first setting and let the normal decoder report any malformed input.
internal fun Path.isEmptyConfiguration(): Boolean {
    if (fileSize() == 0L) return true
    if (!isRenamedConfigurationFile(name)) return false
    return useLines { lines -> lines.all { it.isBlank() || it.trimStart().startsWith('#') } }
}

internal fun ConfigurationResourceProvider.copyDefaultConfiguration(fileName: String, target: Path, legacy: Boolean) {
    val resourcePath = ConfigurationFiles.defaultResourcePath(fileName, legacy)

    openResource(resourcePath)?.use { defaultConfigStream ->
        target.outputStream(APPEND).use { output ->
            if (target.fileSize() > 0) output.write('\n'.code)
            defaultConfigStream.transferTo(output)
        }
    } ?: error("Missing default configuration resource: $resourcePath")
}

internal fun ConfigurationResourceProvider.readDefaultConfiguration(fileName: String, legacy: Boolean = false): String {
    val resourcePath = ConfigurationFiles.defaultResourcePath(fileName, legacy)

    return openResource(resourcePath)?.use { inputStream ->
        inputStream.reader(Charsets.UTF_8).readText()
    } ?: error("Missing default configuration resource: $resourcePath")
}
