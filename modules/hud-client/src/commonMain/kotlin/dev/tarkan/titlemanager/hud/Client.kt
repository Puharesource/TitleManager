package dev.tarkan.titlemanager.hud

class Packet(val tick: Long, val recipient: String, val id: Int, val payload: ByteArray)

sealed interface HudPacket

data class ActionbarPacket(val text: String, val position: Int?) : HudPacket

sealed interface TitlePacket : HudPacket {
    data class Title(val text: String) : TitlePacket
    data class Subtitle(val text: String) : TitlePacket
    data class Clear(val reset: Boolean) : TitlePacket
    data class Times(val fadeIn: Int, val stay: Int, val fadeOut: Int) : TitlePacket
}

private val defaultTimes = TitlePacket.Times(10, 70, 20)

class Client(private val version: String) {
    private val roster = Roster()
    var playerListOpen = false
    val playerList get() = if (playerListOpen) roster.overlay() else null

    private val scoreboard = Scoreboard()
    val sidebar get() = scoreboard.sidebar

    var actionbar: String? = null
        private set

    private var actionbarExpires = 0.0
    val actionbarOpacity: Double
        get() = if (actionbar == null) 0.0 else minOf(1.0, (actionbarExpires - tick) / 20)

    var title: String? = null
        private set

    var subtitle: String? = null
        private set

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
    fun guiScale(width: Int, height: Int, requested: Int): Int =
        minOf(requested, width / 320, height / 240).coerceAtLeast(1)

    fun advanceTo(tick: Long) = advanceTo(tick.toDouble())

    fun advanceTo(tick: Double) {
        require(tick >= this.tick) { "Cannot rewind a client from ${this.tick} to $tick" }
        this.tick = tick
        if (tick >= actionbarExpires) actionbar = null
        if (title != null && tick - started >= duration) {
            title = null
            subtitle = null
        }
    }

    fun receive(packet: Packet, clientTick: Double = packet.tick.toDouble()): HudPacket {
        val decoded = decode(packet)
        advanceTo(clientTick)
        when (decoded) {
            is PlayerListPacket -> roster.apply(decoded)
            is ActionbarPacket -> {
                actionbar = decoded.text.ifEmpty { null }
                actionbarExpires = tick + 60
            }
            is SidebarPacket -> scoreboard.apply(decoded)
            is TitlePacket.Title -> {
                title = decoded.text
                started = tick
            }
            is TitlePacket.Subtitle -> subtitle = decoded.text
            is TitlePacket.Clear -> {
                title = null
                subtitle = null
                if (decoded.reset) times = defaultTimes
            }
            is TitlePacket.Times -> {
                times = decoded
                started = tick
            }
        }
        return decoded
    }

    private fun decode(packet: Packet): HudPacket {
        val input = Payload(packet.payload)
        input.playerListPacket(version, packet.id)?.let { return it }
        input.sidebarPacket(version, packet.id)?.let { return it }
        return when (version) {
            "1.8.8" -> {
                if (packet.id == 0x02) {
                    val text = input.jsonComponent(styled = false)
                    val position = input.byte()
                    require(position == 2) { "Expected actionbar chat position 2, got $position" }
                    input.requireEnd()
                    return ActionbarPacket(text, position)
                }
                require(packet.id == 0x45) { "Expected a 1.8.8 title packet" }
                when (val action = input.varInt()) {
                    0 -> TitlePacket.Title(input.jsonString())
                    1 -> TitlePacket.Subtitle(input.jsonString())
                    2 -> input.timings()
                    3, 4 -> TitlePacket.Clear(action == 4).also { input.requireEnd() }
                    else -> throw IllegalArgumentException("Unsupported title action $action")
                }
            }
            "1.17.1" -> when (packet.id) {
                0x0f -> {
                    val text = input.jsonComponent()
                    require(input.byte() == 2)
                    repeat(16) { input.byte() } // sender UUID
                    input.requireEnd()
                    ActionbarPacket(text, 2)
                }
                0x10 -> TitlePacket.Clear(input.reset())
                0x59 -> TitlePacket.Title(input.jsonString())
                0x57 -> TitlePacket.Subtitle(input.jsonString())
                0x5a -> input.timings()
                else -> throw IllegalArgumentException("Expected a 1.17.1 title packet")
            }
            "1.20.2" -> when (packet.id) {
                0x48 -> ActionbarPacket(input.jsonString(), null)
                0x0f -> TitlePacket.Clear(input.reset())
                0x61 -> TitlePacket.Title(input.jsonString())
                0x5f -> TitlePacket.Subtitle(input.jsonString())
                0x62 -> input.timings()
                else -> throw IllegalArgumentException("Expected a 1.20.2 title packet")
            }
            else -> {
                val wire = requireNotNull(nbtProtocols[version]) { "Unsupported client version $version" }
                when (packet.id) {
                    wire.actionbar -> ActionbarPacket(input.component(), null).also { input.requireEnd() }
                    wire.clear -> TitlePacket.Clear(input.reset())
                    wire.title -> TitlePacket.Title(input.component()).also { input.requireEnd() }
                    wire.subtitle -> TitlePacket.Subtitle(input.component()).also { input.requireEnd() }
                    wire.times -> input.timings()
                    else -> throw IllegalArgumentException("Expected a $version title packet")
                }
            }
        }
    }
}

internal class Payload(private val bytes: ByteArray) {
    private var offset = 0

    fun jsonString(): String = jsonComponent().also { requireEnd() }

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

    fun nbtString(): String = text((byte() shl 8) or byte())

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
