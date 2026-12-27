package dev.tarkan.titlemanager.bukkit.plugin.diagnostics

import dev.tarkan.titlemanager.bukkit.diagnostics.ExactNmsRuntimeVersionModuleFactory
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilityStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeServerVersion
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeVersionModule
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeVersionModuleFactory
import dev.tarkan.titlemanager.bukkit.diagnostics.UnsupportedRuntimeVersionModule
import dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.BukkitApiRuntimeAdapter
import dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.LegacySpigotRuntimeAdapter
import dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.LegacySpigotTitleOnlyRuntimeAdapter
import dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.PaperComponents
import org.bukkit.Server
import java.util.ServiceLoader

class VersionModuleSelector(
    private val directModuleFactories: List<RuntimeVersionModuleFactory> = emptyList(),
) {
    fun select(server: Server): RuntimeVersionModule = select(server, RuntimeServerVersion.from(server))

    fun select(server: Server, serverVersion: RuntimeServerVersion) = select(server, serverVersion, PaperComponents.detect())

    internal fun select(server: Server, serverVersion: RuntimeServerVersion, paper: PaperComponents?): RuntimeVersionModule {
        val sortedFactories = directModuleFactories
            .sortedWith(compareByDescending<RuntimeVersionModuleFactory> { it.priority }.thenBy { it.id })
        val fallbackModule = createFallbackModule(server, serverVersion, paper)
        val compatibleNonNmsFactory = sortedFactories.firstOrNull { factory ->
            factory !is ExactNmsRuntimeVersionModuleFactory && factory.isCompatible(serverVersion)
        }

        if (compatibleNonNmsFactory != null) {
            return compatibleNonNmsFactory.create(server, serverVersion)
        }

        if (fallbackModule.hasAllRequiredRuntimeCapabilities()) {
            return fallbackModule
        }

        return sortedFactories
            .firstOrNull { it.isCompatible(serverVersion) }
            ?.create(server, serverVersion)
            ?: fallbackModule
    }

    private fun createFallbackModule(server: Server, serverVersion: RuntimeServerVersion, paper: PaperComponents?): RuntimeVersionModule {
        if (BukkitApiRuntimeAdapter.isCompatible(serverVersion)) {
            return BukkitApiRuntimeAdapter(server, serverVersion, paper)
        }

        if (LegacySpigotRuntimeAdapter.isCompatible(serverVersion)) {
            return LegacySpigotRuntimeAdapter(server, serverVersion)
        }

        if (LegacySpigotTitleOnlyRuntimeAdapter.isCompatible(serverVersion)) {
            return LegacySpigotTitleOnlyRuntimeAdapter(server, serverVersion)
        }

        return UnsupportedRuntimeVersionModule(
            serverVersion = serverVersion,
            reason = "no direct module selected and no compatible Bukkit/Spigot API fallback is available",
        )
    }

    private fun RuntimeVersionModule.hasAllRequiredRuntimeCapabilities(): Boolean {
        val capabilityStatuses = capabilities.associateBy { it.name }

        return REQUIRED_RUNTIME_CAPABILITIES.all { capability ->
            capabilityStatuses[capability]?.status == RuntimeCapabilityStatus.AVAILABLE
        }
    }

    companion object {
        private val REQUIRED_RUNTIME_CAPABILITIES = setOf(
            RuntimeCapability.TITLES,
            RuntimeCapability.ACTIONBAR,
            RuntimeCapability.PLAYER_LIST,
            RuntimeCapability.SIDEBAR,
        )

        fun fromServiceLoader(
            classLoader: ClassLoader = VersionModuleSelector::class.java.classLoader,
        ): VersionModuleSelector = VersionModuleSelector(
            ServiceLoader.load(RuntimeVersionModuleFactory::class.java, classLoader).toList(),
        )
    }
}
