package org.bukkit.craftbukkit.v1_8_R3.entity

import dev.tarkan.titlemanager.hud.Packet
import dev.tarkan.titlemanager.simulation.PlayerInfo
import com.mojang.authlib.GameProfile
import net.minecraft.server.v1_8_R3.PacketPlayOutPlayerInfo
import net.minecraft.server.v1_8_R3.PacketPlayOutPlayerInfo.EnumPlayerInfoAction
import net.minecraft.server.v1_8_R3.WorldSettings
import net.minecraft.server.v1_8_R3.EntityPlayer
import net.minecraft.server.v1_8_R3.PlayerConnection
import org.mockbukkit.mockbukkit.ServerMock
import dev.tarkan.titlemanager.simulation.SimulatedPlayer

// Binary boundary used by the unmodified Spigot adapter.
class CraftPlayer(server: ServerMock, name: String, send: (Packet) -> Unit) : SimulatedPlayer(server, name, send) {
    internal override fun playerInfo(action: PlayerInfo, subject: SimulatedPlayer) {
        val mode = when (action) {
            PlayerInfo.ADD -> EnumPlayerInfoAction.ADD_PLAYER
            PlayerInfo.LATENCY -> EnumPlayerInfoAction.UPDATE_LATENCY
            PlayerInfo.REMOVE -> EnumPlayerInfoAction.REMOVE_PLAYER
        }
        // Populate the packet directly since the connection fixture is not a game entity.
        val packet = PacketPlayOutPlayerInfo(mode)
        val field = packet.javaClass.getDeclaredField("b").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val entries = field.get(packet) as MutableList<PacketPlayOutPlayerInfo.PlayerInfoData>
        entries.add(packet.PlayerInfoData(GameProfile(subject.uniqueId, subject.name), subject.ping, WorldSettings.EnumGamemode.SURVIVAL, null))
        handle.playerConnection.sendPacket(packet)
    }

    val handle = EntityPlayer(PlayerConnection { id, payload ->
        deliver(Packet(server.scheduler.currentTick, this.name, id, payload))
    })
}
