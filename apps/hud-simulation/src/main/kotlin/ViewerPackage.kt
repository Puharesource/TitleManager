package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.isSplitConfigurationFile
import dev.tarkan.titlemanager.bukkit.configuration.validateOffline
import kotlinx.serialization.json.*
import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.IOException
import java.util.Base64
import java.util.zip.CRC32

/** Run a fresh simulation from tab-local inputs. No archive or session identifier is retained. */
fun previewPackage(input: JsonObject): JsonObject {
    require(input["consent"] == JsonPrimitive(true)) { "Explicit consent is required to send files to the local Viewer." }
    val baseline = when (input["mode"]?.jsonPrimitive?.content) {
        "fresh" -> emptyMap()
        "focused" -> readPackage(requireNotNull(input["baseline"]?.jsonPrimitive?.content) {
            "Select a baseline ZIP with your current TitleManager configuration."
        })
        else -> error("Choose a fresh installation or focused changes.")
    }
    val changes = readPackage(input.getValue("archive").jsonPrimitive.content)
    val files = baseline + changes
    require(files.keys.distinctBy { it.lowercase() }.size == files.size) { "Duplicate filename with different case." }
    require((if (baseline.isEmpty()) files else baseline).keys.any { it.endsWith(".yml") }) {
        "Include the configuration YAML in your fresh package or baseline."
    }
    val seconds = input["seconds"]?.jsonPrimitive?.long ?: 10L
    require(seconds in 10..120) { "Choose between 10 and 120 seconds of playback." }
    fun world(key: String) = (input[key]?.jsonPrimitive?.content ?: "world").also {
        require(it.matches(Regex("[a-zA-Z0-9_ -]{1,64}")) && it.isNotBlank()) { "Invalid world name." }
    }
    return withViewerFiles(files) { folder ->
        val report = validateOffline(folder.toPath())
        require(report.errors.isEmpty()) { report.errors.joinToString("\n") }
        // Populate missing files from the plugin, including usingConfig: true for a fresh installation.
        ConfigurationManager({ ConfigurationManager::class.java.classLoader.getResourceAsStream(it) }, folder.toPath())
        val session = ViewerSession(
            title = null, directory = folder,
            initialEnvironment = listOf(
                EnvironmentInput.Join("Alice", false, world("firstWorld")),
                EnvironmentInput.Join("Bob", true, world("returningWorld"))
            ),
            integrations = viewerProviders, initialVersion = input.getValue("version").jsonPrimitive.content,
            strict = true, playbackTicks = seconds * 20
        )
        val result = session.submit(buildJsonObject {
            put("action", "start")
            put("tick", input.getValue("tick"))
        })
        val effective = ViewerFiles(folder).read()
        buildJsonObject {
            result.forEach { (key, value) -> put(key, value) }
            put("files", Json.encodeToJsonElement(effective))
            put("submitted", Json.encodeToJsonElement(changes.keys))
            put("defaults", Json.encodeToJsonElement(effective.keys - files.keys))
        }
    }
}

private val animationPath = Regex("""animations/[A-Za-z0-9_-]{1,80}\.txt""")
private val device = Regex("""(?i)animations/(con|prn|aux|nul|com[0-9]|lpt[0-9])\.txt""")

private fun readPackage(encoded: String): Map<String, String> = try {
    val bytes = Base64.getDecoder().decode(encoded)
    require(bytes.size <= 256 * 1024) { "Select a ZIP up to 256 KiB." }
    ZipFile.builder().setByteArray(bytes).get().use { zip ->
        buildMap {
            var remaining = 512 * 1024
            val names = mutableSetOf<String>()
            for (entry in zip.entries) {
                val path = entry.name
                require(names.add(path.lowercase())) { "Duplicate ZIP entry: $path" }
                require(names.size <= 64) { "Select a ZIP with at most 64 entries." }
                require(!entry.isUnixSymlink && zip.canReadEntryData(entry)) { "Unsafe ZIP entry: $path" }
                if (path == "animations/") continue
                require(isSplitConfigurationFile(path) ||
                    (animationPath.matches(path) && !device.matches(path))) {
                    "Unsafe or unsupported ZIP entry: $path. Include only 3.x YAML at the root and animations/name.txt."
                }
                require(entry.method in listOf(0, 8)) { "Use a stored or deflated ZIP." }
                val data = zip.getInputStream(entry).use { it.readNBytes(65537) }
                require(data.size <= 65536) { "$path exceeds 64 KiB." }
                remaining -= data.size
                require(remaining >= 0) { "Uncompressed ZIP exceeds 512 KiB." }
                require(data.size.toLong() == entry.size && CRC32().apply { update(data) }.value == entry.crc) {
                    "Corrupt ZIP entry: $path"
                }
                val text = data.decodeToString(throwOnInvalidSequence = true)
                require(text.isNotBlank() && '\u0000' !in text) { "$path is empty or contains binary data." }
                put(path, text)
            }
            require(isNotEmpty()) { "ZIP contains no configuration files." }
        }
    }
} catch (error: IOException) {
    throw IllegalArgumentException("Invalid ZIP or non-UTF-8 file. Check the package and try again.", error)
}
