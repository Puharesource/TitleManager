package net.minecraft.server.v1_8_R3

import io.netty.buffer.ByteBufUtil
import io.netty.buffer.Unpooled

class EntityPlayer(@JvmField val playerConnection: PlayerConnection)

class PlayerConnection(private val deliver: (Int, ByteArray) -> Unit) {
    fun sendPacket(packet: Packet<*>) {
        val id = EnumProtocol.PLAY.a(EnumProtocolDirection.CLIENTBOUND, packet)
        val buffer = Unpooled.buffer()
        try {
            packet.b(PacketDataSerializer(buffer))
            deliver(id, ByteBufUtil.getBytes(buffer))
        } finally {
            buffer.release()
        }
    }
}
