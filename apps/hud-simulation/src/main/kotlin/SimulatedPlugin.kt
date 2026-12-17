package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeServerVersion
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeVersionModuleFactory
import dev.tarkan.titlemanager.bukkit.diagnostics.VersionModuleSelector
import dev.tarkan.titlemanager.bukkit.integration.ExternalPlaceholderIntegration
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.update.UpdateClient
import java.io.File
import org.bukkit.craftbukkit.v1_20_R3.directPaper
import java.util.ServiceLoader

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
        simulation.integrations.sendLobbyCount()
        if (inputs != null) dataFolder.copyInputsTo(inputs)
    }

    override fun coroutineExceptionHandler() = simulation.jobErrors

    override fun createAsyncDispatcher() = simulation.dispatcher

    override val elapsedTimeSource get() = simulation.elapsedTimeSource

    // Replaying the same schedule must give the same choices even if another schedule is added.
    override fun announcementSeed(scheduleId: String) = scheduleId.hashCode().toLong()

    // MockBukkit itself exposes the newest API even on a legacy target.
    override fun serverApiClassLoader(): ClassLoader = when (server) {
        is SpigotServer -> spigot(server.bukkitVersion.substringBefore('-'))
        is org.bukkit.craftbukkit.v1_17_R1.Spigot17Server -> org.bukkit.craftbukkit.v1_17_R1.Spigot17Runtime.loader
        else -> super.serverApiClassLoader()
    }

    internal var countdownCommandAccepted = false

    override fun countdownCommandSucceeded() {
        countdownCommandAccepted = true
    }

    override fun serverClock() = simulation.timeSource

    override fun createUpdateClient() = UpdateClient { "" }

    override fun createExternalPlaceholderIntegration() =
        ExternalPlaceholderIntegration(this, simulation.integrations::expand)

    private fun File.copyInputsTo(destination: File) {
        fun copyMissing(file: File) {
            val target = destination.resolve(file.relativeTo(this))
            if (file.isFile && !target.exists()) file.copyTo(target)
        }
        listFiles { file -> file.extension == "yml" }?.forEach(::copyMissing)
        resolve("animations").listFiles { file -> file.extension == "txt" }?.forEach(::copyMissing)
    }

    override fun createVersionModuleSelector(): VersionModuleSelector {
        val adapter = simulation.adapter ?: return super.createVersionModuleSelector()
        if (adapter == "bukkit-api" || adapter == "legacy-spigot-api") return VersionModuleSelector()
        val factory = ServiceLoader.load(RuntimeVersionModuleFactory::class.java, VersionModuleSelector::class.java.classLoader)
            .single { it.id == adapter }
        require(factory.isCompatible(RuntimeServerVersion.from(server)))
        val paper = directPaper(adapter) ?: return VersionModuleSelector(listOf(factory))
        val direct = paper.direct.loadClass(factory.javaClass.name)
            .getDeclaredConstructor().newInstance() as RuntimeVersionModuleFactory
        // The selector gives non-exact factories precedence over its complete Bukkit fallback.
        // Wrap only after checking the exact production factory against this server.
        return VersionModuleSelector(listOf(object : RuntimeVersionModuleFactory by direct {}))
    }
}
