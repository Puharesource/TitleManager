package dev.tarkan.titlemanager.simulation

import com.mojang.authlib.GameProfile
import io.netty.buffer.ByteBufUtil
import io.netty.buffer.Unpooled
import io.papermc.paper.adventure.PaperAdventure
import java.util.EnumSet
import java.util.UUID
import java.util.function.BiConsumer
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import net.minecraft.SharedConstants
import net.minecraft.network.ConnectionProtocol
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.PacketFlow
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket
import net.minecraft.network.protocol.game.ClientboundTabListPacket
import net.minecraft.server.Bootstrap
import net.minecraft.world.level.GameType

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

    @JvmStatic
    fun playerInfo(action: String, id: UUID, name: String, ping: Int, deliver: BiConsumer<Int, ByteArray>) {
        val actions = when (action) {
            "REMOVE" -> return send(ClientboundPlayerInfoRemovePacket(listOf(id)), deliver)
            "ADD" -> EnumSet.allOf(Action::class.java)
            "LATENCY" -> EnumSet.of(Action.UPDATE_LATENCY)
            else -> error("Unknown player info action $action")
        }
        val entry = ClientboundPlayerInfoUpdatePacket.Entry(id, GameProfile(id, name), true, ping, GameType.SURVIVAL, null, null)
        send(ClientboundPlayerInfoUpdatePacket(actions, entry), deliver)
    }

    @JvmStatic
    fun headerFooter(header: String?, footer: String?, deliver: BiConsumer<Int, ByteArray>) {
        fun component(text: String?) = PaperAdventure.asVanilla(LegacyComponentSerializer.legacySection().deserialize(text.orEmpty()))
        send(ClientboundTabListPacket(component(header), component(footer)), deliver)
    }

    private fun adventure(json: String) = net.kyori.adventure.text.serializer.gson.GsonComponentSerializer.gson().deserialize(json)

    @JvmStatic
    fun rich(json: String) = PaperAdventure.asVanilla(adventure(json))

    @JvmStatic
    fun richActionbar(message: String, deliver: BiConsumer<Int, ByteArray>) {
        send(ClientboundSetActionBarTextPacket(net.minecraft.network.chat.Component.empty()).apply { `adventure$text` = adventure(message) }, deliver)
    }

    @JvmStatic
    fun richList(header: String, footer: String, deliver: BiConsumer<Int, ByteArray>) {
        send(ClientboundTabListPacket(null, null).apply {
            `adventure$header` = adventure(header)
            `adventure$footer` = adventure(footer)
        }, deliver)
    }

    @JvmStatic
    fun richTitle(title: String, subtitle: String, fadeIn: Int, stay: Int, fadeOut: Int, deliver: BiConsumer<Int, ByteArray>) {
        send(ClientboundSetTitlesAnimationPacket(fadeIn, stay, fadeOut), deliver)
        send(ClientboundSetSubtitleTextPacket(net.minecraft.network.chat.Component.empty()).apply { `adventure$text` = adventure(subtitle) }, deliver)
        send(ClientboundSetTitleTextPacket(net.minecraft.network.chat.Component.empty()).apply { `adventure$text` = adventure(title) }, deliver)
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
