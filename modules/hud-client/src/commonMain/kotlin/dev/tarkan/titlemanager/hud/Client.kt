package dev.tarkan.titlemanager.hud

import kotlinx.serialization.json.Json

class Packet(val tick: Long, val recipient: String, val id: Int, val payload: ByteArray)

class Client(private val version: String) {
    var title: String? = null
        private set

    fun receive(packet: Packet) {
        val input = Payload(packet.payload)
        when (version) {
            "1.8.8" -> {
                require(packet.id == 0x45) { "Expected a 1.8.8 title packet" }
                when (val action = input.varInt()) {
                    0 -> title = input.jsonString()
                    1 -> input.jsonString() // Subtitle
                    2 -> input.timings()
                    else -> throw IllegalArgumentException("Unsupported title action $action")
                }
            }
            "1.20.4" -> when (packet.id) {
                0x63 -> title = input.component()
                0x61 -> input.component() // Subtitle
                0x64 -> input.timings()
                else -> throw IllegalArgumentException("Expected a 1.20.4 title packet")
            }
            else -> throw IllegalArgumentException("Unsupported client version $version")
        }
    }
}

private class Payload(private val bytes: ByteArray) {
    private var offset = 0

    fun jsonString(): String = Json.decodeFromString<String>(text(varInt())).also { requireEnd() }

    fun timings() {
        require(bytes.size - offset == 12) { "Expected three title timings" }
    }

    // Plain text from CraftChatMessage is either an anonymous string or a
    // compound with a text field and a list of extra strings.
    fun component(): String = when (byte()) {
        8 -> nbtString()
        10 -> {
            var text: String? = null
            val extra = StringBuilder()
            while (true) {
                val type = byte()
                if (type == 0) break
                val name = nbtString()
                when {
                    type == 8 && name == "text" -> text = nbtString()
                    type == 9 && name == "extra" -> {
                        require(byte() == 8) { "Expected a list of plain strings" }
                        val size = (byte() shl 24) or (byte() shl 16) or (byte() shl 8) or byte()
                        require(size >= 0) { "Negative list length" }
                        repeat(size) { extra.append(nbtString()) }
                    }
                    else -> throw IllegalArgumentException("Unsupported component field $name")
                }
            }
            requireNotNull(text) { "Missing component text" } + extra
        }
        else -> throw IllegalArgumentException("Expected a plain NBT component")
    }.also { requireEnd() }

    private fun requireEnd() {
        require(offset == bytes.size) { "Trailing title data" }
    }

    private fun nbtString(): String = text((byte() shl 8) or byte())

    private fun byte(): Int {
        require(offset < bytes.size) { "Truncated title packet" }
        return bytes[offset++].toInt() and 0xff
    }

    fun varInt(): Int {
        var value = 0
        for (shift in 0..28 step 7) {
            val part = byte()
            require(shift < 28 || part <= 0x0f) { "VarInt exceeds 32 bits" }
            value = value or ((part and 0x7f) shl shift)
            if (part < 0x80) return value
        }
        throw IllegalArgumentException("Invalid VarInt")
    }

    private fun text(length: Int): String {
        require(length in 0..bytes.size - offset) { "Invalid title text length" }
        val text = bytes.decodeToString(offset, offset + length, throwOnInvalidSequence = true)
        offset += length
        return text
    }
}
