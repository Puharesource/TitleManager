package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.api.BossBarColor
import dev.tarkan.titlemanager.bukkit.api.BossBarStyle
import dev.tarkan.titlemanager.engine.placeholder.AnimationCall
import dev.tarkan.titlemanager.engine.placeholder.Variable
import dev.tarkan.titlemanager.minecraft.authoring.BossBarSource
import dev.tarkan.titlemanager.minecraft.authoring.CountdownSource
import dev.tarkan.titlemanager.minecraft.authoring.ResolvedCountdowns
import dev.tarkan.titlemanager.minecraft.authoring.SourceLocation
import dev.tarkan.titlemanager.minecraft.authoring.SourceValue
import dev.tarkan.titlemanager.minecraft.authoring.validate
import dev.tarkan.titlemanager.parser.IntermediaryParser
import java.nio.file.Path
import kotlin.io.path.name
import kotlin.io.path.readText
import dev.tarkan.titlemanager.minecraft.authoring.BossBarProgress as Progress

typealias BossBarDefinition = dev.tarkan.titlemanager.minecraft.authoring.BossBarDefinition
typealias BossBarType = dev.tarkan.titlemanager.minecraft.authoring.BossBarType
typealias WorldBossBarConfiguration = dev.tarkan.titlemanager.minecraft.authoring.WorldBossBarConfiguration

private fun emptySettings() = SourceValue.Mapping(SourceLocation("", "", null, null), emptyMap())

class BossBarsConfiguration internal constructor(
    source: BossBarSource,
    countdowns: ResolvedCountdowns,
    modern: Boolean = false,
    automaticDisplays: Boolean = true,
) {
    constructor() : this(BossBarSource(emptySettings()), CountdownSource(emptySettings()).resolve())

    val enabled = source.source.mapping()["enabled"]?.boolean() ?: false

    // Resolve only the expressions reachable through named requests when automatic bars are off.
    internal val design = if (modern && !automaticDisplays && enabled) {
        val root = source.source
        BossBarSource(SourceValue.Mapping(root.location, root.mapping() - "enabled")).resolve(countdowns, namedRequests = true)
    } else {
        source.resolve(countdowns, namedRequests = modern)
    }
    val textFormat = source.textFormat?.let { TextFormat.valueOf(it.name) }
    internal val automatic = automaticDisplays && enabled
    internal val acceptsRequests = modern || automatic
    val updateInterval = design.updateInterval
    val updateIntervalMilliseconds get() = design.updateIntervalMilliseconds
    val maxVisibleBars = design.maxVisibleBars
    val bars = design.bars
    internal val positions = bars.keys.withIndex().associate { it.value to it.index }
    internal val displays = bars.mapValues { (id, bar) -> BossBarDisplays(bar, "bars.$id") }
    internal val allDisplays get() = displays.values.flatMap { it.all }
}

internal class BossBarDisplays(bar: BossBarDefinition, path: String) {
    val base = bar.display(path)
    val followedCountdown = base.followedCountdown
    private val worlds = bar.worlds.keys.associateWith { world ->
        val display = bar.inWorld(world).display("$path.worlds.$world")
        require(display.followedCountdown == followedCountdown) {
            "${display.path}.progress.follow must preserve the bar's Countdown lifetime"
        }
        display
    }
    val all get() = worlds.values + base
    operator fun get(world: String) = worlds[world] ?: base
}

internal fun BossBarDefinition.display(path: String): BossBarPresentation {
    validate(path)
    return BossBarPresentation(path, this, progress ?: Progress(value = "100"))
}

internal fun bossBarColor(input: String) = BossBarColor.entries.find { it.name.equals(input, ignoreCase = true) }
internal fun bossBarStyle(input: String) = BossBarStyle.entries.find { it.name.equals(input.replace('-', '_'), ignoreCase = true) }

internal class BossBarPresentation(val path: String, val bar: BossBarDefinition, val progress: Progress) {
    val file = when {
        path.startsWith("bars.") -> ConfigurationFiles.BOSS_BARS_CONFIGURATION_FILE_NAME
        path.startsWith("welcome.") -> ConfigurationFiles.WELCOME_CONFIGURATION_FILE_NAME
        path.startsWith("countdowns.") -> ConfigurationFiles.COUNTDOWNS_CONFIGURATION_FILE_NAME
        else -> ConfigurationFiles.ANNOUNCER_CONFIGURATION_FILE_NAME
    }
    val followedCountdown = progress.countdown.takeIf { progress.follow }
    val sources = buildMap {
        put("text", bar.text)
        put("color", bar.color)
        put("style", bar.style)
        progress.value?.let { put("progress", it) }
        progress.current?.let { put("progress.current", it) }
        progress.max?.let { put("progress.max", it) }
    }

    // Aliases, animation files and player values can depend on the viewer.
    val sharedProgress = progress.countdown == null && listOfNotNull(progress.value, progress.current, progress.max).all { input ->
        if (!input.dynamic()) {
            true
        } else {
            val node = IntermediaryParser().parseLine(input).parse().singleOrNull() as? Variable
            node?.id?.substringBefore('|')?.lowercase() in setOf("online", "online-players", "max", "max-players")
        }
    }
    val dynamicProgress = progress.countdown != null || progress.value == "remaining" || progress.value == "elapsed" ||
        listOfNotNull(progress.value, progress.current, progress.max).any { it.dynamic() }

    private fun validFrame(field: String, input: String): Boolean {
        val number = input.toDoubleOrNull()?.takeIf(Double::isFinite)
        return when (field) {
            "color" -> bossBarColor(input) != null
            "style" -> bossBarStyle(input) != null
            "progress" -> number != null && number in 0.0..100.0
            "progress.current" -> number != null
            "progress.max" -> number != null && number > 0
            else -> true
        }
    }

    // Only a whole-property reference has a known frame type. A fragment such
    // as the number in segmented-${count} is checked after composition.
    fun validateFrames(files: Map<String, Path>, parser: IntermediaryParser, sourceFile: String) {
        for ((field, source) in sources) {
            val visited = mutableSetOf<Path>()
            fun check(input: String, location: String) {
                val reference = parser.parseLine(input).parse().singleOrNull() as? AnimationCall
                val file = reference?.let { files[it.id.lowercase()] }
                if (file != null && visited.add(file)) {
                    parser.parseText(file.readText()).forEachIndexed { index, frame ->
                        check(frame.text, "animations/${file.name}: frame ${index + 1}")
                    }
                } else if (!input.dynamic()) {
                    if (!validFrame(field, input)) throw ConfigurationException("$sourceFile: $path.$field: $location: invalid value '$input'")
                }
            }
            if (source.dynamic()) check(source, path)
        }
    }
}

internal fun String.dynamic() = "%{" in this || "${'$'}{" in this
