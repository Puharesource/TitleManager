package dev.tarkan.titlemanager.bukkit.storage

import java.nio.file.Files
import java.nio.file.Path
import java.util.Arrays

// Backups can include large SQLite snapshots. Compare incrementally even on Java 11.
internal fun sameContents(source: Path, backup: Path): Boolean {
    if (Files.size(source) != Files.size(backup)) return false
    Files.newInputStream(source).use { left ->
        Files.newInputStream(backup).use { right ->
            val a = ByteArray(DEFAULT_BUFFER_SIZE)
            val b = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = left.readNBytes(a, 0, a.size)
                if (right.readNBytes(b, 0, b.size) != count || !Arrays.equals(a, 0, count, b, 0, count)) return false
                if (count < a.size) return true
            }
        }
    }
}
