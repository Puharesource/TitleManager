package dev.tarkan.titlemanager.bukkit.configuration

import kotlinx.serialization.json.Json
import kotlin.io.path.Path
import kotlin.system.exitProcess

private val json = Json { encodeDefaults = true }

fun main(args: Array<String>) {
    val report = validateArguments(args)
    if ("--json" in args) {
        println(json.encodeToString(report))
    } else {
        report.printReadable()
    }
    exitProcess(report.exitCode)
}

private fun validateArguments(args: Array<String>): ValidationReport {
    val (options, paths) = args.partition { it.startsWith("--") }
    val argument = paths.singleOrNull()?.takeUnless { it.isBlank() }
        ?: return invocationError("Supply one configuration directory.")
    val evidence = mutableMapOf<String, String>()
    for (option in options) {
        if (option == "--json") continue
        val key = option.removePrefix("--").substringBefore('=')
        if (evidence.put(key, option.substringAfter('=', "")) != null) {
            return invocationError("Duplicate option --$key.")
        }
    }
    return validateOffline(Path(argument), evidence)
}

private fun ValidationReport.printReadable() {
    when (exitCode) {
        0 -> println("Offline checks passed. Loaded configuration with bundled defaults, checked enabled settings and compiled animation files.")
        1 -> System.err.println("Invalid configuration. Correct the reported settings and validate again.")
        2 -> System.err.println("Usage: java -jar TitleManager-<version>.jar <configuration-directory> [--json] [--server-version=1.21.4] [--titles=available ...]")
    }
    if (assumptions.isNotEmpty()) println("Server and Vault assumptions: ${assumptions.entries.joinToString()}")
    errors.forEach { System.err.println("Error: $it") }
    warnings.forEach { println("Warning: $it") }
    runtimeChecks.forEach { println("Runtime check: $it") }
}
