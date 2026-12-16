package net.minecraft.server.network

import net.minecraft.network.protocol.Packet
import org.bukkit.craftbukkit.v1_20_R3.PaperRuntime
import java.util.function.BiConsumer

class ServerGamePacketListenerImpl(private val deliver: BiConsumer<Int, ByteArray>) {
    fun send(packet: Packet<*>) {
        PaperRuntime.serialize.invoke(null, packet, deliver)
    }
}
