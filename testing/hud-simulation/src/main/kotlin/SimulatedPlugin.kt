package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeServerVersion
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeVersionModuleFactory
import dev.tarkan.titlemanager.bukkit.integration.ExternalPlaceholderIntegration
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.VersionModuleSelector
import dev.tarkan.titlemanager.bukkit.update.UpdateClient
import org.bukkit.craftbukkit.v1_20_R3.directPaper
import java.io.File
import java.util.ServiceLoader

open class SimulatedPlugin : TitleManagerPlugin() {
    private val simulation get() = server as SimulatedServer

    override fun onEnable() {
        // MockBukkit creates and disposes a private data folder for each run.
        val inputs = simulation.dataDirectory
        inputs?.copyInputsTo(dataFolder)
        val advanced = dataFolder.resolve("advanced.yml")
        if (!advanced.exists() && !dataFolder.resolve("config.yml").exists()) advanced.writeText("usingConfig: false\n")
        observeWork()
        super.onEnable()
        configurationFailure?.let { throw it }
        simulation.integrations.sendLobbyCount()
        if (inputs != null) dataFolder.copyInputsTo(inputs)
    }

    internal fun observeWork() {
        hudObserver = simulation.work.takeIf { simulation.recordTrace }
    }

    override fun coroutineExceptionHandler() = simulation.jobErrors

    override fun createAsyncDispatcher() = simulation.dispatcher

    override fun nanoTime() = simulation.elapsedMillis * 1_000_000

    // Replaying the same schedule must give the same choices even if another schedule is added.
    override fun announcementSeed(scheduleId: String) = scheduleId.hashCode().toLong()

    // Give each history its own deterministic sequence, regardless of join order.
    override fun welcomeSeed(player: java.util.UUID, context: String) = simulation.welcome.seed xor player.mostSignificantBits xor player.leastSignificantBits xor context.hashCode().toLong()

    override val welcomeVariant get() = simulation.welcome.variant

    internal val welcomeWarnings = linkedSetOf<String>()

    override fun unavailableWelcomeVariant(variant: String, context: String) {
        welcomeWarnings += "Welcome variant '$variant' is unavailable in $context. Check the ID and eligible displays."
    }

    // MockBukkit itself exposes the newest API even on a legacy target.
    override fun serverApiClassLoader(): ClassLoader = when (server) {
        is SpigotServer -> spigot(server.bukkitVersion.substringBefore('-'))
        is org.bukkit.craftbukkit.v1_17_R1.Spigot17Server -> org.bukkit.craftbukkit.v1_17_R1.Spigot17Runtime.loader
        else -> super.serverApiClassLoader()
    }

    internal var commandAccepted = false

    override fun commandSucceeded() {
        commandAccepted = true
    }

    override fun serverClock() = simulation.timeSource

    // Use the real opt-out without touching any shared settings outside this Scenario.
    override fun sharedMetricsConfiguration() = dataFolder.resolve("bStats/config.yml").apply {
        parentFile.mkdirs()
        writeText("enabled: false")
    }.toPath()

    override fun createUpdateClient() = UpdateClient { "" }

    override fun createExternalPlaceholderIntegration() = ExternalPlaceholderIntegration(this, simulation.integrations::expand)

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
