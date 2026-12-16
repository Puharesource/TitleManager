package net.minecraft.server.network

import net.minecraft.network.protocol.Packet

class ServerGamePacketListenerImpl(private val deliver: (Packet<*>) -> Unit) {
    fun send(packet: Packet<*>) {
        deliver(packet)
    }
}
