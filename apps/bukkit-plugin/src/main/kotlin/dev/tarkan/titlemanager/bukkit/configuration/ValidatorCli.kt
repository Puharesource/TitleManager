package dev.tarkan.titlemanager.bukkit.configuration

import kotlinx.serialization.json.Json
import kotlin.io.path.Path
import kotlin.system.exitProcess

private val json = Json {
    encodeDefaults = true
    explicitNulls = false
}

fun main(args: Array<String>) {
    val report = validateArguments(args)
    if ("--json" in args) {
        println(json.encodeToString(report))
    } else {
        report.printReadable(args)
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
    val welcome = evidence.remove("welcome")
    if (welcome != null) {
        if ("sidebar-rows" in evidence || "announcements" in evidence) return invocationError("Choose one conversion at a time.")
        return when (welcome) {
            "preview" -> convertWelcomeOffline(Path(argument), evidence)
            "apply" -> convertWelcomeOffline(Path(argument), evidence, apply = true)
            else -> invocationError("Use --welcome=preview or --welcome=apply.")
        }
    }
    val announcements = evidence.remove("announcements")
    if (announcements != null) {
        if ("sidebar-rows" in evidence) return invocationError("Choose one conversion at a time.")
        return when (announcements) {
            "preview" -> convertAnnouncementsOffline(Path(argument), evidence)
            "apply" -> convertAnnouncementsOffline(Path(argument), evidence, apply = true)
            else -> invocationError("Use --announcements=preview or --announcements=apply.")
        }
    }
    return when (evidence.remove("sidebar-rows")) {
        null -> validateOffline(Path(argument), evidence)
        "preview" -> convertSidebarOffline(Path(argument), evidence)
        "apply" -> convertSidebarOffline(Path(argument), evidence, apply = true)
        else -> invocationError("Use --sidebar-rows=preview or --sidebar-rows=apply.")
    }
}

private fun ValidationReport.printReadable(args: Array<String>) {
    when (exitCode) {
        0 -> println("Offline checks passed. Loaded configuration with bundled defaults, checked enabled settings and compiled animation files.")
        1 -> System.err.println("Invalid configuration. Correct the reported settings and validate again.")
        2 -> System.err.println("Usage: java -jar TitleManager-<version>.jar <configuration-directory> [--json] [--sidebar-rows=preview|apply] [--announcements=preview|apply] [--welcome=preview|apply] [--server-version=1.21.4] [--titles=available ...]")
    }
    if (assumptions.isNotEmpty()) println("Server and Vault assumptions: ${assumptions.entries.joinToString()}")
    sidebarConversion?.let {
        println(if (it.applied) "Applied scoreboard.yml" else "Proposed scoreboard.yml (preview only)")
        it.comparisons.forEach(::println)
        println(it.proposed)
    }
    if (exitCode == 0 && args.any { it.startsWith("--sidebar-rows=") } && sidebarConversion == null) println("No multiline Sidebar to convert.")
    announcementConversion?.let {
        println(if (it.applied) "Applied announcer.yml" else "Proposed announcer.yml (preview only)")
        println(it.proposed)
    }
    if (exitCode == 0 && args.any { it.startsWith("--announcements=") } && announcementConversion == null) {
        println("No legacy Announcements to convert.")
    }
    welcomeConversion?.let {
        println(if (it.applied) "Applied welcome.yml" else "Proposed welcome.yml (preview only)")
        println(it.proposed)
    }
    if (exitCode == 0 && args.any { it.startsWith("--welcome=") } && welcomeConversion == null) {
        println("No active split Welcome to convert.")
    }
    errors.forEach { System.err.println("Error: $it") }
    warnings.forEach { println("Warning: $it") }
    runtimeChecks.forEach { println("Runtime check: $it") }
}
