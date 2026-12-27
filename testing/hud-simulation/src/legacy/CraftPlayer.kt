package org.bukkit.craftbukkit.${revision}.entity

import com.mojang.authlib.GameProfile
import dev.tarkan.titlemanager.hud.Packet
import dev.tarkan.titlemanager.simulation.PlayerInfo
import dev.tarkan.titlemanager.simulation.SimulatedPlayer
import dev.tarkan.titlemanager.simulation.SpigotPlayer
import net.minecraft.server.${revision}.EntityPlayer
import net.minecraft.server.${revision}.PacketPlayOutPlayerInfo
import net.minecraft.server.${revision}.${infoScope}EnumPlayerInfoAction
import net.minecraft.server.${revision}.PlayerConnection
import net.minecraft.server.${revision}.${gameModeScope}EnumGamemode
import net.minecraft.server.${revision}.${infoScope}PlayerInfoData
import org.mockbukkit.mockbukkit.ServerMock

// Binary boundary used by the unmodified Spigot adapter.
class CraftPlayer(server: ServerMock, name: String, send: (Packet) -> Unit) : SpigotPlayer(server, name, send) {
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
        val entries = field.get(packet) as MutableList<PlayerInfoData>
        entries.add(${infoConstructor}GameProfile(subject.uniqueId, subject.name), subject.ping, EnumGamemode.SURVIVAL, null))
        handle.playerConnection.sendPacket(packet)
    }

    val handle = EntityPlayer(PlayerConnection { id, payload ->
        deliver(Packet(server.scheduler.currentTick, this.name, id, payload))
    }) { absorptionAmount.toFloat() }
}
