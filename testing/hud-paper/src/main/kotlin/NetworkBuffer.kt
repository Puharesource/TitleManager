package dev.tarkan.titlemanager.simulation.v1p20r3

import com.google.gson.JsonParser
import com.mojang.serialization.JsonOps
import io.netty.buffer.Unpooled
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.NbtOps
import net.minecraft.nbt.Tag
import net.minecraft.network.FriendlyByteBuf

/** Restore the component fields carried by forPaperWriter before the server writes network NBT. */
internal class NetworkBuffer : FriendlyByteBuf(Unpooled.buffer()) {
    override fun writeNbt(tag: Tag?): FriendlyByteBuf {
        if (tag is CompoundTag) restoreFields(tag)
        return super.writeNbt(tag)
    }

    private fun restoreFields(tag: CompoundTag) {
        val marker = tag.getString("insertion")
        val image = marker.startsWith("titlemanager:object:")
        if (image || marker.startsWith("titlemanager:shadow:")) {
            tag.remove("insertion")
            marker.substringAfterLast(':').toIntOrNull()?.let { tag.putInt("shadow_color", it) }
        }
        if (image) {
            val json = JsonParser.parseString(tag.getString("text")).asJsonObject
            tag.remove("text")
            // UUID words must stay 32-bit even when the JSON numbers fit into bytes.
            val id = json.get("player")?.takeIf { it.isJsonObject }?.asJsonObject?.remove("id")
            tag.merge(JsonOps.INSTANCE.convertTo(NbtOps.INSTANCE, json) as CompoundTag)
            if (id != null) tag.getCompound("player").putIntArray("id", id.asJsonArray.map { it.asInt }.toIntArray())
        }
        (tag.get("extra") as? ListTag)?.forEach { if (it is CompoundTag) restoreFields(it) }
    }
}

internal fun networkBuffer(): FriendlyByteBuf = NetworkBuffer()
