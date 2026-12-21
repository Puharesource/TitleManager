package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.paperProtocols
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.ObjectComponent
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer
import java.util.function.BiConsumer

// Shared API profiles have no compatible packaged NMS override.
internal class ApiServer(private val version: String) : SimulatedServer() {
    override fun getBukkitVersion() = "$version-R0.1-SNAPSHOT"
}

/** Reuse Paper's CraftPlayer conversion and common payloads. The simulated roster
 * adds one listed survival player at a time with default order and hat enabled. */
internal fun playerWriter(version: String, output: BiConsumer<Int, ByteArray>): BiConsumer<Int, ByteArray> {
    val wire = paperProtocols[version] ?: return output
    val paper = paperProtocols.getValue(wire.writerVersion)
    if (wire == paper) return output
    return BiConsumer { id, payload ->
        val target = when (id) {
            paper.title -> wire.title
            paper.subtitle -> wire.subtitle
            paper.times -> wire.times
            paper.clear -> wire.clear
            paper.actionbar -> wire.actionbar
            paper.header -> wire.header
            paper.info -> wire.info
            paper.remove -> wire.remove
            else -> error("Unexpected Paper player packet $id")
        }
        val bytes = if (id == paper.info && payload.first().toInt() == 0x3f && wire.rosterFlags != 0x3f) {
            val fields = if (wire.rosterFlags == 0xff) byteArrayOf(0, 1) else byteArrayOf(0)
            (payload + fields).apply { this[0] = wire.rosterFlags.toByte() }
        } else {
            payload
        }
        output.accept(target, bytes)
    }
}

// Carry fields unknown to Paper 1.20.4 past its isolated Adventure reader.
// NetworkBuffer restores them before Paper writes NBT. The server still
// converts ordinary text, styles and children, including compact string runs.
internal fun Component.forPaperWriter(): Component {
    val shadow = shadowColor()?.value()
    val result = when {
        this is ObjectComponent -> {
            val json = GsonComponentSerializer.gson().serialize(Component.`object`(contents()))
            Component.text(json, style()).insertion("titlemanager:object:${shadow ?: ""}").shadowColor(null)
        }

        shadow != null -> insertion("titlemanager:shadow:$shadow").shadowColor(null)

        else -> this
    }
    if (children().isEmpty()) return result
    return result.children(children().map { it.forPaperWriter() })
}
