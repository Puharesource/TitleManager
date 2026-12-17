package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.extensions.splitTypedLineBreak
import dev.tarkan.titlemanager.bukkit.text.checkSpans
import dev.tarkan.titlemanager.parser.IntermediaryAnimationPlaceholderNode
import dev.tarkan.titlemanager.parser.IntermediaryParser
import java.nio.file.Path
import kotlin.io.path.*

/** A shared animation uses the format of the feature displaying it. */
internal fun ConfigurationManager.formattingWarnings(folder: Path): List<String> = buildList {
    if (!advancedConfiguration.usingConfig) return@buildList
    val overrides = mapOf(
        ConfigurationFiles.WELCOME_TITLE_CONFIGURATION_FILE_NAME to welcomeTitleConfiguration.textFormat,
        ConfigurationFiles.WELCOME_ACTIONBAR_CONFIGURATION_FILE_NAME to welcomeActionbarConfiguration.textFormat,
        ConfigurationFiles.PLAYER_LIST_CONFIGURATION_FILE_NAME to playerListConfiguration.textFormat,
        ConfigurationFiles.SCOREBOARD_CONFIGURATION_FILE_NAME to scoreboardConfiguration.textFormat,
        ConfigurationFiles.ANNOUNCER_CONFIGURATION_FILE_NAME to announcerConfiguration.textFormat
    )
    val animations = folder.resolve("animations")
    val files by lazy {
        if (animations.isDirectory()) animations.listDirectoryEntries("*.txt").filter { it.isRegularFile() }
            .associateBy { it.nameWithoutExtension.lowercase() } else emptyMap()
    }
    val checked = mutableSetOf<Path>()
    val parser = IntermediaryParser()
    fun inspect(location: String, source: String) {
        checkSpans(source, location, ::add)
        for (reference in parser.parseLine(source).parse().filterIsInstance<IntermediaryAnimationPlaceholderNode>()) {
            val file = files[reference.id.lowercase()] ?: continue
            if (checked.add(file)) {
                file.readLines().forEachIndexed { index, text ->
                    inspect("animations/${file.name}: frame ${index + 1}", text)
                }
            }
        }
    }
    for ((file, setting, text) in RuntimeConfigurationValidator().configuredTextValues(this@formattingWarnings)) {
        if ((overrides[file] ?: advancedConfiguration.textFormat) == TextFormat.LEGACY) continue
        if (file == ConfigurationFiles.ANNOUNCER_CONFIGURATION_FILE_NAME && " title " in setting) {
            text.splitTypedLineBreak(2).forEach { inspect("$file: $setting", it) }
        } else inspect("$file: $setting", text)
    }
}
