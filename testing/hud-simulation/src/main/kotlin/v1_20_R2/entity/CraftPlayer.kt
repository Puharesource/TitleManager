// The adapter expects this exact versioned CraftBukkit package.
@file:Suppress("ktlint:standard:package-name")

package org.bukkit.craftbukkit.v1_20_R2.entity

import dev.tarkan.titlemanager.hud.Packet
import net.minecraft.server.level.ServerPlayer
import net.minecraft.server.network.ServerGamePacketListenerImpl
import org.bukkit.craftbukkit.v1_20_R3.ModernPlayer
import org.mockbukkit.mockbukkit.ServerMock

class CraftPlayer(server: ServerMock, name: String, deliver: (Packet) -> Unit) : ModernPlayer(server, name, deliver) {
    val handle = ServerPlayer(ServerGamePacketListenerImpl { sendDirect(it) })
}
