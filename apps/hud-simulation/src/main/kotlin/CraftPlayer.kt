package org.bukkit.craftbukkit.v1_8_R3.entity

import dev.tarkan.titlemanager.hud.Packet
import net.minecraft.server.v1_8_R3.EntityPlayer
import net.minecraft.server.v1_8_R3.PlayerConnection
import org.mockbukkit.mockbukkit.ServerMock
import org.mockbukkit.mockbukkit.entity.PlayerMock

// Binary boundary used by the unmodified Spigot adapter.
class CraftPlayer(server: ServerMock, name: String, deliver: (Packet) -> Unit) : PlayerMock(server, name, java.util.UUID.nameUUIDFromBytes("OfflinePlayer:$name".toByteArray())) {
    val handle = EntityPlayer(PlayerConnection { id, payload ->
        deliver(Packet(server.scheduler.currentTick, this.name, id, payload))
    })
}
