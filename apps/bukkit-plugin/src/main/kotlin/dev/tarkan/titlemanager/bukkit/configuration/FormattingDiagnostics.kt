package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.animation.DefaultAnimationFiles
import dev.tarkan.titlemanager.bukkit.animation.MiniMessageAnimations
import dev.tarkan.titlemanager.bukkit.animation.animationPlaceholders
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.extensions.splitTypedLineBreak
import dev.tarkan.titlemanager.bukkit.plugin.compilePipeline
import dev.tarkan.titlemanager.bukkit.plugin.variablePlaceholders
import dev.tarkan.titlemanager.bukkit.text.checkSpans
import dev.tarkan.titlemanager.bukkit.text.createLint
import dev.tarkan.titlemanager.engine.placeholder.AnimationCall
import dev.tarkan.titlemanager.minecraft.authoring.Severity
import dev.tarkan.titlemanager.minecraft.expressions.MinecraftGrammar
import dev.tarkan.titlemanager.parser.IntermediaryAnimationPlaceholderNode
import dev.tarkan.titlemanager.parser.IntermediaryParsedAnimationLine
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.IntermediaryVariablePlaceholderNode
import dev.tarkan.titlemanager.parser.animation.AnimationParser
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import dev.tarkan.titlemanager.time.Timing
import java.nio.file.Path
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.nameWithoutExtension
import kotlin.io.path.readLines
import kotlin.io.path.readText
import kotlin.io.path.useLines

/** A shared animation uses the format of the feature displaying it. */
internal fun ConfigurationManager.formattingWarnings(folder: Path): List<String> = buildList {
    val animations = folder.resolve("animations")
    val files = if (animations.isDirectory()) animations.listDirectoryEntries("*.txt").filter { it.isRegularFile() } else emptyList()
    val variables by lazy { variablePlaceholders(this@formattingWarnings) }
    inspectAssets(files) { variables }
    if (!advancedConfiguration.usingConfig) return@buildList
    inspectSidebarScores()
    val overrides = featureFormats()
    val sources = FormattingSources(files, placeholderConfiguration)
    allBossBarDisplays.forEach { it.validateFrames(sources.byName, sources.parser, inputs[it.file]) }
    // Record only tags resolved by MiniMessage, including aliases and animation frames.
    var sourcePath = ""
    val lint = createLint(namedStyles.validationTags) { span ->
        span.inlineObject?.let { graphics += sourcePath to it }
        if (span.style.shadow != null) shadowSources += sourcePath
    }
    fun inspect(location: String, source: String) {
        sources.visit(location, source) { path, text, nested ->
            sourcePath = path
            checkSpans(text, path, ::add, lint)
            // An effect may contain its own variables. Check them in the same format as the display.
            for (node in nested) {
                try {
                    variables.compilePipeline(node, placeholderConfiguration)
                } catch (failure: IllegalArgumentException) {
                    throw ConfigurationException("$path: ${failure.message}", failure)
                }
            }
        }
    }
    inspectDisplayFields(sources, overrides, ::add, ::inspect)
}

private fun ConfigurationManager.inspectAssets(files: List<Path>, variables: () -> VariablePlaceholderRegistry<PlayerContext>) {
    DefaultAnimationFiles.FILE_NAMES.forEach { references.effect(it.removeSuffix(".txt")) }
    files.forEach { references.effect(it.nameWithoutExtension) }
    for ((name, icon) in namedStyles.icons) icon.compile(name, variables(), placeholderConfiguration)
    // Check syntax in all assets without requiring services for unused frames.
    for (file in files) {
        file.useLines { lines ->
            lines.forEachIndexed { index, text ->
                if ("%{" !in text) return@forEachIndexed
                val nodes = IntermediaryParsedAnimationLine(Timing.default, text).parse()
                try {
                    for (node in nodes.filterIsInstance<IntermediaryVariablePlaceholderNode>()) variables().compilePipeline(node, placeholderConfiguration)
                } catch (failure: IllegalArgumentException) {
                    throw ConfigurationException("animations/${file.name}: frame ${index + 1}: ${failure.message}", failure)
                }
            }
        }
    }
}

private fun ConfigurationManager.inspectSidebarScores() {
    // Number styles are compiled separately from text spans. Only an exposed
    // ordering score can display one, never a custom value or a hidden score.
    fun inspectScores(sidebar: ScoreboardConfigurationPart, path: String) {
        if (!sidebar.enabled || sidebar.textFormat == TextFormat.LEGACY) return
        val layout = sidebar.layout.definition.layout(true)
        for (index in 0 until layout.rowCount) {
            if (layout.row(index).numeric?.style?.shadow == null) continue
            val field = if (sidebar.rows?.get(index)?.scoreStyle == null) "scoreStyle" else "rows[$index].scoreStyle"
            shadowSources += "$sidebarFile: $path$field"
        }
    }
    loadedSidebar?.let { board ->
        inspectScores(board, "")
        board.worlds.forEach { (world, settings) -> inspectScores(settings, "worlds.$world.") }
    }
}

private fun ConfigurationManager.inspectDisplayFields(
    sources: FormattingSources,
    overrides: Map<String, TextFormat?>,
    warn: (String) -> Unit,
    inspect: (String, String) -> Unit,
) {
    for ((file, setting, text, usage) in RuntimeConfigurationValidator().configuredTextValues(this)) {
        if (usage != ConfiguredText.Usage.DISPLAY) {
            if (sources.parser.parseLine(text).parse().any { it is IntermediaryAnimationPlaceholderNode }) {
                warn("$file: $setting: chat cannot animate in place. Only the first frame is sent.")
            }
            if (usage == ConfiguredText.Usage.CLICK_VALUE) continue
        }
        val mode = displayFormat(overrides, file, setting)
        if (mode == TextFormat.LEGACY) continue
        if (file == announcementsFile && " title " in setting) {
            text.splitTypedLineBreak(2).forEach { inspect("$file: $setting", it) }
        } else {
            inspect("$file: $setting", text)
        }
    }
}

/** Validate executable expressions separately from structural schema and offline asset checks. */
internal fun ConfigurationManager.validatePlayback(folder: Path) {
    val variables = variablePlaceholders(this)
    if (!advancedConfiguration.usingConfig) return
    val animations = folder.resolve("animations")
    val files = if (animations.isDirectory()) animations.listDirectoryEntries("*.txt").filter { it.isRegularFile() } else emptyList()
    validateReferences(files)
    val parser = IntermediaryParser(50u)
    val overrides = featureFormats()
    // Compile reachable expressions while the previous runtime still owns its displays.
    // Offline validation also checks unused assets.
    lateinit var legacy: AnimationParser<PlayerContext>
    val registry = animationPlaceholders(gradientsConfiguration, files, parser) { legacy }
    legacy = AnimationParser(variables, registry)
    val rich by lazy {
        MiniMessageAnimations(variables, placeholderConfiguration, gradientsConfiguration, files, parser, namedStyles)
    }
    for ((file, setting, text, usage) in RuntimeConfigurationValidator().configuredTextValues(this)) {
        if (usage == ConfiguredText.Usage.CLICK_VALUE || "\${" !in text) continue
        val mode = displayFormat(overrides, file, setting)
        checkAnimation("$file: $setting") {
            val line = parser.parseLine(text)
            if (mode == TextFormat.LEGACY) legacy.parseAnimation(line) else rich.parse(line, mode)
        }
    }
}

private fun ConfigurationManager.displayFormat(overrides: Map<String, TextFormat?>, file: String, setting: String): TextFormat {
    val format = if (file == ConfigurationFiles.WELCOME_CONFIGURATION_FILE_NAME && setting.endsWith(".actionbar.text")) {
        welcomes?.actionbarTextFormat
    } else {
        overrides[file]
    }
    return format ?: advancedConfiguration.textFormat
}

internal fun ConfigurationManager.featureFormats() = mapOf(
    ConfigurationFiles.WELCOME_CONFIGURATION_FILE_NAME to welcomes?.textFormat,
    ConfigurationFiles.WELCOME_TITLE_CONFIGURATION_FILE_NAME to welcomeTitleConfiguration.textFormat,
    ConfigurationFiles.ACTIONBAR_CONFIGURATION_FILE_NAME to actionbarConfiguration.textFormat,
    ConfigurationFiles.BOSS_BARS_CONFIGURATION_FILE_NAME to bossBarsConfiguration.textFormat,
    ConfigurationFiles.WELCOME_ACTIONBAR_CONFIGURATION_FILE_NAME to welcomeActionbarConfiguration.textFormat,
    ConfigurationFiles.PLAYER_LIST_CONFIGURATION_FILE_NAME to playerListConfiguration.textFormat,
    sidebarFile to loadedSidebar?.textFormat,
    ConfigurationFiles.COUNTDOWNS_CONFIGURATION_FILE_NAME to countdownsConfiguration.textFormat,
    announcementsFile to announcerConfiguration.textFormat,
)

/** Follow the same animation and alias references for diagnostics and conversion. */
internal class FormattingSources(files: List<Path>, placeholders: PlaceholderConfiguration) {
    val byName = files.associateBy { it.nameWithoutExtension.lowercase() }
    val parser = IntermediaryParser()
    private val checked = mutableSetOf<Path>()
    private val aliases = placeholders.aliases.entries.associateBy { it.key.lowercase() }
    private val checkedAliases = mutableSetOf<String>()

    fun visit(
        location: String,
        source: String,
        alias: Boolean = false,
        check: (String, String, List<IntermediaryVariablePlaceholderNode>) -> Unit,
    ) {
        val line = parser.parseLine(source)
        val variables = line.parseVariables().filterIsInstance<IntermediaryVariablePlaceholderNode>()
        val nodes = if (alias) variables else line.parse()
        check(location, source, variables.filterNot { it in nodes })
        for (node in variables) {
            val id = node.id.lowercase()
            val entry = aliases[id] ?: aliases[id.substringBefore('|')] ?: continue
            if (checkedAliases.add(entry.key)) visit("placeholder.yml: aliases.${entry.key}", entry.value, true, check)
        }
        for (reference in nodes.filterIsInstance<IntermediaryAnimationPlaceholderNode>()) {
            val file = byName[reference.id.lowercase()] ?: continue
            if (checked.add(file)) {
                file.readLines().forEachIndexed { index, text ->
                    visit("animations/${file.name}: frame ${index + 1}", text, false, check)
                }
            }
        }
    }
}

internal fun ConfigurationManager.validateReferences(files: List<Path>) {
    if (!advancedConfiguration.usingConfig) return
    val messages = countdownMessages.values.flatMap { countdown ->
        val entries = countdown.milestones.values + listOfNotNull(countdown.onComplete, countdown.onCancel)
        entries.flatMap { it.text }.map { it.source() }
    }
    val fields = loadedSidebar?.text.orEmpty().map { it.source() } + playerListConfiguration.design.activeFields +
        actionbarConfiguration.design.activeFields + bossBarsConfiguration.design.activeFields + messages
    // Keep reachable frames local to this load. Runtime Sidebar checks need only the registered names.
    val validator = referenceValidator()
    DefaultAnimationFiles.FILE_NAMES.forEach { validator.effect(it.removeSuffix(".txt")) }
    // Only reachable files can block activation. Follow each file once, including cycles.
    val remaining = files.associateByTo(mutableMapOf()) { it.nameWithoutExtension.lowercase() }
    val pending = ArrayDeque(fields.map { it.value })
    while (pending.isNotEmpty()) {
        for (call in MinecraftGrammar.LEGACY.parse(pending.removeFirst()).filterIsInstance<AnimationCall>()) {
            val file = remaining.remove(call.id.lowercase()) ?: continue
            val source = file.readText()
            validator.animation("animations/${file.name}", source)
            pending.addAll(source.lines())
        }
    }
    val errors = validator.expressions(fields).filter { it.severity == Severity.ERROR }
    if (errors.isNotEmpty()) throw ConfigurationException(errors.joinToString("\n") { "${it.location}: ${it.message}" })
}
