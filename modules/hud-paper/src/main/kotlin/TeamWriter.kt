package dev.tarkan.titlemanager.simulation

import io.netty.buffer.ByteBufUtil
import io.netty.buffer.Unpooled
import net.minecraft.ChatFormatting
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.world.scores.PlayerTeam
import net.minecraft.world.scores.Team

/** Reproduce the changed team parameters for the default teams used by Bukkit sidebars.
 * Keep CraftScoreboard's converted components and the network NBT writer. */
object TeamWriter {
    @JvmStatic
    fun write(team: PlayerTeam, mode: Int, optionalColor: Boolean): ByteArray {
        require(mode == 0 || mode == 2)
        require(team.nameTagVisibility == Team.Visibility.ALWAYS && team.collisionRule == Team.CollisionRule.ALWAYS)
        require(team.color == ChatFormatting.RESET)
        val buffer = FriendlyByteBuf(Unpooled.buffer())
        try {
            buffer.writeUtf(team.name)
            buffer.writeByte(mode)
            buffer.writeComponent(team.displayName)
            if (optionalColor) {
                buffer.writeComponent(team.playerPrefix)
                buffer.writeComponent(team.playerSuffix)
                buffer.writeVarInt(0) // visibility
                buffer.writeVarInt(0) // collision
                buffer.writeBoolean(false)
                buffer.writeByte(team.packOptions())
            } else {
                buffer.writeByte(team.packOptions())
                buffer.writeVarInt(0)
                buffer.writeVarInt(0)
                buffer.writeVarInt(team.color.ordinal)
                buffer.writeComponent(team.playerPrefix)
                buffer.writeComponent(team.playerSuffix)
            }
            if (mode == 0) {
                buffer.writeVarInt(team.players.size)
                team.players.forEach { buffer.writeUtf(it) }
            }
            return ByteBufUtil.getBytes(buffer)
        } finally {
            buffer.release()
        }
    }
}
