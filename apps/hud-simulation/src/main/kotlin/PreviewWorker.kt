package dev.tarkan.titlemanager.simulation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.io.path.createTempDirectory

/** Keep even pathological YAML, animation expansion and plugin jobs out of the Viewer server. */
internal fun isolatedPreview(body: ByteArray): ByteArray {
    val directory = createTempDirectory("titlemanager-import-").toFile()
    try {
        val request = directory.resolve("request.json").apply { writeBytes(body) }
        val java = File(System.getProperty("java.home"), "bin/java")
        // On Windows the Paper classpaths can exceed the command line limit.
        val options = directory.resolve("options")
        options.printWriter().use { out ->
            fun argument(value: String) = out.println("\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
            argument("-Djava.io.tmpdir=$directory")
            for (key in System.getProperties().stringPropertyNames().filter { it.startsWith("hud.") }) {
                argument("-D$key=${System.getProperty(key)}")
            }
            argument("-cp")
            argument(System.getProperty("java.class.path"))
        }
        val process = ProcessBuilder(
            java.absolutePath,
            "-Xmx512m",
            "@${options.absolutePath}",
            "dev.tarkan.titlemanager.simulation.PreviewWorkerKt",
        )
            .directory(directory).redirectInput(request)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        val cleanup = Thread {
            process.destroyForcibly().waitFor()
            directory.deleteRecursively()
        }
        Runtime.getRuntime().addShutdownHook(cleanup)
        try {
            check(process.waitFor(45, TimeUnit.SECONDS)) { "Preview exceeded 45 seconds. Try a shorter run." }
            check(process.exitValue() == 0) { "Preview failed. Check animation sizes and circular references." }
            return directory.resolve("response.json").readBytes()
        } finally {
            if (process.isAlive) process.destroyForcibly().waitFor()
            Runtime.getRuntime().removeShutdownHook(cleanup)
        }
    } finally {
        directory.deleteRecursively()
    }
}

fun main() {
    val response = try {
        val result = previewPackage(Json.parseToJsonElement(System.`in`.bufferedReader().readText()).jsonObject)
        val data = result.toString().encodeToByteArray()
        require(data.size <= 12 * 1024 * 1024) { "Packet stream too large. Try a shorter run." }
        data
    } catch (error: Throwable) {
        buildJsonObject { put("error", error.message?.take(2000) ?: "Check package contents and animation sizes.") }
            .toString().encodeToByteArray()
    }
    File("response.json").writeBytes(response)
}
