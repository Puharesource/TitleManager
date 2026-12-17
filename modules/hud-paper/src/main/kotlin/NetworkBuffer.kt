package dev.tarkan.titlemanager.simulation

import io.netty.buffer.Unpooled
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.Tag
import net.minecraft.network.FriendlyByteBuf

/** Restore the style carried by forPaperWriter before the server writes network NBT. */
internal class NetworkBuffer : FriendlyByteBuf(Unpooled.buffer()) {
    override fun writeNbt(tag: Tag?): FriendlyByteBuf {
        if (tag is CompoundTag) restoreStyle(tag)
        return super.writeNbt(tag)
    }

    private fun restoreStyle(tag: CompoundTag) {
        val marker = tag.getString("insertion")
        if (marker.startsWith("titlemanager:shadow:")) {
            tag.remove("insertion")
            tag.putInt("shadow_color", marker.substringAfterLast(':').toInt())
        }
        (tag.get("extra") as? ListTag)?.forEach { if (it is CompoundTag) restoreStyle(it) }
    }
}

internal fun networkBuffer(): FriendlyByteBuf = NetworkBuffer()
