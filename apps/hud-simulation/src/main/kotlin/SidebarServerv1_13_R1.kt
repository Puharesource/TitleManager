package org.bukkit.craftbukkit.v1_13_R1

import dev.tarkan.titlemanager.simulation.SimulatedServer

// The production selector discovers the NMS revision in the server's package.
class SidebarServer : SimulatedServer() {
    override fun getBukkitVersion() = "1.13-R0.1-SNAPSHOT"
}
