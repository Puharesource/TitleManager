package dev.tarkan.titlemanager.hud

import dev.tarkan.titlemanager.text.RichText

data class BossBar(
    val id: String,
    val text: String,
    val progress: Float,
    val color: String,
    val style: String,
    val effects: BossBarEffects,
) {
    var richText: RichText? = null
        internal set
}

data class BossBarEffects(val darkenSky: Boolean = false, val playMusic: Boolean = false, val fog: Boolean = false)

sealed interface BossBarPacket : HudPacket {
    val id: String
    data class Add(val bar: BossBar) : BossBarPacket {
        override val id get() = bar.id
    }
    data class Remove(override val id: String) : BossBarPacket
    data class Title(override val id: String, val text: String) : BossBarPacket {
        var richText: RichText? = null
            internal set
    }
    data class Style(override val id: String, val color: String, val style: String) : BossBarPacket
    data class Effects(override val id: String, val effects: BossBarEffects) : BossBarPacket
    data class Progress(override val id: String, val progress: Float) : BossBarPacket
}

internal class BossBars {
    private val bars = linkedMapOf<String, BossBar>()
    val visible get() = bars.values.toList()
    val effects get() = BossBarEffects(
        bars.values.any { it.effects.darkenSky },
        bars.values.any { it.effects.playMusic },
        bars.values.any { it.effects.fog },
    )

    private inline fun update(id: String, change: BossBar.() -> BossBar) {
        val old = bars.getValue(id)
        bars[id] = old.change().apply { richText = old.richText }
    }

    fun apply(packet: BossBarPacket) {
        val id = packet.id
        when (packet) {
            is BossBarPacket.Add -> bars[id] = packet.bar
            is BossBarPacket.Remove -> bars.remove(id)
            is BossBarPacket.Progress -> update(id) { copy(progress = packet.progress) }
            is BossBarPacket.Title -> bars[id] = bars.getValue(id).copy(text = packet.text).apply { richText = packet.richText }
            is BossBarPacket.Style -> update(id) { copy(color = packet.color, style = packet.style) }
            is BossBarPacket.Effects -> update(id) { copy(effects = packet.effects) }
        }
    }
}

private val barColors = listOf("PINK", "BLUE", "RED", "GREEN", "YELLOW", "PURPLE", "WHITE")
private val barStyles = listOf("SOLID", "SEGMENTED_6", "SEGMENTED_10", "SEGMENTED_12", "SEGMENTED_20")

internal fun Payload.bossBarPacket(version: String, packetId: Int): BossBarPacket? {
    val wire = paperProtocols[version]
    val expected = wire?.bossBar ?: when (version) {
        "1.8", "1.8.3", "1.8.8" -> return null
        "1.15.2", "1.17.1" -> 0x0d
        else -> if (legacyHud(version) != null) 0x0c else return null
    }
    if (packetId != expected) return null
    val nbt = wire?.nbt == true
    fun effects(): BossBarEffects {
        val flags = byte()
        val fog = when (version) {
            "1.9", "1.9.4", "1.10.2", "1.11.2", "1.12.2", "1.13" -> 2
            else -> 4
        }
        return BossBarEffects(flags and 1 != 0, flags and 2 != 0, flags and fog != 0)
    }
    val id = ByteArray(16) { byte().toByte() }.toHexString()
    return when (val action = varInt()) {
        0 -> {
            val text = readText(nbt)
            val progress = Float.fromBits(int())

            BossBarPacket.Add(BossBar(id, text.text, progress, barColors[varInt()], barStyles[varInt()], effects()).apply { richText = text.rich })
        }

        1 -> BossBarPacket.Remove(id)

        2 -> BossBarPacket.Progress(id, Float.fromBits(int()))

        3 -> readText(nbt).let { BossBarPacket.Title(id, it.text).apply { richText = it.rich } }

        4 -> BossBarPacket.Style(id, barColors[varInt()], barStyles[varInt()])

        5 -> BossBarPacket.Effects(id, effects())

        else -> error("Unknown Boss bar action $action")
    }.also { requireEnd() }
}
