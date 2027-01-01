package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.animation.DefaultAnimationFiles
import dev.tarkan.titlemanager.bukkit.animation.animationPlaceholders
import dev.tarkan.titlemanager.bukkit.animation.animationSources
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
import dev.tarkan.titlemanager.engine.placeholder.Literal
import dev.tarkan.titlemanager.engine.placeholder.Variable
import dev.tarkan.titlemanager.minecraft.authoring.DesignValidator
import dev.tarkan.titlemanager.minecraft.authoring.Diagnostic
import dev.tarkan.titlemanager.minecraft.authoring.Severity
import dev.tarkan.titlemanager.minecraft.authoring.SourceException
import dev.tarkan.titlemanager.minecraft.authoring.SourceLocation
import dev.tarkan.titlemanager.minecraft.authoring.Stage
import dev.tarkan.titlemanager.minecraft.authoring.requirement
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import dev.tarkan.titlemanager.parser.IntermediaryParsedAnimationLine
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.animation.AnimationParser
import dev.tarkan.titlemanager.text.InlineObject
import dev.tarkan.titlemanager.time.Timing
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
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
    @Transient val diagnostics: MutableList<Diagnostic> = mutableListOf(),
    val errors: MutableList<String> = mutableListOf(),
    val warnings: MutableList<String> = mutableListOf(),
    val runtimeChecks: MutableList<String> = mutableListOf(),
    var sidebarConversion: SidebarConversion? = null,
    var announcementConversion: AnnouncementConversion? = null,
    var welcomeConversion: WelcomeConversion? = null,
    var textConversion: TextConversion? = null,
    var placeholderConversion: TextConversion? = null,
)

private fun ValidationReport.record(finding: Diagnostic, display: String = finding.message) {
    diagnostics.add(finding)
    when (finding.severity) {
        Severity.ERROR -> errors += display
        Severity.WARNING -> warnings += display
        Severity.UNCHECKED -> runtimeChecks += display
    }
}

private fun ValidationReport.platform(name: String, level: SupportLevel, message: String, file: String = "") {
    requirement(Stage.PLATFORM, name, Support(level, message), SourceLocation(file, "", null, null))?.let { record(it) }
}

private fun ValidationReport.warning(message: String) {
    record(Diagnostic("configuration.warning", Stage.SEMANTIC, Severity.WARNING, SourceLocation("", "", null, null), "configuration", message, null))
}

internal fun invocationError(error: String) = ValidationReport(exitCode = 2).apply {
    record(Diagnostic("invocation.invalid", Stage.STRUCTURAL, Severity.ERROR, SourceLocation("", "", null, null), "cli", error, null))
}

/** Runs the same offline checks for the packaged CLI and Viewer, leaving the candidate untouched. */
fun validateOffline(candidate: Path, evidence: Map<String, String> = emptyMap()): ValidationReport = runOffline(candidate, evidence, emptySet())

/** Preview by default. Only an explicit apply may replace the selected Sidebar file. */
fun convertSidebarOffline(candidate: Path, evidence: Map<String, String> = emptyMap(), apply: Boolean = false): ValidationReport = runOffline(candidate, evidence, setOf(Conversion.SIDEBAR), apply)

fun convertAnnouncementsOffline(candidate: Path, evidence: Map<String, String> = emptyMap(), apply: Boolean = false): ValidationReport = runOffline(candidate, evidence, setOf(Conversion.ANNOUNCEMENTS), apply)

fun convertWelcomeOffline(candidate: Path, evidence: Map<String, String> = emptyMap(), apply: Boolean = false): ValidationReport = runOffline(candidate, evidence, setOf(Conversion.WELCOME), apply)

fun convertTextOffline(candidate: Path, evidence: Map<String, String> = emptyMap(), apply: Boolean = false): ValidationReport = runOffline(candidate, evidence, setOf(Conversion.TEXT), apply)

internal enum class Conversion(val option: String) {
    TEXT("text-format"),
    PLACEHOLDERS("placeholders"),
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
    } catch (failure: ConfigurationException) {
        val at = SourceLocation("", "", null, null)
        report.record(Diagnostic("configuration.invalid", Stage.SEMANTIC, Severity.ERROR, at, "configuration", failure.message.orEmpty(), null))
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
        for (name in ConfigurationFiles.acceptedNames) {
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
        val resources = ConfigurationResourceProvider { ConfigurationManager::class.java.classLoader.getResourceAsStream(it) }
        val staged = StagedConfiguration(copy, resources, report, conversions)
        val config = staged.config
        config.warnings.forEach(report::warning)
        config.retiredWarnings().forEach(report::warning)
        config.extensionDiagnostics.forEach { report.record(it, "${it.location}: ${it.message}") }
        // The plugin only checks for script files. Never copy or open their contents.
        legacyScriptWarning(candidate)?.let(report::warning)
        report.checkPlatform(config)
        report.checkRuntime(config, copy, resources)
        if (report.errors.isEmpty()) staged.finish(candidate, apply)
    } catch (failure: ConfigurationLoadException) {
        report.record(failure.diagnostic(), failure.message.orEmpty())
    } finally {
        copy.toFile().deleteRecursively()
        Runtime.getRuntime().removeShutdownHook(cleanup)
    }
}

private class StagedConfiguration(
    private val copy: Path,
    private val resources: ConfigurationResourceProvider,
    private val report: ValidationReport,
    private val conversions: Set<Conversion>,
) {
    // Only convert a user-supplied 3.x file, never defaults or a staged 2.x migration.
    private val welcomeFile = ConfigurationFiles.WELCOME_CONFIGURATION_FILE_NAME
    private val supplied = if (conversions.isEmpty()) {
        emptySet()
    } else {
        copy.listDirectoryEntries("*.yml")
            .filter { !it.isEmptyConfiguration() }.map { it.name }.toSet()
    }
    private val assets = if (Conversion.PLACEHOLDERS in conversions) {
        val folder = copy.resolve(DefaultAnimationFiles.ANIMATIONS_DIRECTORY_NAME)
        if (folder.isDirectory()) folder.listDirectoryEntries("*.txt").map { "animations/${it.name}" } else emptyList()
    } else {
        emptyList()
    }
    private val split = if (Conversion.WELCOME in conversions && welcomeFile !in supplied) splitWelcomeSources(copy) else null
    var config = ConfigurationManager(resources, copy)
        private set
    private val boardFile = config.sidebarFile
    private val newsFile = config.announcementsFile
    private val inputs = when {
        Conversion.PLACEHOLDERS in conversions -> config.featureFormats().keys + config.placeholderFile + ConfigurationFiles.ICONS_CONFIGURATION_FILE_NAME
        Conversion.TEXT in conversions -> config.featureFormats().keys
        else -> setOf(boardFile, newsFile)
    }
    private val originals = (inputs.intersect(supplied) + assets).associateWith { copy.resolve(it).readText() }
    private val structural = mutableMapOf<String, String>()
    private val sidebar = if (Conversion.SIDEBAR in conversions) {
        originals[boardFile]?.let { convertSidebar(it, config.scoreboardConfiguration, boardFile) }
    } else {
        null
    }
    private val text: Map<String, String>

    init {
        if (Conversion.PLACEHOLDERS in conversions) structural.putAll(convertPlaceholders(originals, config.placeholderFile))
        if (sidebar != null) structural[boardFile] = sidebar.proposed
        if (split != null) {
            structural[welcomeFile] = convertWelcome(config, split)
            val note = "welcome.yml: Conversion preserves each configured delay. " +
                "In the bundled Nether example at 20 TPS, the Title and Actionbar " +
                "start on tick 20 both before and after conversion. Entering from another world shows only the Title. " +
                "With both fades at zero, a static Title loses the split renderer's extra 20 ticks of stay."
            report.warning(note)
        }
        if (Conversion.ANNOUNCEMENTS in conversions && newsFile in originals && config.announcerConfiguration.announcements.isNotEmpty()) {
            try {
                structural[newsFile] = convertAnnouncements(originals.getValue(newsFile), config.announcerConfiguration)
            } catch (failure: Exception) {
                throw ConfigurationLoadException(newsFile, failure)
            }
            val note = "$newsFile: At 20 TPS both interval: 60 and interval: 60s take one minute. " +
                "At 10 TPS the legacy interval takes 120 seconds. The converted interval takes 60 seconds, " +
                "subject to the next server update. Title phases still count ticks."
            report.warning(note)
        }
        reload(structural)
        text = if (Conversion.TEXT in conversions) {
            val assets = copy.resolve(DefaultAnimationFiles.ANIMATIONS_DIRECTORY_NAME)
            val files = if (assets.isDirectory()) assets.listDirectoryEntries("*.txt") else emptyList()
            convertText(originals + structural, config, files, report::warning)
        } else {
            emptyMap()
        }
        reload(text)
    }

    private fun reload(changes: Map<String, String>) {
        if (changes.isEmpty()) return
        for ((name, value) in changes) copy.resolve(name).writeText(value)
        config = ConfigurationManager(resources, copy)
    }

    fun finish(candidate: Path, apply: Boolean) {
        // Stages can touch the same file. Only install its final, validated contents.
        val changes = structural + text
        if (apply) install(candidate, changes)
        if (split != null) report.welcomeConversion = WelcomeConversion(changes.getValue(welcomeFile), apply)
        if (sidebar != null) report.sidebarConversion = sidebar.copy(proposed = changes.getValue(boardFile), applied = apply)
        if (Conversion.PLACEHOLDERS in conversions && changes.isNotEmpty()) report.placeholderConversion = TextConversion(changes, apply)
        if (Conversion.ANNOUNCEMENTS in conversions && newsFile in structural) report.announcementConversion = AnnouncementConversion(changes.getValue(newsFile), apply, newsFile)
        if (text.isNotEmpty()) report.textConversion = TextConversion(text, apply)
    }

    private fun install(candidate: Path, changes: Map<String, String>) {
        for ((name, value) in changes) {
            if (name == welcomeFile && split != null) {
                writeWelcome(candidate, split, value)
            } else {
                try {
                    candidate.resolve(name).replaceValidated(originals.getValue(name), value, backup = Conversion.PLACEHOLDERS in conversions || name == boardFile || name == newsFile || name == welcomeFile)
                } catch (failure: Exception) {
                    throw ConfigurationLoadException(name, failure)
                }
            }
        }
    }
}

private fun ValidationReport.checkPlatform(config: ConfigurationManager) {
    val version = assumptions.getValue("server-version")
    checkGraphics(config, version)
    if (config.shadowSources.isNotEmpty()) {
        if (version != UNKNOWN && !ComponentSupport(version).nativeShadows) {
            for (path in config.shadowSources) {
                val message = "$path: Minecraft $version uses the default shadow. " +
                    "Shadow overrides require 1.21.4 or newer. Text and supported colours remain visible."
                platform("shadow", SupportLevel.DEGRADED, message, path)
            }
        } else {
            platform("shadow", SupportLevel.UNKNOWN, "Check the adapter for shadow support on each display and verify server and client versions are 1.21.4 or newer.")
        }
    }
    checkBossBars(config, version)
    if (config.advancedConfiguration.usingConfig) {
        when {
            version == UNKNOWN -> platform("rgb", SupportLevel.UNKNOWN, "Confirm the Server version and its RGB color support.")
            usesLegacyColors(version) -> platform("rgb", SupportLevel.DEGRADED, "Minecraft $version lacks RGB colors. TitleManager maps RGB text and gradients to the nearest legacy colors.")
        }
    }
}

private fun ValidationReport.checkBossBars(config: ConfigurationManager, version: String) {
    val bars = config.bossBarsConfiguration
    if (!bars.acceptsRequests) return
    if (!bars.automatic && config.allBossBarDisplays.none { it.bar.enabled && it.bar.type != BossBarType.PERSISTENT }) return
    val support = if (version == "1.8" || version.startsWith("1.8.")) {
        val welcome = if (config.welcomes?.enabledMessages.orEmpty().any { it.bossBar != null }) {
            " Other enabled displays in welcome.yml remain available."
        } else {
            ""
        }
        Support(SupportLevel.UNAVAILABLE, "boss-bars.yml: Minecraft $version skips Boss bars. Native Boss bars require Minecraft 1.9+.$welcome")
    } else {
        Support(SupportLevel.UNKNOWN, "boss-bars.yml: Check for boss-bar=available in /tm diagnostics.")
    }
    bars.design.delivery(support)?.let { record(it) }
}

private fun ValidationReport.checkRuntime(config: ConfigurationManager, copy: Path, resources: ConfigurationResourceProvider) {
    fun available(key: String) = when (assumptions.getValue(key)) {
        RuntimeCapabilityStatus.AVAILABLE -> true
        RuntimeCapabilityStatus.UNAVAILABLE -> false
        else -> null
    }
    val validator = RuntimeConfigurationValidator(available("vault-economy"), available("vault-groups"))
    validator.inspect(config) { name ->
        assumptions.getValue(name).takeUnless { it == UNKNOWN }?.let { DiagnosticsStatus(name, it, "supplied") }
    }.forEach { record(it) }
    val folder = DefaultAnimationFiles.copyMissingTo(copy, resources::openResource, config.advancedConfiguration.textFormat == TextFormat.LEGACY)
    validateAnimations(config, folder.listDirectoryEntries("*.txt"), validator)
    val reminder = "Verify live placeholder values and HUD appearance in game."
    record(Diagnostic("display.unchecked", Stage.LIVE, Severity.UNCHECKED, SourceLocation("", "", null, null), "display", reminder, null))
}

private fun ConfigurationLoadException.diagnostic(): Diagnostic {
    (cause as? SourceException)?.let { return it.diagnostic }
    val location = SourceLocation(fileName, "", null, null)
    return Diagnostic("source.invalid", Stage.STRUCTURAL, Severity.ERROR, location, fileName, message.orEmpty(), null)
}

private fun copyInput(file: Path, destination: Path) {
    if (!file.isRegularFile(NOFOLLOW_LINKS)) throw IOException("Expected a regular file: $file")
    file.copyTo(destination.resolve(file.name))
}

private fun ValidationReport.validateAnimations(
    config: ConfigurationManager,
    files: List<Path>,
    validator: RuntimeConfigurationValidator,
) {
    val design = DesignValidator().providers { validator.inspectPlaceholders(config, it) }
    for (file in files) design.animation("animations/${file.name}", file.readText())
    val active = validator.configuredTextValues(config)
    val findings = design.expressions(active.map { it.source() })
    for (finding in findings) {
        val location = finding.location
        if (finding.stage == Stage.SEMANTIC && finding.code != "placeholder.invalid") {
            record(finding, "${location.name}: ${location.path}: ${finding.message}")
        } else {
            record(finding)
        }
    }
    if (findings.any { it.stage == Stage.SEMANTIC && it.severity == Severity.ERROR }) return

    val lines = IntermediaryParser(50u)
    lateinit var parser: AnimationParser<PlayerContext>
    val registry = checkAnimation("animations/") {
        animationPlaceholders(config.gradientsConfiguration, files.animationSources(), lines) { parser }
    }
    parser = AnimationParser(variablePlaceholders(config, onWarning = ::warning), registry)
    for (file in files) {
        checkAnimation("animations/${file.name}") { registry[file.nameWithoutExtension]!!.compile(null) }
    }
    for ((file, setting, value) in active) {
        checkAnimation("$file: $setting") { parser.parseAnimation(lines.parseLine(value)) }
    }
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
        val source = fixedIdentifier(icon.sprite ?: requireNotNull(icon.head), aliases, names, config.placeholderFile)
        val invalid = source != null && when {
            icon.head != null -> !validHeadSource(source)
            else -> !validSpriteKey(source)
        }
        if (invalid) {
            val message = "$path: Invalid $slot identifier after substitution. Check ${names.joinToString()}."
            record(Diagnostic("graphic.invalid", Stage.SEMANTIC, Severity.ERROR, SourceLocation("", path, null, null), slot, message, null))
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
            platform("graphics", SupportLevel.DEGRADED, "$path: Minecraft $version cannot display inline graphics. $alternative Native objects require 1.21.9 or newer.", field)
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
                    warning("$path: Vanilla $sprite uses $expected on Minecraft $version. Keeping $atlas. Omit the atlas for automatic selection.")
                }
                "Verify $sprite in the client's resource pack."
            }
        }
        platform("graphics", SupportLevel.UNKNOWN, "$path: $check Confirm client and adapter support for inline objects (Minecraft 1.21.9+).", field)
    }
}

// Only literal aliases can be checked without evaluating player data or invoking providers.
private fun fixedIdentifier(
    template: String,
    aliases: Map<String, Map.Entry<String, String>>,
    sources: MutableSet<String>,
    aliasFile: String,
): String? {
    if ('%' !in template) return template
    return buildString {
        for (part in IntermediaryParsedAnimationLine(Timing.default, template).parseVariables()) {
            when (part) {
                is Literal -> append(part.text)

                is Variable -> {
                    if (part.data != null) return null
                    val alias = aliases[part.id.lowercase()] ?: return null
                    if (alias.value.any { it in "%§<&" }) return null
                    sources += "$aliasFile: aliases.${alias.key}"
                    append(alias.value)
                }

                else -> return null
            }
        }
    }.takeUnless { '%' in it }
}
