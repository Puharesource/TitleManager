package dev.tarkan.titlemanager.bukkit.storage

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.writeText

internal fun Path.replaceTextAtomically(text: String) {
    val temp = Files.createTempFile(parent, "$fileName-", ".tmp")
    try {
        temp.writeText(text)
        Files.move(temp, this, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } finally {
        Files.deleteIfExists(temp)
    }
}
