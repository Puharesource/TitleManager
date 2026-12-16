package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.update.UpdateClient
import java.io.File

open class SimulatedPlugin : TitleManagerPlugin() {
    private val simulation get() = server as SimulatedServer

    override fun onEnable() {
        // MockBukkit creates and disposes a private data folder for each run.
        val inputs = simulation.dataDirectory
        inputs?.copyInputsTo(dataFolder)
        val advanced = dataFolder.resolve("advanced.yml")
        if (!advanced.exists()) advanced.writeText("usingConfig: false\n")
        super.onEnable()
        configurationFailure?.let { throw it }
        if (inputs != null) dataFolder.copyInputsTo(inputs)
    }

    override fun createAsyncDispatcher() = simulation.dispatcher

    override fun serverClock() = simulation.timeSource

    override fun createUpdateClient() = UpdateClient { "" }

    private fun File.copyInputsTo(destination: File) {
        fun copyMissing(file: File) {
            val target = destination.resolve(file.relativeTo(this))
            if (file.isFile && !target.exists()) file.copyTo(target)
        }
        listFiles { file -> file.extension == "yml" }?.forEach(::copyMissing)
        resolve("animations").listFiles { file -> file.extension == "txt" }?.forEach(::copyMissing)
    }
}
