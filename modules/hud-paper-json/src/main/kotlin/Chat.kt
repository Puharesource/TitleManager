package dev.tarkan.titlemanager.simulation

internal typealias CraftChatMessage = org.bukkit.craftbukkit.v1_20_R2.util.CraftChatMessage

internal fun networkBuffer() = net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer())
