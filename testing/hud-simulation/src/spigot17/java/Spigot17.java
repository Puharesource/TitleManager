package dev.tarkan.titlemanager.simulation;

import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.util.function.BiConsumer;
import net.minecraft.network.EnumProtocol;
import net.minecraft.network.PacketDataSerializer;
import net.minecraft.network.protocol.EnumProtocolDirection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.PacketPlayOutScoreboardTeam;
import net.minecraft.network.protocol.game.PacketPlayOutPlayerInfo;
import net.minecraft.network.protocol.game.PacketPlayOutPlayerListHeaderFooter;
import net.minecraft.network.chat.IChatBaseComponent;
import net.minecraft.network.chat.ChatComponentText;
import org.bukkit.craftbukkit.v1_17_R1.util.CraftChatMessage;

/** Compiled and loaded only against the isolated 1.17.1 Spigot jar. */
public final class Spigot17 {
    private final BiConsumer<Integer, byte[]> output;

    public Spigot17(BiConsumer<Integer, byte[]> output) {
        this.output = output;
    }

    public void title(String title, String subtitle, int fadeIn, int stay, int fadeOut) {
        send(new ClientboundSetTitlesAnimationPacket(fadeIn, stay, fadeOut));
        if (title != null) send(new ClientboundSetTitleTextPacket(CraftChatMessage.fromStringOrNull(title)));
        if (subtitle != null) send(new ClientboundSetSubtitleTextPacket(CraftChatMessage.fromStringOrNull(subtitle)));
    }

    public void playerInfo(int action, java.util.UUID id, String name, int latency) {
        var info = new PacketPlayOutPlayerInfo(PacketPlayOutPlayerInfo.EnumPlayerInfoAction.values()[action]);
        info.b().add(new PacketPlayOutPlayerInfo.PlayerInfoData(new com.mojang.authlib.GameProfile(id, name),
            latency, net.minecraft.world.level.EnumGamemode.values()[0], null));
        send(info);
    }

    private IChatBaseComponent listText(String text) {
        var component = CraftChatMessage.fromStringOrNull(text, true);
        return component == null ? new ChatComponentText("") : component;
    }

    public void headerFooter(String header, String footer) {
        send(new PacketPlayOutPlayerListHeaderFooter(listText(header), listText(footer)));
    }

    public void actionbar(String json) {
        var packet = new net.minecraft.network.protocol.game.PacketPlayOutChat(
            null, net.minecraft.network.chat.ChatMessageType.c, new java.util.UUID(0, 0));
        packet.components = net.md_5.bungee.chat.ComponentSerializer.parse(json);
        send(packet);
    }

    public void team(net.minecraft.world.scores.ScoreboardTeam team, int mode, String entry) {
        send(switch (mode) {
            case 1 -> PacketPlayOutScoreboardTeam.a(team);
            case 3 -> PacketPlayOutScoreboardTeam.a(team, entry, PacketPlayOutScoreboardTeam.a.a);
            default -> PacketPlayOutScoreboardTeam.a(team, mode == 0);
        });
    }

    public void send(Packet<?> packet) {
        int id = EnumProtocol.a(packet).a(EnumProtocolDirection.b, packet);
        var buffer = new PacketDataSerializer(Unpooled.buffer());
        try {
            packet.a(buffer);
            output.accept(id, ByteBufUtil.getBytes(buffer));
        } finally {
            buffer.release();
        }
    }
}
