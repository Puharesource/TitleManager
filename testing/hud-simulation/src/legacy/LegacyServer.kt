package org.bukkit.craftbukkit.${revision}

import dev.tarkan.titlemanager.hud.Packet
import dev.tarkan.titlemanager.simulation.SpigotServer
import org.bukkit.craftbukkit.${revision}.entity.CraftPlayer

// The production selector discovers the NMS revision in the server's package.
class LegacyServer : SpigotServer() {
    override fun player(name: String, send: (Packet) -> Unit) = CraftPlayer(this, name, send)
    override fun getBukkitVersion() = "${version}-R0.1-SNAPSHOT"
}
