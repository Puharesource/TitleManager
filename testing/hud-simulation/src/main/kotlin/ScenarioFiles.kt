package dev.tarkan.titlemanager.simulation

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import kotlin.io.path.createTempDirectory

/** Only editable plugin inputs cross the boundary. Never run the plugin against the source directory. */
internal class ScenarioFiles(val directory: File) {
    fun read(): Map<String, String> = buildMap {
        fun collect(folder: File, extension: String) {
            require(!Files.isSymbolicLink(folder.toPath())) { "Expected a local directory: $folder" }
            for (file in folder.listFiles().orEmpty().sortedBy { it.name }) {
                if (file.extension == extension && Files.isRegularFile(file.toPath(), NOFOLLOW_LINKS)) {
                    put(file.relativeTo(directory).invariantSeparatorsPath, file.readText())
                }
            }
        }
        collect(directory, "yml")
        collect(directory.resolve("animations"), "txt")
    }

    fun save(name: String, text: String) {
        val file = directory.resolve(name)
        val temp = Files.createTempFile(file.parentFile.toPath(), "edit-", ".tmp")
        try {
            Files.writeString(temp, text)
            Files.move(temp, file.toPath(), ATOMIC_MOVE)
        } finally {
            Files.deleteIfExists(temp)
        }
    }

    fun initialize(defaults: Map<String, String>) {
        for ((name, text) in defaults) {
            val file = directory.resolve(name)
            if (Files.exists(file.toPath(), NOFOLLOW_LINKS)) continue
            file.parentFile.mkdirs()
            if (file.createNewFile()) file.writeText(text)
        }
    }
}

internal fun <T> withScenarioFiles(inputs: Map<String, String>, run: (File) -> T): T {
    val directory = createTempDirectory("titlemanager-scenario-").toFile()
    try {
        ScenarioFiles(directory).initialize(inputs)
        return run(directory)
    } finally {
        directory.deleteRecursively()
    }
}
