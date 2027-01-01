package dev.tarkan.titlemanager.bukkit.storage

import dev.tarkan.titlemanager.bukkit.diagnostics.DiagnosticsStatus
import java.util.concurrent.RejectedExecutionException

/** Per enable. Count submitted changes before coalescing, and snapshots only after commit. */
internal class SaveDiagnostics {
    private var accepted = 0L
    private var committed = 0L
    private var failed = 0L
    private val failures = mutableSetOf<String>()
    val preferences = Category("preferences")
    val welcomes = Category("Welcome history")
    val countdowns = Category("Countdowns")
    val announcements = Category("Announcement history")

    inner class Category(private val name: String) {
        inline fun enqueue(submit: () -> Unit) = synchronized(this@SaveDiagnostics) {
            try {
                submit()
                accepted += 1
            } catch (error: RejectedExecutionException) {
                recordFailure(1)
                throw error
            }
        }

        inline fun persist(count: Int = 1, write: () -> Unit) {
            // Never hold the diagnostics monitor during disk access.
            try {
                write()
                synchronized(this@SaveDiagnostics) { committed += count }
            } catch (error: Exception) {
                synchronized(this@SaveDiagnostics) { recordFailure(count) }
                throw error
            }
        }

        private fun recordFailure(count: Int) {
            failed += count
            failures += name
        }
    }

    @Synchronized
    fun snapshot(): DiagnosticsStatus {
        val detail = "accepted=$accepted, committed=$committed, failed=$failed"
        return if (failed == 0L) {
            DiagnosticsStatus("SQLite", "active", detail)
        } else {
            DiagnosticsStatus("SQLite", "degraded", "$detail in ${failures.joinToString()}. Check the server log.")
        }
    }
}
