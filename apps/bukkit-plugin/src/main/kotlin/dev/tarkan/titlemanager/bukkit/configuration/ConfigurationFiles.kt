package dev.tarkan.titlemanager.bukkit.configuration

import java.nio.file.Path
import java.nio.file.StandardOpenOption.APPEND
import kotlin.io.path.fileSize
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlin.io.path.outputStream
import kotlin.io.path.useLines

fun isSplitConfigurationFile(name: String): Boolean = name in ConfigurationFiles.acceptedNames

fun isRenamedConfigurationFile(name: String): Boolean = name in ConfigurationFiles.historicalNames || name in ConfigurationFiles.historicalNames.values

internal object ConfigurationFiles {
    const val DEFAULT_CONFIGURATION_DIRECTORY = "DefaultConfigs"
    const val LEGACY_CONFIGURATION_FILE_NAME = "config.yml"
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
        SCOREBOARD_CONFIGURATION_FILE_NAME to "scoreboard.yml",
        ANNOUNCER_CONFIGURATION_FILE_NAME to "announcer.yml",
        HOOKS_CONFIGURATION_FILE_NAME to "hooks.yml",
    )

    val SPLIT_CONFIGURATION_FILE_NAMES = listOf(
        ADVANCED_CONFIGURATION_FILE_NAME,
        PLAYER_LIST_CONFIGURATION_FILE_NAME,
        PLACEHOLDER_CONFIGURATION_FILE_NAME,
        WELCOME_TITLE_CONFIGURATION_FILE_NAME,
        WELCOME_ACTIONBAR_CONFIGURATION_FILE_NAME,
        ACTIONBAR_CONFIGURATION_FILE_NAME,
        BOSS_BARS_CONFIGURATION_FILE_NAME,
        SCOREBOARD_CONFIGURATION_FILE_NAME,
        GRADIENTS_CONFIGURATION_FILE_NAME,
        ANNOUNCER_CONFIGURATION_FILE_NAME,
        COUNTDOWNS_CONFIGURATION_FILE_NAME,
        HOOKS_CONFIGURATION_FILE_NAME,
    )

    val acceptedNames = SPLIT_CONFIGURATION_FILE_NAMES + historicalNames.values +
        listOf(ICONS_CONFIGURATION_FILE_NAME, STYLES_CONFIGURATION_FILE_NAME, WELCOME_CONFIGURATION_FILE_NAME)

    fun defaultResourcePath(fileName: String): String = "$DEFAULT_CONFIGURATION_DIRECTORY/$fileName"

    fun legacyBackupFileName(index: Int? = null): String = buildString {
        append(LEGACY_CONFIGURATION_FILE_NAME)
        append(LEGACY_BACKUP_SUFFIX)
        if (index != null) {
            append('-')
            append(index)
        }
    }
}

/** Snapshot before migration or default creation. Keys are the names shipped by this release. */
internal class ConfigurationInputs(folder: Path) {
    private val populated = ConfigurationFiles.SPLIT_CONFIGURATION_FILE_NAMES.mapNotNull { name ->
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

    val supplied get() = populated.values
    operator fun get(name: String): String = populated[name] ?: name

    private fun Path.hasSettings() = isRegularFile() && !isEmptyConfiguration()
}

// Ignore whitespace and comment-only documents in a renamed pair. Stop at the
// first setting and let the normal decoder report any malformed input.
internal fun Path.isEmptyConfiguration(): Boolean {
    if (fileSize() == 0L) return true
    if (!isRenamedConfigurationFile(name)) return false
    return useLines { lines -> lines.all { it.isBlank() || it.trimStart().startsWith('#') } }
}

internal fun ConfigurationResourceProvider.copyDefaultConfiguration(fileName: String, target: Path, legacy: Boolean) {
    val resourcePath = if (legacy) "LegacyConfigs/$fileName" else ConfigurationFiles.defaultResourcePath(fileName)

    openResource(resourcePath)?.use { defaultConfigStream ->
        target.outputStream(APPEND).use { output ->
            if (target.fileSize() > 0) output.write('\n'.code)
            defaultConfigStream.transferTo(output)
        }
    } ?: error("Missing default configuration resource: $resourcePath")
}

internal fun ConfigurationResourceProvider.readDefaultConfiguration(fileName: String): String {
    val resourcePath = ConfigurationFiles.defaultResourcePath(fileName)

    return openResource(resourcePath)?.use { inputStream ->
        inputStream.reader(Charsets.UTF_8).readText()
    } ?: error("Missing default configuration resource: $resourcePath")
}
