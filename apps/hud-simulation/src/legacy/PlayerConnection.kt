package net.minecraft.server.${revision}

import dev.tarkan.titlemanager.simulation.spigot
import dev.tarkan.titlemanager.simulation.spigotId
import io.netty.buffer.ByteBufUtil
import io.netty.buffer.Unpooled

class EntityPlayer(@JvmField val playerConnection: PlayerConnection)

class PlayerConnection(private val deliver: (Int, ByteArray) -> kotlin.Unit) {
    fun sendPacket(packet: ${packetType}) {
        val id = spigotId(spigot("${version}").loadClass(packet.javaClass.name))
        val buffer = Unpooled.buffer()
        try {
            packet.b(PacketDataSerializer(buffer))
            deliver(id, ByteBufUtil.getBytes(buffer))
        } finally {
            buffer.release()
        }
    }
}
