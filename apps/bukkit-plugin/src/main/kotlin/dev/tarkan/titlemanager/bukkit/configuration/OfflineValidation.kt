package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.animation.DefaultAnimationFiles
import dev.tarkan.titlemanager.bukkit.animation.animationPlaceholders
import dev.tarkan.titlemanager.bukkit.api.internal.validHeadSource
import dev.tarkan.titlemanager.bukkit.api.internal.validSpriteKey
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.diagnostics.DiagnosticsStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilityStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeServerVersion
import dev.tarkan.titlemanager.bukkit.plugin.variablePlaceholders
import dev.tarkan.titlemanager.bukkit.text.ComponentSupport
import dev.tarkan.titlemanager.bukkit.text.usesLegacyColors
import dev.tarkan.titlemanager.parser.IntermediaryAnimationPlaceholderNode
import dev.tarkan.titlemanager.parser.IntermediaryParsedAnimationLine
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.IntermediaryTextNode
import dev.tarkan.titlemanager.parser.IntermediaryVariablePlaceholderNode
import dev.tarkan.titlemanager.parser.animation.AnimationParser
import dev.tarkan.titlemanager.text.InlineObject
import dev.tarkan.titlemanager.time.Timing
import kotlinx.serialization.Serializable
import net.kyori.adventure.key.Key
import java.io.IOException
import java.io.UncheckedIOException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.copyTo
import kotlin.io.path.createDirectory
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.fileSize
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.nameWithoutExtension
import kotlin.io.path.notExists
import kotlin.io.path.readText
import kotlin.io.path.writeText

private val availabilityOptions = listOf(
    RuntimeCapability.TITLES,
    RuntimeCapability.ACTIONBAR,
    RuntimeCapability.PLAYER_LIST,
    RuntimeCapability.SIDEBAR,
    "vault-economy",
    "vault-groups",
)
private const val UNKNOWN = "unknown"
private val evidenceHelp = "Use --server-version=1.21.4 or set ${availabilityOptions.joinToString { "--$it" }} to available, unavailable or unknown with =."

@Serializable
class ValidationReport internal constructor(
    val assumptions: Map<String, String> = emptyMap(),
    var exitCode: Int = 0,
    val errors: MutableList<String> = mutableListOf(),
    val warnings: MutableList<String> = mutableListOf(),
    val runtimeChecks: MutableList<String> = mutableListOf(),
    var sidebarConversion: SidebarConversion? = null,
    var announcementConversion: AnnouncementConversion? = null,
    var welcomeConversion: WelcomeConversion? = null,
    var textConversion: TextConversion? = null,
)

internal fun invocationError(error: String) = ValidationReport(exitCode = 2, errors = mutableListOf(error))

/** Runs the same offline checks for the packaged CLI and Viewer, leaving the candidate untouched. */
fun validateOffline(candidate: Path, evidence: Map<String, String> = emptyMap()): ValidationReport = runOffline(candidate, evidence, emptySet())

/** Preview by default. Only an explicit apply may replace an existing scoreboard.yml. */
fun convertSidebarOffline(candidate: Path, evidence: Map<String, String> = emptyMap(), apply: Boolean = false): ValidationReport = runOffline(candidate, evidence, setOf(Conversion.SIDEBAR), apply)

fun convertAnnouncementsOffline(candidate: Path, evidence: Map<String, String> = emptyMap(), apply: Boolean = false): ValidationReport = runOffline(candidate, evidence, setOf(Conversion.ANNOUNCEMENTS), apply)

fun convertWelcomeOffline(candidate: Path, evidence: Map<String, String> = emptyMap(), apply: Boolean = false): ValidationReport = runOffline(candidate, evidence, setOf(Conversion.WELCOME), apply)

fun convertTextOffline(candidate: Path, evidence: Map<String, String> = emptyMap(), apply: Boolean = false): ValidationReport = runOffline(candidate, evidence, setOf(Conversion.TEXT), apply)

internal enum class Conversion(val option: String) {
    TEXT("text-format"),
    WELCOME("welcome"),
    SIDEBAR("sidebar-rows"),
    ANNOUNCEMENTS("announcements"),
}

internal fun runOffline(candidate: Path, evidence: Map<String, String>, conversions: Set<Conversion>, apply: Boolean = false): ValidationReport {
    for ((key, value) in evidence) {
        if (key == "server-version") {
            if (value != UNKNOWN && RuntimeServerVersion.parseMinecraftVersion(value) != value) {
                return invocationError("Use a numeric --server-version such as 1.21.4 or 26.3.")
            }
        } else if (key !in availabilityOptions || value !in listOf(RuntimeCapabilityStatus.AVAILABLE, RuntimeCapabilityStatus.UNAVAILABLE, UNKNOWN)) {
            return invocationError("Invalid option --$key. $evidenceHelp")
        }
    }
    val report = ValidationReport((availabilityOptions + "server-version").associateWith { evidence[it] ?: UNKNOWN })
    try {
        if (!candidate.isDirectory()) return invocationError("Configuration directory does not exist or is unreadable: $candidate")
        validateCopy(candidate.toRealPath(), report, conversions, apply)
        report.runtimeChecks += "Verify live placeholder values and HUD appearance in game."
    } catch (failure: ConfigurationException) {
        report.errors += failure.message.orEmpty()
    } catch (failure: IOException) {
        return fileError(failure)
    } catch (failure: UncheckedIOException) {
        return fileError(failure.cause ?: failure)
    }
    if (report.errors.isNotEmpty()) report.exitCode = 1
    return report
}

private fun fileError(failure: Exception) = invocationError("Cannot read the candidate or create its temporary copy: ${failure.message}")

private fun validateCopy(candidate: Path, report: ValidationReport, conversions: Set<Conversion>, apply: Boolean) {
    val temp = Path(System.getProperty("java.io.tmpdir")).toRealPath()
    if (temp.startsWith(candidate)) throw IOException("The candidate contains the temporary directory. Set -Djava.io.tmpdir to a directory outside the candidate.")
    val copy = Files.createTempDirectory("titlemanager-validator-")
    val cleanup = Thread { copy.toFile().deleteRecursively() }
    Runtime.getRuntime().addShutdownHook(cleanup)
    try {
        val optional = listOf(
            ConfigurationFiles.WELCOME_CONFIGURATION_FILE_NAME,
            ConfigurationFiles.STYLES_CONFIGURATION_FILE_NAME,
            ConfigurationFiles.ICONS_CONFIGURATION_FILE_NAME,
            ConfigurationFiles.LEGACY_CONFIGURATION_FILE_NAME,
        )
        for (name in ConfigurationFiles.SPLIT_CONFIGURATION_FILE_NAMES + optional) {
            val file = candidate.resolve(name)
            if (file.notExists(NOFOLLOW_LINKS)) continue
            copyInput(file, copy)
        }
        val animations = candidate.resolve(DefaultAnimationFiles.ANIMATIONS_DIRECTORY_NAME)
        if (animations.exists(NOFOLLOW_LINKS)) {
            if (!animations.isDirectory(NOFOLLOW_LINKS)) throw IOException("Expected a directory: $animations")
            val target = copy.resolve(animations.name).createDirectory()
            for (file in animations.listDirectoryEntries("*.txt")) {
                if (!file.isDirectory(NOFOLLOW_LINKS)) copyInput(file, target)
            }
        }
        // Only convert a user-supplied 3.x file, never defaults or a staged 2.x migration.
        val welcomeFile = ConfigurationFiles.WELCOME_CONFIGURATION_FILE_NAME
        val boardFile = ConfigurationFiles.SCOREBOARD_CONFIGURATION_FILE_NAME
        val newsFile = ConfigurationFiles.ANNOUNCER_CONFIGURATION_FILE_NAME
        val supplied = if (conversions.isEmpty()) {
            emptySet()
        } else {
            copy.listDirectoryEntries("*.yml")
                .filter { it.fileSize() > 0 }.map { it.name }.toSet()
        }
        val split = if (Conversion.WELCOME in conversions && welcomeFile !in supplied) splitWelcomeSources(copy) else null
        val resources = ConfigurationResourceProvider { ConfigurationManager::class.java.classLoader.getResourceAsStream(it) }
        var config = ConfigurationManager(resources, copy)
        val inputs = if (Conversion.TEXT in conversions) config.featureFormats().keys else setOf(boardFile, newsFile)
        val originals = inputs.intersect(supplied).associateWith { copy.resolve(it).readText() }
        val structural = mutableMapOf<String, String>()
        val sidebar = if (Conversion.SIDEBAR in conversions) {
            originals[boardFile]?.let {
                convertSidebar(it, config.scoreboardConfiguration)
            }
        } else {
            null
        }
        if (sidebar != null) structural[boardFile] = sidebar.proposed
        if (split != null) {
            structural[welcomeFile] = convertWelcome(config)
            report.warnings += "welcome.yml: Conversion preserves each configured delay. " +
                "In the bundled Nether example at 20 TPS, the Title and Actionbar " +
                "start on tick 20 both before and after conversion. Entering from another world shows only the Title. " +
                "With both fades at zero, a static Title loses the split renderer's extra 20 ticks of stay."
        }
        if (Conversion.ANNOUNCEMENTS in conversions && newsFile in originals && config.announcerConfiguration.announcements.isNotEmpty()) {
            try {
                structural[newsFile] = convertAnnouncements(originals.getValue(newsFile), config.announcerConfiguration)
            } catch (failure: Exception) {
                throw ConfigurationLoadException(newsFile, failure)
            }
            report.warnings += "announcer.yml: At 20 TPS both interval: 60 and interval: 60s take one minute. " +
                "At 10 TPS the legacy interval takes 120 seconds. The converted interval takes 60 seconds, " +
                "subject to the next server update. Title phases still count ticks."
        }
        if (structural.isNotEmpty()) {
            for ((name, value) in structural) copy.resolve(name).writeText(value)
            config = ConfigurationManager(resources, copy)
        }
        val text = if (Conversion.TEXT in conversions) {
            val assets = copy.resolve(DefaultAnimationFiles.ANIMATIONS_DIRECTORY_NAME)
            val files = if (assets.isDirectory()) assets.listDirectoryEntries("*.txt") else emptyList()
            convertText(originals + structural, config, files, report.warnings::add)
        } else {
            emptyMap()
        }
        if (text.isNotEmpty()) {
            for ((name, value) in text) copy.resolve(name).writeText(value)
            config = ConfigurationManager(resources, copy)
        }
        report.warnings += config.warnings
        // The plugin only checks for script files. Never copy or open their contents.
        rejectLegacyScriptsDirectory(candidate)
        val version = report.assumptions.getValue("server-version")
        report.checkGraphics(config, version)
        if (config.shadowSources.isNotEmpty()) {
            if (version != UNKNOWN && !ComponentSupport(version).nativeShadows) {
                for (path in config.shadowSources) {
                    report.warnings += "$path: Minecraft $version uses the default shadow. " +
                        "Shadow overrides require 1.21.4 or newer. Text and supported colours remain visible."
                }
            } else {
                report.runtimeChecks += "Check the adapter for shadow support on each display and verify server and client versions are 1.21.4 or newer."
            }
        }
        if (config.advancedConfiguration.usingConfig) {
            if (config.bossBarsConfiguration.enabled) {
                if (version == "1.8" || version.startsWith("1.8.")) {
                    val welcome = if (config.welcomes?.enabledMessages.orEmpty().any { it.bossBar != null }) {
                        " Other enabled displays in welcome.yml remain available."
                    } else {
                        ""
                    }
                    report.warnings += "boss-bars.yml: Minecraft $version skips Boss bars. Native Boss bars require Minecraft 1.9+.$welcome"
                } else {
                    report.runtimeChecks += "boss-bars.yml: Check for boss-bar=available in /tm diagnostics."
                }
            }
            when {
                version == UNKNOWN -> report.runtimeChecks += "Confirm the Server version and its RGB color support."
                usesLegacyColors(version) -> report.warnings += "Minecraft $version lacks RGB colors. TitleManager maps RGB text and gradients to the nearest legacy colors."
            }
        }
        fun available(key: String) = when (report.assumptions.getValue(key)) {
            RuntimeCapabilityStatus.AVAILABLE -> true
            RuntimeCapabilityStatus.UNAVAILABLE -> false
            else -> null
        }
        val validator = RuntimeConfigurationValidator(available("vault-economy"), available("vault-groups"))
        report.errors += validator.inspect(config, report.runtimeChecks::add) { name ->
            report.assumptions.getValue(name).takeUnless { it == UNKNOWN }?.let { DiagnosticsStatus(name, it, "supplied") }
        }
        val folder = DefaultAnimationFiles.copyMissingTo(copy, resources::openResource, config.advancedConfiguration.textFormat == TextFormat.LEGACY)
        val frames = validateAnimations(config, folder.listDirectoryEntries("*.txt"), validator.configuredTextValues(config), report.warnings::add)
        report.errors += validator.inspectPlaceholders(config, frames, report.runtimeChecks::add)
        if (report.errors.isNotEmpty()) return

        // Stages can touch the same file. Only install its final, validated contents.
        val changes = structural + text
        if (apply) {
            for ((name, value) in changes) {
                if (name == welcomeFile && split != null) {
                    writeWelcome(candidate, split, value)
                } else {
                    try {
                        candidate.resolve(name).replaceValidated(originals.getValue(name), value)
                    } catch (failure: Exception) {
                        throw ConfigurationLoadException(name, failure)
                    }
                }
            }
        }
        if (split != null) report.welcomeConversion = WelcomeConversion(changes.getValue(welcomeFile), apply)
        if (sidebar != null) report.sidebarConversion = sidebar.copy(proposed = changes.getValue(boardFile), applied = apply)
        if (newsFile in structural) report.announcementConversion = AnnouncementConversion(changes.getValue(newsFile), apply)
        if (text.isNotEmpty()) report.textConversion = TextConversion(text, apply)
    } finally {
        copy.toFile().deleteRecursively()
        Runtime.getRuntime().removeShutdownHook(cleanup)
    }
}

private fun copyInput(file: Path, destination: Path) {
    if (!file.isRegularFile(NOFOLLOW_LINKS)) throw IOException("Expected a regular file: $file")
    file.copyTo(destination.resolve(file.name))
}

private fun validateAnimations(
    config: ConfigurationManager,
    files: List<Path>,
    enabledText: List<ConfiguredText>,
    onWarning: (String) -> Unit,
): List<ConfiguredText> {
    val lines = IntermediaryParser(50u)
    lateinit var parser: AnimationParser<PlayerContext>
    val registry = checkAnimation("animations/") {
        animationPlaceholders(config.gradientsConfiguration, files, lines) { parser }
    }
    parser = AnimationParser(variablePlaceholders(config, onWarning = onWarning), registry)
    // The runtime substitutes a fallback string for an unregistered animation.
    fun checkReferences(line: IntermediaryParsedAnimationLine) {
        for (reference in line.parse().filterIsInstance<IntermediaryAnimationPlaceholderNode>()) {
            require(registry[reference.id] != null) { "Missing animation '${reference.id}'. Include animations/${reference.id}.txt" }
        }
    }
    val animations = files.associate { file ->
        val path = "animations/${file.name}"
        file.nameWithoutExtension.lowercase() to checkAnimation(path) {
            val frames = lines.parseText(file.readText())
            frames.forEach(::checkReferences)
            registry[file.nameWithoutExtension]!!.compile(null)
            frames.mapIndexed { index, frame -> ConfiguredText(path, "frame ${index + 1}", frame.text) }
        }
    }
    if (!config.advancedConfiguration.usingConfig) return emptyList()

    // Compile every asset above, but require providers only for frames reached from enabled settings.
    val reached = mutableSetOf<String>()
    val frames = mutableListOf<ConfiguredText>()
    fun visit(line: IntermediaryParsedAnimationLine) {
        for (reference in line.parse().filterIsInstance<IntermediaryAnimationPlaceholderNode>()) {
            val id = reference.id.lowercase()
            if (reached.add(id)) {
                for (frame in animations[id].orEmpty()) {
                    frames += frame
                    visit(lines.parseLine(frame.value))
                }
            }
        }
    }
    for ((file, setting, value) in enabledText) {
        checkAnimation("$file: $setting") {
            val line = lines.parseLine(value)
            checkReferences(line)
            parser.parseAnimation(line)
            visit(line)
        }
    }
    return frames
}

internal fun <T> checkAnimation(location: String, compile: () -> T): T = try {
    compile()
} catch (failure: StackOverflowError) {
    throw ConfigurationException("$location: check for circular animation references.", failure)
} catch (failure: Exception) {
    throw ConfigurationException("$location: ${failure.message?.trimEnd('.')}. Check animation names, timings and gradients.", failure)
}

private fun ValidationReport.checkGraphics(config: ConfigurationManager, version: String) {
    if (config.graphics.isEmpty()) return
    val support = ComponentSupport(version)
    val aliases = config.placeholderConfiguration.aliases.entries.associateBy { it.key.lowercase() }
    for ((field, image) in config.graphics) {
        val icon = when (image) {
            is InlineObject.NamedIcon -> config.namedStyles.icons.getValue(image.name)
            is InlineObject.Sprite -> NamedIcon(sprite = image.source, atlas = image.atlas)
            is InlineObject.PlayerHead -> NamedIcon(head = image.source)
        }
        val slot = if (icon.head == null) "sprite" else "head"
        val path = if (image is InlineObject.NamedIcon) "$field (icons.yml: icons.${image.name}.$slot)" else field
        val names = mutableSetOf<String>()
        val source = fixedIdentifier(icon.sprite ?: requireNotNull(icon.head), aliases, names)
        val invalid = source != null && when {
            icon.head != null -> !validHeadSource(source)
            else -> !validSpriteKey(source)
        }
        if (invalid) {
            errors += "$path: Invalid $slot identifier after substitution. Check ${names.joinToString()}."
            continue
        }
        if (version != UNKNOWN && !support.nativeObjects) {
            val alternative = when {
                icon.fallback == "" -> "The empty fallback hides this graphic."

                icon.fallback == null && source != null &&
                    (
                        (icon.sprite != null && Key.key(source).namespace() != "minecraft") ||
                            (icon.head != null && ('/' in source || ':' in source))
                        ) ->
                    "This graphic has no readable fallback. Supply one in icons.yml."

                else -> "Using fallback text when available."
            }
            warnings += "$path: Minecraft $version cannot display inline graphics. $alternative Native objects require 1.21.9 or newer."
            continue
        }
        val check = when {
            source == null || '%' in icon.atlas.orEmpty() -> "Verify the placeholder result and asset for each player."

            icon.head != null -> "Verify skin availability on the client."

            else -> {
                val sprite = Key.key(source)
                val atlas = icon.atlas?.let { Key.key(it) }
                val expected = support.vanillaAtlas(sprite)
                if (version != UNKNOWN && expected != null && atlas != null && atlas != expected &&
                    (atlas == support.blocks || atlas == support.items)
                ) {
                    warnings += "$path: Vanilla $sprite uses $expected on Minecraft $version. Keeping $atlas. Omit the atlas for automatic selection."
                }
                "Verify $sprite in the client's resource pack."
            }
        }
        runtimeChecks += "$path: $check Confirm client and adapter support for inline objects (Minecraft 1.21.9+)."
    }
}

// Only literal aliases can be checked without evaluating player data or invoking providers.
private fun fixedIdentifier(
    template: String,
    aliases: Map<String, Map.Entry<String, String>>,
    sources: MutableSet<String>,
): String? {
    if ('%' !in template) return template
    return buildString {
        for (part in IntermediaryParsedAnimationLine(Timing.default, template).parseVariables()) {
            when (part) {
                is IntermediaryTextNode -> append(part.text)

                is IntermediaryVariablePlaceholderNode -> {
                    if (part.data != null) return null
                    val alias = aliases[part.id.lowercase()] ?: return null
                    if (alias.value.any { it in "%§<&" }) return null
                    sources += "placeholder.yml: aliases.${alias.key}"
                    append(alias.value)
                }

                else -> return null
            }
        }
    }.takeUnless { '%' in it }
}
