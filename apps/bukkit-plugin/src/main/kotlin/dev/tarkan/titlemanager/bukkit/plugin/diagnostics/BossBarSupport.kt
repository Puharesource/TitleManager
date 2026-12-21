package dev.tarkan.titlemanager.bukkit.plugin.diagnostics

import dev.tarkan.titlemanager.bukkit.diagnostics.DiagnosticsStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilityStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeServerVersion
import org.bukkit.Server

// Never resolve 1.9-only Bukkit types during plugin startup on a 1.8 server.
internal class BossBarSupport(server: Server) {
    private val version = RuntimeServerVersion.parseMinecraftVersion(server.bukkitVersion)
    private val minor = version?.takeIf { it.startsWith("1.") }?.removePrefix("1.")?.substringBefore('.')?.toIntOrNull()
    val available = minor != 8 &&
        runCatching { Class.forName("org.bukkit.boss.BossBar", false, server.javaClass.classLoader) }.isSuccess

    // The packet reader and writer both use bit 1 for music AND fog before 1.13.1.
    val linkedEffects = minor in 9..12 || version == "1.13"
    val diagnostics = if (available) {
        val detail = if (linkedEffects) "native Bukkit Boss bars, fog and music are linked" else "native Bukkit Boss bars"
        DiagnosticsStatus(RuntimeCapability.BOSS_BAR, RuntimeCapabilityStatus.AVAILABLE, detail)
    } else {
        DiagnosticsStatus(RuntimeCapability.BOSS_BAR, RuntimeCapabilityStatus.UNAVAILABLE, "requires Minecraft 1.9+ with Bukkit Boss bars")
    }
}
