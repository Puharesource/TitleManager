package org.bukkit.craftbukkit.v1_8_R3

import dev.tarkan.titlemanager.simulation.SimulatedServer

// The production selector discovers the NMS revision in the server's package.
class LegacyServer : SimulatedServer() {
    override fun getBukkitVersion() = "1.8.8-R0.1-SNAPSHOT"
}
