package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.paperProtocols
import org.bukkit.craftbukkit.v1_17_R1.Spigot17Server
import org.bukkit.craftbukkit.v1_20_R2.JsonServer
import org.bukkit.craftbukkit.v1_20_R3.ModernServer

class TitleTarget(
    val version: String,
    private val createServer: () -> SimulatedServer
) {
    val release = releases.single { it.version == version }
    val automatic = release.automatic
    val adapters = listOfNotNull(automatic, release.direct.takeUnless { version == "1.20.2" }).distinct()

    internal fun server(adapter: String?): SimulatedServer {
        require(adapter == null || adapter in adapters) {
            "$version cannot run $adapter. Compatible adapters: ${adapters.joinToString()}"
        }
        return createServer().also { it.adapter = adapter }
    }
}

val titleTargets = listOf(
    TitleTarget("1.8") { org.bukkit.craftbukkit.v1_8_R1.LegacyServer() },
    TitleTarget("1.8.3") { org.bukkit.craftbukkit.v1_8_R2.LegacyServer() },
    TitleTarget("1.8.8") { org.bukkit.craftbukkit.v1_8_R3.LegacyServer() },
    TitleTarget("1.9") { org.bukkit.craftbukkit.v1_9_R1.LegacyServer() },
    TitleTarget("1.9.4") { org.bukkit.craftbukkit.v1_9_R2.LegacyServer() },
    TitleTarget("1.10.2") { org.bukkit.craftbukkit.v1_10_R1.LegacyServer() },
    TitleTarget("1.11.2") { org.bukkit.craftbukkit.v1_11_R1.LegacyServer() },
    TitleTarget("1.12.2") { org.bukkit.craftbukkit.v1_12_R1.LegacyServer() },
    TitleTarget("1.13") { org.bukkit.craftbukkit.v1_13_R1.LegacyServer() },
    TitleTarget("1.13.2") { org.bukkit.craftbukkit.v1_13_R2.LegacyServer() },
    TitleTarget("1.14.4") { org.bukkit.craftbukkit.v1_14_R1.LegacyServer() },
    TitleTarget("1.15.2") { org.bukkit.craftbukkit.v1_15_R1.LegacyServer() },
    TitleTarget("1.16.1") { org.bukkit.craftbukkit.v1_16_R1.LegacyServer() },
    TitleTarget("1.16.3") { org.bukkit.craftbukkit.v1_16_R2.LegacyServer() },
    TitleTarget("1.16.5") { org.bukkit.craftbukkit.v1_16_R3.LegacyServer() },
    TitleTarget("1.17.1", ::Spigot17Server),
    TitleTarget("1.18.2") { ApiServer("1.18.2") },
    TitleTarget("1.19") { ApiServer("1.19") },
    TitleTarget("1.19.2") { ApiServer("1.19.2") },
    TitleTarget("1.19.3") { ApiServer("1.19.3") },
    TitleTarget("1.20.1") { ApiServer("1.20.1") },
    TitleTarget("1.20.2", ::JsonServer),
    TitleTarget("1.20.4", ::ModernServer)
) + (paperProtocols.filterValues { it.nbt }.keys - "1.20.4").map { version -> TitleTarget(version) { ApiServer(version) } }

fun titleTarget(version: String) = requireNotNull(titleTargets.singleOrNull { it.version == version }) {
    "Unverified title target $version"
}
