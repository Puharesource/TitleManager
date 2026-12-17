package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.extensions.splitTypedLineBreak
import dev.tarkan.titlemanager.bukkit.plugin.compilePipeline
import dev.tarkan.titlemanager.bukkit.plugin.variablePlaceholders
import dev.tarkan.titlemanager.bukkit.text.checkSpans
import dev.tarkan.titlemanager.parser.IntermediaryAnimationPlaceholderNode
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.IntermediaryParsedAnimationLine
import dev.tarkan.titlemanager.parser.IntermediaryVariablePlaceholderNode
import dev.tarkan.titlemanager.time.Timing
import java.nio.file.Path
import kotlin.io.path.*

/** A shared animation uses the format of the feature displaying it. */
internal fun ConfigurationManager.formattingWarnings(folder: Path): List<String> = buildList {
    val animations = folder.resolve("animations")
    val files = if (animations.isDirectory()) animations.listDirectoryEntries("*.txt").filter { it.isRegularFile() } else emptyList()
    val variables by lazy { variablePlaceholders(this@formattingWarnings) }
    for ((name, icon) in namedStyles.icons) icon.compile(name, variables, placeholderConfiguration)
    // Check syntax in all assets without requiring services for unused frames.
    for (file in files) {
        file.useLines { lines ->
            lines.forEachIndexed { index, text ->
                if ("%{" !in text) return@forEachIndexed
                val nodes = IntermediaryParsedAnimationLine(Timing.default, text).parse()
                try {
                    for (node in nodes.filterIsInstance<IntermediaryVariablePlaceholderNode>()) variables.compilePipeline(node, placeholderConfiguration)
                } catch (failure: IllegalArgumentException) {
                    throw ConfigurationException("animations/${file.name}: frame ${index + 1}: ${failure.message}", failure)
                }
            }
        }
    }
    if (!advancedConfiguration.usingConfig) return@buildList
    val overrides = mapOf(
        ConfigurationFiles.WELCOME_CONFIGURATION_FILE_NAME to welcomes?.textFormat,
        ConfigurationFiles.WELCOME_TITLE_CONFIGURATION_FILE_NAME to welcomeTitleConfiguration.textFormat,
        ConfigurationFiles.ACTIONBAR_CONFIGURATION_FILE_NAME to actionbarConfiguration.textFormat,
        ConfigurationFiles.BOSS_BARS_CONFIGURATION_FILE_NAME to bossBarsConfiguration.textFormat,
        ConfigurationFiles.WELCOME_ACTIONBAR_CONFIGURATION_FILE_NAME to welcomeActionbarConfiguration.textFormat,
        ConfigurationFiles.PLAYER_LIST_CONFIGURATION_FILE_NAME to playerListConfiguration.textFormat,
        ConfigurationFiles.SCOREBOARD_CONFIGURATION_FILE_NAME to scoreboardConfiguration.textFormat,
        ConfigurationFiles.ANNOUNCER_CONFIGURATION_FILE_NAME to announcerConfiguration.textFormat
    )
    val byName = files.associateBy { it.nameWithoutExtension.lowercase() }
    val checked = mutableSetOf<Path>()
    val aliases = placeholderConfiguration.aliases.entries.associateBy { it.key.lowercase() }
    val checkedAliases = mutableSetOf<String>()
    val parser = IntermediaryParser()
    allBossBarDisplays.forEach { it.validateFrames(byName, parser) }
    fun inspect(location: String, source: String, alias: Boolean = false) {
        checkSpans(source, location, ::add, namedStyles.validation)
        val line = parser.parseLine(source)
        val nodes = if (alias) line.parseVariables() else line.parse()
        // An effect may contain its own variables. Check them in the same format as the display.
        for (node in line.parseVariables().filterIsInstance<IntermediaryVariablePlaceholderNode>()) {
            if (node !in nodes) {
                try {
                    variables.compilePipeline(node, placeholderConfiguration)
                } catch (failure: IllegalArgumentException) {
                    throw ConfigurationException("$location: ${failure.message}", failure)
                }
            }
            val id = node.id.lowercase()
            val entry = aliases[id] ?: aliases[id.substringBefore('|')] ?: continue
            if (checkedAliases.add(entry.key)) inspect("placeholder.yml: aliases.${entry.key}", entry.value, alias = true)
        }
        for (reference in nodes.filterIsInstance<IntermediaryAnimationPlaceholderNode>()) {
            val file = byName[reference.id.lowercase()] ?: continue
            if (checked.add(file)) {
                file.readLines().forEachIndexed { index, text ->
                    inspect("animations/${file.name}: frame ${index + 1}", text)
                }
            }
        }
    }
    for ((file, setting, text, usage) in RuntimeConfigurationValidator().configuredTextValues(this@formattingWarnings)) {
        if (usage != ConfiguredText.Usage.DISPLAY) {
            if (parser.parseLine(text).parse().any { it is IntermediaryAnimationPlaceholderNode }) {
                add("$file: $setting: chat cannot animate in place. Only the first frame is sent.")
            }
            if (usage == ConfiguredText.Usage.CLICK_VALUE) continue
        }
        val format = if (file == ConfigurationFiles.WELCOME_CONFIGURATION_FILE_NAME && setting.endsWith(".actionbar.text")) {
            welcomes?.actionbarTextFormat
        } else overrides[file]
        if ((format ?: advancedConfiguration.textFormat) == TextFormat.LEGACY) continue
        if (file == ConfigurationFiles.ANNOUNCER_CONFIGURATION_FILE_NAME && " title " in setting) {
            text.splitTypedLineBreak(2).forEach { inspect("$file: $setting", it) }
        } else inspect("$file: $setting", text)
    }
}
