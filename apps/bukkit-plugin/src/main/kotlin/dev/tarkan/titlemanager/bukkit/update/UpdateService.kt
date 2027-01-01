package dev.tarkan.titlemanager.bukkit.update

import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.configuration.ReleaseTrack
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import java.io.IOException

class UpdateService(
    private val plugin: TitleManagerPlugin,
    private val workers: Lazy<CoroutineScopeManager>,
    private val updateClient: Lazy<UpdateClient>,
) {
    // Each check owns its result. Even a transport that ignores interruption
    // can only write to its own discarded check after reconfiguration.
    private class Check {
        @Volatile var result: UpdateResult? = null
        lateinit var job: Job
    }

    private val io by lazy { Dispatchers.IO.limitedParallelism(1) }

    @Volatile private var check: Check? = null

    val enabled: Boolean get() = check != null
    val latestVersion: String? get() = check?.result?.version
    internal val availableVersion: String? get() = check?.result?.takeIf { it.available }?.version
    val isUpdateAvailable: Boolean get() = availableVersion != null

    internal fun configure(track: ReleaseTrack?) {
        val previous = check
        check = null
        previous?.job?.cancel()
        if (track == null) return

        val client = updateClient.value
        val installed = plugin.pluginVersion
        val request = Check()
        request.job = workers.value.scope.launch(io) {
            try {
                request.result = runInterruptible {
                    val sequence = TitleManagerPlugin::class.java.getResourceAsStream("/titlemanager-snapshot-sequence.txt")?.bufferedReader()?.use {
                        it.readText().trim().toLongOrNull()
                    }
                    latestRelease(client.releases(), track, installed, sequence)
                }
            } catch (exception: IOException) {
                plugin.logger.warning("Failed to check for TitleManager updates: ${exception.message}")
            }
        }
        check = request
    }
}
