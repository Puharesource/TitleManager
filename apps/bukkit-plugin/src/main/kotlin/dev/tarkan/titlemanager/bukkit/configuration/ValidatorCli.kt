package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.animation.DefaultAnimationFiles
import dev.tarkan.titlemanager.bukkit.animation.animationPlaceholders
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.animation.AnimationParser
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import kotlin.io.path.*
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    val result = try {
        val argument = args.singleOrNull()?.takeUnless { it.isBlank() }
            ?: usage("Supply one configuration directory.")
        val candidate = Path(argument)
        if (!candidate.isDirectory()) usage("Configuration directory does not exist or is unreadable: $candidate")
        validateCopy(candidate.toRealPath())
        println("Offline checks passed. Loaded configuration with bundled defaults, checked enabled settings and compiled animation files.")
        0
    } catch (failure: ConfigurationException) {
        System.err.println("Invalid configuration: ${failure.message}")
        System.err.println("Correct the reported setting using the defaults for this release, then validate again.")
        1
    } catch (failure: IOException) {
        usage("Cannot read the candidate or create its temporary copy: ${failure.message}")
    }
    println("Server capabilities, Vault providers and live placeholder values remain unverified.")
    exitProcess(result)
}

private fun usage(error: String): Nothing {
    System.err.println(error)
    System.err.println("Usage: java -jar TitleManager-<version>.jar <configuration-directory>")
    exitProcess(2)
}

private fun validateCopy(candidate: Path) {
    val temp = Path(System.getProperty("java.io.tmpdir")).toRealPath()
    if (temp.startsWith(candidate)) usage("The candidate contains the temporary directory. Set -Djava.io.tmpdir to a directory outside the candidate.")
    val copy = Files.createTempDirectory("titlemanager-validator-")
    val cleanup = Thread { copy.toFile().deleteRecursively() }
    Runtime.getRuntime().addShutdownHook(cleanup)
    try {
        for (name in ConfigurationFiles.SPLIT_CONFIGURATION_FILE_NAMES + ConfigurationFiles.LEGACY_CONFIGURATION_FILE_NAME) {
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
        val config = ConfigurationManager(resources, copy)
        // The plugin only checks for script files. Never copy or open their contents.
        rejectLegacyScriptsDirectory(candidate)
        // Unknown capabilities and Vault providers cannot rule out a configuration offline.
        val validator = RuntimeConfigurationValidator(vaultEconomyAvailable = true, vaultPermissionGroupsAvailable = true)
        validator.validate(config, runtimeCapabilities = null)
        val folder = DefaultAnimationFiles.copyMissingTo(copy, resources::openResource)
        validateAnimations(config, folder.listDirectoryEntries("*.txt"), validator.configuredTextValues(config))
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
    enabledText: List<Pair<String, String>>
) {
    val lines = IntermediaryParser(50u)
    lateinit var parser: AnimationParser<Unit>
    val registry = checkAnimation("animations/") {
        animationPlaceholders(config.gradientsConfiguration, files, lines) { parser }
    }
    parser = AnimationParser(VariablePlaceholderRegistry.build {}, registry)
    for (file in files) {
        checkAnimation("animations/${file.name}") {
            registry[file.nameWithoutExtension]!!.compile(null)
        }
    }
    if (config.advancedConfiguration.usingConfig) {
        for ((setting, value) in enabledText) {
            checkAnimation(setting) {
                parser.parseAnimation(lines.parseLine(value))
            }
        }
    }
}

private fun <T> checkAnimation(location: String, compile: () -> T): T = try {
    compile()
} catch (failure: StackOverflowError) {
    throw ConfigurationException("$location: check for circular animation references.", failure)
} catch (failure: Exception) {
    throw ConfigurationException("$location: ${failure.message?.trimEnd('.')}. Check animation names, timings and gradients.", failure)
}
