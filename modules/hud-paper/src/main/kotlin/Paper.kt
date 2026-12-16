package dev.tarkan.titlemanager.simulation

import io.netty.buffer.ByteBufUtil
import io.netty.buffer.Unpooled
import net.minecraft.SharedConstants
import net.minecraft.network.ConnectionProtocol
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.PacketFlow
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket
import net.minecraft.server.Bootstrap
import org.bukkit.craftbukkit.v1_20_R3.util.CraftChatMessage
import java.util.function.BiConsumer

object Paper {
    init {
        val config = io.papermc.paper.configuration.GlobalConfiguration()
        config.collisions = config.Collisions()
        config.collisions.enablePlayerCollisions = true
        config.javaClass.getDeclaredMethod("set", config.javaClass).apply { isAccessible = true }.invoke(null, config)
        SharedConstants.tryDetectVersion()
        // Bootstrap installs process-wide log streams. Keep the host's streams intact.
        val out = System.out
        val err = System.err
        try {
            Bootstrap.bootStrap()
        } finally {
            System.setOut(out)
            System.setErr(err)
        }
    }

    // Reproduce CraftPlayer.sendTitle's dispatch, retaining Paper's own conversion and writers.
    @JvmStatic
    fun sendTitle(title: String?, subtitle: String?, fadeIn: Int, stay: Int, fadeOut: Int, deliver: BiConsumer<Int, ByteArray>) {
        send(ClientboundSetTitlesAnimationPacket(fadeIn, stay, fadeOut), deliver)
        if (title != null) send(ClientboundSetTitleTextPacket(CraftChatMessage.fromString(title)[0]), deliver)
        if (subtitle != null) send(ClientboundSetSubtitleTextPacket(CraftChatMessage.fromString(subtitle)[0]), deliver)
    }

    @JvmStatic
    fun sendActionBar(message: String, deliver: BiConsumer<Int, ByteArray>) {
        // CraftPlayer.sendActionBar(String) discards empty input before conversion.
        if (message.isEmpty()) return
        send(ClientboundSetActionBarTextPacket(CraftChatMessage.fromStringOrNull(message)), deliver)
    }

    @JvmStatic
    fun send(packet: Packet<*>, deliver: BiConsumer<Int, ByteArray>) {
        val id = ConnectionProtocol.PLAY.codec(PacketFlow.CLIENTBOUND).packetId(packet)
        val buffer = FriendlyByteBuf(Unpooled.buffer())
        try {
            packet.write(buffer)
            deliver.accept(id, ByteBufUtil.getBytes(buffer))
        } finally {
            buffer.release()
        }
    }
}
