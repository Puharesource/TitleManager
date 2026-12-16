package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.TitleManagerApi
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeVersionModule
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.hud.Client
import dev.tarkan.titlemanager.hud.Packet
import dev.tarkan.titlemanager.time.Timing
import org.bukkit.craftbukkit.v1_8_R3.LegacyServer
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer
import org.bukkit.craftbukkit.v1_20_R3.ModernPlayer
import org.bukkit.craftbukkit.v1_20_R3.ModernServer
import org.koin.core.context.GlobalContext
import org.mockbukkit.mockbukkit.MockBukkit

data class Trace(val version: String, val adapter: String, val packets: List<Packet>) {
    fun client(recipient: String): Client = Client(version).apply {
        packets.filter { it.recipient == recipient }.forEach(::receive)
    }
}

fun runTitle(version: String, title: String): Trace {
    val server = MockBukkit.mock(when (version) {
        "1.8.8" -> LegacyServer()
        "1.20.4" -> ModernServer()
        else -> error("Unsupported server version $version")
    })
    try {
        MockBukkit.load(TitleManagerPlugin::class.java)
        val api = checkNotNull(server.servicesManager.load(TitleManagerApi::class.java))
        val adapter = GlobalContext.get().get<RuntimeVersionModule>().id
        val packets = mutableListOf<Packet>()
        val player = when (server) {
            is LegacyServer -> CraftPlayer(server, "Alice", packets::add)
            else -> ModernPlayer(server, "Alice", packets::add)
        }
        api.showTitle(player, title, "", Timing.createStatic(2500u))
        server.awaitDeliveryTick()
        return Trace(version, adapter, packets.toList())
    } finally {
        MockBukkit.unmock()
    }
}
