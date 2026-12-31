package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.minecraft.authoring.Diagnostic
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.io.path.Path
import kotlin.system.exitProcess

private val json = Json {
    encodeDefaults = true
    explicitNulls = false
}

fun main(args: Array<String>) {
    val report = validateArguments(args)
    if ("--json" in args) {
        println(report.toJson())
    } else {
        report.printReadable(args)
    }
    exitProcess(report.exitCode)
}

/** Shared machine-readable report for the packaged validator and local Viewer. */
fun ValidationReport.toJson() = buildJsonObject {
    json.encodeToJsonElement(this@toJson).jsonObject.forEach { (key, value) -> put(key, value) }
    putJsonArray("diagnostics") { diagnostics.forEach { add(it.toJson()) } }
}

private fun Diagnostic.toJson() = buildJsonObject {
    put("code", code)
    put("stage", stage.name)
    put("severity", severity.name)
    put("context", context)
    put("message", message)
    correction?.let { put("correction", it) }
    putJsonObject("location") {
        put("name", location.name)
        put("path", location.path)
        location.line?.let { put("line", it) }
        location.column?.let { put("column", it) }
    }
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
    val requested = Conversion.entries.filter { it.option in evidence }
    if (requested.isEmpty()) return validateOffline(Path(argument), evidence)
    val modes = requested.map { evidence.remove(it.option) }.distinct()
    if (modes.size != 1 || modes.single() !in listOf("preview", "apply")) {
        return invocationError("Use the same mode for every conversion: --${requested.first().option}=preview or --${requested.first().option}=apply.")
    }
    if (requested.size > 1 && (Conversion.TEXT !in requested || Conversion.PLACEHOLDERS in requested)) return invocationError("Choose one conversion at a time.")
    return runOffline(Path(argument), evidence, requested.toSet(), apply = modes.single() == "apply")
}

private fun ValidationReport.printReadable(args: Array<String>) {
    when (exitCode) {
        0 -> println("Offline checks passed. Loaded configuration with bundled defaults, checked enabled settings and compiled animation files.")
        1 -> System.err.println("Invalid configuration. Correct the reported settings and validate again.")
        2 -> System.err.println("Usage: java -jar TitleManager-<version>.jar <configuration-directory> [--json] [--text-format=preview|apply] [--placeholders=preview|apply] [--sidebar-rows=preview|apply] [--announcements=preview|apply] [--welcome=preview|apply] [--server-version=1.21.4] [--titles=available ...]")
    }
    if (assumptions.isNotEmpty()) println("Server and Vault assumptions: ${assumptions.entries.joinToString()}")
    val printed = mutableSetOf<String>()
    sidebarConversion?.let {
        printed += it.fileName
        println(if (it.applied) "Applied ${it.fileName}" else "Proposed ${it.fileName} (preview only)")
        it.comparisons.forEach(::println)
        println(it.proposed)
    }
    if (exitCode == 0 && args.any { it.startsWith("--sidebar-rows=") } && sidebarConversion == null) println("No multiline Sidebar to convert.")
    announcementConversion?.let {
        printed += it.fileName
        println(if (it.applied) "Applied ${it.fileName}" else "Proposed ${it.fileName} (preview only)")
        println(it.proposed)
    }
    if (exitCode == 0 && args.any { it.startsWith("--announcements=") } && announcementConversion == null) {
        println("No legacy Announcements to convert.")
    }
    welcomeConversion?.let {
        printed += ConfigurationFiles.WELCOME_CONFIGURATION_FILE_NAME
        println(if (it.applied) "Applied welcome.yml" else "Proposed welcome.yml (preview only)")
        println(it.proposed)
    }
    if (exitCode == 0 && args.any { it.startsWith("--welcome=") } && welcomeConversion == null) {
        println("No active split Welcome to convert.")
    }
    placeholderConversion?.let {
        for ((file, source) in it.proposed) {
            println(if (it.applied) "Applied $file" else "Proposed $file (preview only)")
            println(source)
        }
    }
    if (exitCode == 0 && args.any { it.startsWith("--placeholders=") } && placeholderConversion == null) {
        println("No legacy PlaceholderAPI requests or refresh intervals to convert.")
    }
    textConversion?.let {
        val action = if (it.applied) "Converted legacy text" else "Proposed legacy text conversion"
        println("$action in ${it.proposed.keys.joinToString()}")
        for ((file, source) in it.proposed) {
            if (file in printed) continue
            println(if (it.applied) "Applied $file" else "Proposed $file (preview only)")
            println(source)
        }
    }
    if (exitCode == 0 && args.any { it.startsWith("--text-format=") } && textConversion == null) {
        println("No unambiguous legacy text to convert.")
    }
    errors.forEach { System.err.println("Error: $it") }
    warnings.forEach { println("Warning: $it") }
    runtimeChecks.forEach { println("Runtime check: $it") }
}
