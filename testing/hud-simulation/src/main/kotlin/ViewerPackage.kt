package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.isRenamedConfigurationFile
import dev.tarkan.titlemanager.bukkit.configuration.isSplitConfigurationFile
import dev.tarkan.titlemanager.bukkit.configuration.toJson
import dev.tarkan.titlemanager.bukkit.configuration.validateOffline
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.LocalDateTime
import java.util.Base64
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private const val MAX_FILES = 64
private const val MAX_FILE_BYTES = 64 * 1024
private const val MAX_ARCHIVE_BYTES = 256 * 1024
private const val MAX_UNPACKED_BYTES = 512 * 1024

private fun checkCount(count: Int) = require(count <= MAX_FILES) { "Include at most $MAX_FILES files." }
private fun checkArchiveSize(bytes: Int) = require(bytes <= MAX_ARCHIVE_BYTES) { "ZIP exceeds ${MAX_ARCHIVE_BYTES / 1024} KiB." }
private fun checkFileSize(path: String, bytes: Int) = require(bytes <= MAX_FILE_BYTES) { "$path exceeds ${MAX_FILE_BYTES / 1024} KiB." }

private class UnpackedSize {
    private var remaining = MAX_UNPACKED_BYTES

    fun include(path: String, data: ByteArray) {
        checkFileSize(path, data.size)
        remaining -= data.size
        require(remaining >= 0) { "Uncompressed ZIP exceeds ${MAX_UNPACKED_BYTES / 1024} KiB." }
    }
}

/** Run a fresh simulation from tab-local inputs. No archive or session identifier is retained. */
fun previewPackage(input: JsonObject): JsonObject {
    require(input["consent"] == JsonPrimitive(true)) { "Explicit consent is required to send files to the local Viewer." }
    val baseline = input.baselineFiles()
    val imported = readPackage(input.getValue("archive").jsonPrimitive.content)
    val edits = input.editedFiles()
    val changes = imported + edits
    val files = baseline + changes
    checkPackageFiles(files, baseline)
    // Drafts contain only authored changes. Do not initialize defaults or evaluate an unfinished design.
    val changed = changes.filter { (path, text) -> text != baseline[path] }
    if (input["draftOnly"] == JsonPrimitive(true)) {
        require(changed.isNotEmpty()) { "No files differ from the baseline yet." }
        return buildJsonObject { put("draft", writePackage(changed)) }
    }
    fun rejected(message: String, validation: JsonObject? = null) = buildJsonObject {
        put("error", message.take(2000))
        put("files", Json.encodeToJsonElement(files))
        if (validation != null) put("validation", validation)
    }
    for ((path, text) in files) {
        if (text.isBlank() && !isRenamedConfigurationFile(path)) return rejected("$path is empty.")
    }
    val seconds = input["seconds"]?.jsonPrimitive?.long ?: 10L
    require(seconds in 10..120) { "Choose between 10 and 120 seconds of playback." }
    fun world(key: String) = (input[key]?.jsonPrimitive?.content ?: "world").also(::checkWorld)
    val editsByTick = input.playerEdits(seconds)
    return withViewerFiles(files) { folder ->
        val version = input.getValue("version").jsonPrimitive.content
        val report = validateOffline(folder.toPath(), mapOf("server-version" to version))
        if (report.errors.isNotEmpty()) return@withViewerFiles rejected(report.errors.joinToString("\n"), report.toJson())
        // Populate missing files from the plugin, including usingConfig: true for a fresh installation.
        ConfigurationManager({ ConfigurationManager::class.java.classLoader.getResourceAsStream(it) }, folder.toPath())
        val session = ViewerSession(
            title = null, directory = folder,
            initialEnvironment = listOf(
                EnvironmentInput.Join("Alice", false, world("firstWorld")),
                EnvironmentInput.Join("Bob", true, world("returningWorld")),
            ),
            integrations = viewerProviders, initialVersion = version,
            strict = true, playbackTicks = seconds * 20, playerEdits = editsByTick,
            initialWelcome = input.welcomePreview(),
        )
        val result = session.submit(
            buildJsonObject {
                put("action", "start")
                put("tick", input.getValue("tick"))
            },
        )
        val effective = ViewerFiles(folder).read()
        // Existing installations already have unchanged assets. Never overwrite them with generated defaults.
        val export = if (baseline.isEmpty()) effective else changed
        buildJsonObject {
            result.forEach { (key, value) -> put(key, value) }
            put("validation", report.toJson())
            val warnings = listOfNotNull(result["warning"]?.jsonPrimitive?.content) + report.warnings
            if (warnings.isNotEmpty()) put("warning", warnings.distinct().joinToString("\n"))
            includeFiles(effective, changes.keys, files.keys, export)
        }
    }
}

private fun checkPackageFiles(files: Map<String, String>, baseline: Map<String, String>) {
    require(files.keys.distinctBy { it.lowercase() }.size == files.size) { "Duplicate filename with different case." }
    require((if (baseline.isEmpty()) files else baseline).keys.any { it.endsWith(".yml") }) {
        "Include the configuration YAML in your fresh package or baseline."
    }
}

private fun JsonObjectBuilder.includeFiles(
    effective: Map<String, String>,
    submitted: Set<String>,
    provided: Set<String>,
    export: Map<String, String>,
) {
    put("files", Json.encodeToJsonElement(effective))
    put("submitted", Json.encodeToJsonElement(submitted))
    put("defaults", Json.encodeToJsonElement(effective.keys - provided))
    put("exported", Json.encodeToJsonElement(export.keys))
    if (export.isNotEmpty()) {
        try {
            put("download", writePackage(export))
        } catch (error: IllegalArgumentException) {
            put("exportError", "Download unavailable. ${error.message}")
        }
    }
}

private fun JsonObject.baselineFiles(): Map<String, String> = when (this["mode"]?.jsonPrimitive?.content) {
    "fresh" -> emptyMap()

    "focused" -> readPackage(
        requireNotNull(this["baseline"]?.jsonPrimitive?.content) {
            "Select a baseline ZIP with your current TitleManager configuration."
        },
    )

    else -> error("Choose a fresh installation or focused changes.")
}

private fun JsonObject.editedFiles(): Map<String, String> {
    val draft = this["edits"]?.jsonObject.orEmpty()
    checkCount(draft.size)
    return draft.mapValues { (path, value) ->
        checkPath(path)
        val text = value.jsonPrimitive
        require(text.isString) { "$path must be text." }
        checkFileSize(path, text.content.encodeToByteArray().size)
        checkText(path, text.content)
    }
}

private fun checkWorld(name: String) {
    require(name.matches(Regex("[a-zA-Z0-9_ -]{1,64}")) && name.isNotBlank()) { "Invalid world name." }
}

private fun JsonObject.playerEdits(seconds: Long): List<TimedPlayerEdit> {
    val editsByTick = this["playerEdits"]?.let { Json.decodeFromJsonElement<List<TimedPlayerEdit>>(it) }.orEmpty()
    require(editsByTick.size <= 64) { "Use at most 64 player and integration edits per Scenario." }
    var previous = 0L
    for (edit in editsByTick) {
        val tick = edit.tick
        require(tick in previous..(seconds * 20)) { "Edits must follow the playback timeline." }
        previous = tick
        val player = edit.player
        if (player == null) {
            val responses = requireNotNull(edit.integrations)
            val names = responses.ranks.keys + responses.balances.orEmpty().keys
            require(names.all { it == "Alice" || it == "Bob" }) { "Select Alice or Bob." }
            require(responses.ranks.values.all { it.length <= 64 }) { "Rank exceeds 64 characters." }
            continue
        }
        require(player.name == "Alice" || player.name == "Bob") { "Select Alice or Bob." }
        player.world?.let(::checkWorld)
        require((player.displayName?.length ?: 0) <= 64) { "Display name exceeds 64 characters." }
        require(player.permissions.orEmpty().sumOf { it.length + 1 } <= 4096) { "Shorten the permissions list." }
    }
    return editsByTick
}

private fun writePackage(files: Map<String, String>): String {
    checkCount(files.size)
    val bytes = ByteArrayOutputStream()
    ZipOutputStream(bytes).use { zip ->
        val size = UnpackedSize()
        for ((path, text) in files) {
            val data = text.encodeToByteArray()
            size.include(path, data)
            // Avoid recording the local time of the preview in the installation files.
            zip.putNextEntry(ZipEntry(path).apply { timeLocal = LocalDateTime.of(2000, 1, 1, 0, 0) })
            zip.write(data)
            zip.closeEntry()
        }
    }
    checkArchiveSize(bytes.size())
    return Base64.getEncoder().encodeToString(bytes.toByteArray())
}

private val animationPath = Regex("""animations/[A-Za-z0-9_-]{1,80}\.txt""")
private val device = Regex("""(?i)animations/(con|prn|aux|nul|com[0-9]|lpt[0-9])\.txt""")

private fun checkPath(path: String) {
    require(isSplitConfigurationFile(path) || (animationPath.matches(path) && !device.matches(path))) {
        "Unsafe or unsupported ZIP entry: $path. Include only 3.x YAML at the root and animations/name.txt."
    }
}

private fun checkText(path: String, text: String): String {
    require('\u0000' !in text) { "$path contains binary data." }
    return text
}

private fun readPackage(encoded: String): Map<String, String> = try {
    val bytes = Base64.getDecoder().decode(encoded)
    checkArchiveSize(bytes.size)
    ZipFile.builder().setByteArray(bytes).get().use { zip ->
        buildMap {
            val size = UnpackedSize()
            val names = mutableSetOf<String>()
            for (entry in zip.entries) {
                val path = entry.name
                require(names.add(path.lowercase())) { "Duplicate ZIP entry: $path" }
                checkCount(names.size)
                require(!entry.isUnixSymlink && zip.canReadEntryData(entry)) { "Unsafe ZIP entry: $path" }
                if (path == "animations/") continue
                checkPath(path)
                require(entry.method in listOf(0, 8)) { "Use a stored or deflated ZIP." }
                val data = zip.getInputStream(entry).use { it.readNBytes(MAX_FILE_BYTES + 1) }
                size.include(path, data)
                require(data.size.toLong() == entry.size && CRC32().apply { update(data) }.value == entry.crc) {
                    "Corrupt ZIP entry: $path"
                }
                put(path, checkText(path, data.decodeToString(throwOnInvalidSequence = true)))
            }
            require(isNotEmpty()) { "ZIP contains no configuration files." }
        }
    }
} catch (error: IOException) {
    throw IllegalArgumentException("Invalid ZIP or non-UTF-8 file. Check the package and try again.", error)
}
