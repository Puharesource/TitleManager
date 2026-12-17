package dev.tarkan.titlemanager.nms.legacy.v1_8_R1

import dev.tarkan.titlemanager.nms.legacy.LegacyDirectNmsPacketSink
import dev.tarkan.titlemanager.nms.legacy.LegacyTitleTicks
import dev.tarkan.titlemanager.nms.legacy.legacyComponentJson
import net.minecraft.server.v1_8_R1.ChatComponentText
import net.minecraft.server.v1_8_R1.IChatBaseComponent
import net.minecraft.server.v1_8_R1.ChatSerializer
import net.minecraft.server.v1_8_R1.EnumTitleAction
import net.minecraft.server.v1_8_R1.Packet
import net.minecraft.server.v1_8_R1.PacketPlayOutChat
import net.minecraft.server.v1_8_R1.PacketPlayOutPlayerListHeaderFooter
import net.minecraft.server.v1_8_R1.PacketPlayOutTitle
import org.bukkit.entity.Player
import org.bukkit.craftbukkit.v1_8_R1.entity.CraftPlayer
import java.lang.reflect.Field

object LegacyV1_8_R1RuntimeVersionModulePacketSink : LegacyDirectNmsPacketSink {
    override fun sendTitleTimes(player: Player, ticks: LegacyTitleTicks) {
        sendPacket(player, PacketPlayOutTitle(EnumTitleAction.TIMES, null, ticks.fadeIn, ticks.stay, ticks.fadeOut))
    }

    override fun sendTitle(player: Player, title: String, ticks: LegacyTitleTicks) {
        sendPacket(player, PacketPlayOutTitle(EnumTitleAction.TITLE, component(title), ticks.fadeIn, ticks.stay, ticks.fadeOut))
    }

    override fun sendSubtitle(player: Player, subtitle: String, ticks: LegacyTitleTicks) {
        sendPacket(player, PacketPlayOutTitle(EnumTitleAction.SUBTITLE, component(subtitle), ticks.fadeIn, ticks.stay, ticks.fadeOut))
    }

    override fun sendActionbar(player: Player, text: String) {
        // The 1.8 actionbar reads unformatted component text, preserving only embedded legacy codes.
        sendPacket(player, PacketPlayOutChat(ChatComponentText(text), 2.toByte()))
    }

    override fun sendPlayerListJson(player: Player, header: String, footer: String) {
        sendPacket(player, PlayerListPacketFields.packet(fromJson(header), fromJson(footer)))
    }

    private fun component(text: String): IChatBaseComponent = fromJson(legacyComponentJson(text))

    private fun fromJson(json: String): IChatBaseComponent = ChatSerializer.a(json)

    private fun sendPacket(player: Player, packet: Packet) {
        (player as CraftPlayer).handle.playerConnection.sendPacket(packet)
    }

    private object PlayerListPacketFields {
        private val headerField = packetField("a")
        private val footerField = packetField("b")

        fun packet(header: IChatBaseComponent, footer: IChatBaseComponent): PacketPlayOutPlayerListHeaderFooter {
            return PacketPlayOutPlayerListHeaderFooter().also { packet ->
                headerField.set(packet, header)
                footerField.set(packet, footer)
            }
        }

        private fun packetField(name: String): Field {
            return PacketPlayOutPlayerListHeaderFooter::class.java.getDeclaredField(name).apply { isAccessible = true }
        }
    }
}
