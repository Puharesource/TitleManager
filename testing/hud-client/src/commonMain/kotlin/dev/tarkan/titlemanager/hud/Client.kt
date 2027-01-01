package dev.tarkan.titlemanager.hud

import dev.tarkan.titlemanager.text.RichText

class Packet(val tick: Long, val recipient: String, val id: Int, val payload: ByteArray)

sealed interface HudPacket

data class ActionbarPacket(val text: String, val position: Int?) : HudPacket {
    var richText: RichText? = null
        private set

    internal constructor(message: DecodedText, position: Int?) : this(message.text, position) {
        richText = message.rich
    }
}

sealed interface TitlePacket : HudPacket {
    data class Title(val text: String) : TitlePacket {
        // Keep the existing string constructor and equality for legacy packet assertions.
        var richText: RichText? = null
            private set

        internal constructor(message: DecodedText) : this(message.text) {
            richText = message.rich
        }
    }
    data class Subtitle(val text: String) : TitlePacket {
        var richText: RichText? = null
            private set

        internal constructor(message: DecodedText) : this(message.text) {
            richText = message.rich
        }
    }
    data class Clear(val reset: Boolean) : TitlePacket
    data class Times(val fadeIn: Int, val stay: Int, val fadeOut: Int) : TitlePacket
}

private val defaultTimes = TitlePacket.Times(10, 70, 20)

class Client(private val version: String) {
    // 1.21.3 and 1.21.4 share packet IDs, but only the latter understands shadow_color.
    private val supportsShadows = sinceMinecraft1Dot21(4)
    private val supportsObjects = sinceMinecraft1Dot21(9)

    private fun sinceMinecraft1Dot21(release: Int) = version in paperProtocols && version.split('.').let { parts ->
        val major = parts[0].toInt()
        val minor = parts[1].toInt()
        val patch = parts.getOrNull(2)?.toInt() ?: 0
        major > 1 || minor > 21 || (minor == 21 && patch >= release)
    }
    private val roster = Roster()
    var playerListOpen = false
    val playerList get() = if (playerListOpen) roster.overlay() else null

    private val bars = BossBars()
    val bossBars get() = bars.visible
    val bossBarEffects get() = bars.effects

    private val scoreboard = Scoreboard()
    val sidebar get() = scoreboard.sidebar

    private var currentActionbar: ActionbarPacket? = null
    val actionbar get() = currentActionbar?.text
    val richActionbar get() = currentActionbar?.richText

    private var actionbarExpires = 0.0
    val actionbarOpacity: Double
        get() = if (actionbar == null) 0.0 else minOf(1.0, (actionbarExpires - tick) / 20)

    private var currentTitle: TitlePacket.Title? = null
    val title get() = currentTitle?.text
    val richTitle get() = currentTitle?.richText

    private var currentSubtitle: TitlePacket.Subtitle? = null
    val subtitle get() = currentSubtitle?.text
    val richSubtitle get() = currentSubtitle?.richText

    private var tick = 0.0
    private var started = 0.0
    private var times = defaultTimes
    private val duration get() = times.fadeIn.toLong() + times.stay + times.fadeOut

    val opacity: Double
        get() {
            val elapsed = tick - started
            val remaining = duration - elapsed
            return when {
                title == null -> 0.0
                elapsed < times.fadeIn -> elapsed / times.fadeIn
                remaining < times.fadeOut -> remaining / times.fadeOut
                else -> 1.0
            }
        }

    // Both clients keep at least 320 × 240 logical pixels when scaling the GUI.
    fun guiScale(width: Int, height: Int, requested: Int): Int = minOf(requested, width / 320, height / 240).coerceAtLeast(1)

    fun advanceTo(tick: Long) = advanceTo(tick.toDouble())

    fun advanceTo(tick: Double) {
        require(tick >= this.tick) { "Cannot rewind a client from ${this.tick} to $tick" }
        this.tick = tick
        if (tick >= actionbarExpires) currentActionbar = null
        if (title != null && tick - started >= duration) {
            currentTitle = null
            currentSubtitle = null
        }
    }

    fun receive(packet: Packet, clientTick: Double = packet.tick.toDouble()): HudPacket {
        val decoded = decode(packet)
        advanceTo(clientTick)
        applyHud(decoded)
        return decoded
    }

    /** Preview frames can supply typed HUD events without inventing a network packet. */
    internal fun applyHud(decoded: HudPacket) {
        when (decoded) {
            is PlayerListPacket -> roster.apply(decoded)

            is ActionbarPacket -> {
                currentActionbar = decoded.takeIf { it.text.isNotEmpty() }
                actionbarExpires = tick + 60
            }

            is BossBarPacket -> bars.apply(decoded)

            is SidebarPacket -> scoreboard.apply(decoded)

            is TitlePacket.Title -> {
                currentTitle = decoded
                started = tick
            }

            is TitlePacket.Subtitle -> currentSubtitle = decoded

            is TitlePacket.Clear -> {
                currentTitle = null
                currentSubtitle = null
                if (decoded.reset) times = defaultTimes
            }

            is TitlePacket.Times -> {
                times = decoded
                started = tick
            }
        }
    }

    internal fun decode(packet: Packet): HudPacket {
        val input = Payload(packet.payload, supportsShadows, supportsObjects)
        input.bossBarPacket(version, packet.id)?.let { return it }
        input.playerListPacket(version, packet.id)?.let { return it }
        input.sidebarPacket(version, packet.id)?.let { return it }
        legacyHud(version)?.let { return it.decode(input, packet.id) }
        return when (version) {
            "1.17.1" -> when (packet.id) {
                0x0f -> {
                    val text = input.readText()
                    require(input.byte() == 2)
                    repeat(16) { input.byte() } // sender UUID
                    input.requireEnd()
                    ActionbarPacket(text, 2)
                }

                0x10 -> TitlePacket.Clear(input.reset())

                0x41 -> ActionbarPacket(input.message(), null)

                0x59 -> TitlePacket.Title(input.message())

                0x57 -> TitlePacket.Subtitle(input.message())

                0x5a -> input.timings()

                else -> throw IllegalArgumentException("Expected a 1.17.1 title packet")
            }

            else -> {
                val wire = requireNotNull(paperProtocols[version]) { "Unsupported client version $version" }
                when (packet.id) {
                    wire.actionbar -> ActionbarPacket(input.message(wire.nbt), null)

                    wire.clear -> TitlePacket.Clear(input.reset())

                    wire.title -> TitlePacket.Title(input.message(wire.nbt))

                    wire.subtitle -> TitlePacket.Subtitle(input.message(wire.nbt))

                    wire.times -> input.timings()

                    0x69 -> {
                        // Protocol 765 Spigot sends system chat with the overlay bit instead.
                        require(version == "1.20.4")
                        val text = input.readText(nbt = true)
                        require(input.byte() == 1)
                        input.requireEnd()
                        ActionbarPacket(text, null)
                    }

                    else -> throw IllegalArgumentException("Expected a $version title packet")
                }
            }
        }
    }
}

internal class Payload(private val bytes: ByteArray, val supportsShadows: Boolean, val supportsObjects: Boolean) {
    private var offset = 0

    fun timings(): TitlePacket.Times {
        require(bytes.size - offset == 12) { "Expected three title timings" }
        return TitlePacket.Times(int(), int(), int())
    }

    fun reset(): Boolean {
        val flag = byte()
        requireEnd()
        require(flag in 0..1) { "Invalid reset flag" }
        return flag == 1
    }

    fun requireEnd() {
        require(offset == bytes.size) { "Trailing title data" }
    }

    // DataOutput.writeUTF encodes each UTF-16 code unit separately, including surrogate pairs.
    fun nbtString(): String {
        val length = (byte() shl 8) or byte()
        require(length <= bytes.size - offset) { "Invalid NBT string length" }
        val end = offset + length
        fun continuation(): Int {
            require(offset < end) { "Truncated modified UTF-8" }
            val part = byte()
            require(part in 0x80..0xbf) { "Invalid modified UTF-8" }
            return part and 0x3f
        }
        return buildString {
            while (offset < end) {
                val lead = byte()
                val code = when (lead) {
                    in 1..127 -> lead

                    0xc0 -> continuation().also { require(it == 0) }

                    in 0xc2..0xdf -> ((lead and 31) shl 6) or continuation()

                    in 0xe0..0xef -> {
                        val value = ((lead and 15) shl 12) or (continuation() shl 6) or continuation()
                        require(value >= 0x800)
                        value
                    }

                    else -> throw IllegalArgumentException("Invalid modified UTF-8")
                }
                append(code.toChar())
            }
        }
    }

    fun int() = (byte() shl 24) or (byte() shl 16) or (byte() shl 8) or byte()

    fun string() = text(varInt())

    fun byte(): Int {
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
