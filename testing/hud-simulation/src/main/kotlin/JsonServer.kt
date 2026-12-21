// The adapter expects this exact versioned CraftBukkit package.
@file:Suppress("ktlint:standard:package-name")

package org.bukkit.craftbukkit.v1_20_R2

import dev.tarkan.titlemanager.simulation.SimulatedServer

class JsonServer : SimulatedServer() {
    override fun getBukkitVersion() = "1.20.2-R0.1-SNAPSHOT"
}
