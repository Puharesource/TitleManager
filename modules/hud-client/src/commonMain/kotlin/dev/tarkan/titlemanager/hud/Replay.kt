package dev.tarkan.titlemanager.hud

/** Each duration applies from its server tick until the next change. */
class ReplayClock(changes: Map<Long, Long>) {
    private data class Segment(val start: Long, val elapsed: Long, val duration: Long) {
        fun millisAt(tick: Long) = elapsed + (tick - start) * duration
    }

    private val segments = buildList<Segment> {
        for ((start, duration) in (mapOf(0L to 50L) + changes).entries.sortedBy { it.key }) {
            require(start >= 0 && duration > 0)
            add(Segment(start, lastOrNull()?.millisAt(start) ?: 0L, duration))
        }
    }

    fun millisAt(tick: Long): Long {
        require(tick >= 0)
        val index = segments.binarySearchBy(tick) { it.start }
        return segments[if (index < 0) -index - 2 else index].millisAt(tick)
    }
}

/** Only packets from the selected connection can affect its HUD. */
class Replay(
    version: String,
    private val clock: ReplayClock,
    private val recipient: String,
    private val firstPacket: Int,
) {
    val client = Client(version)

    fun receive(index: Int, packet: Packet): HudPacket? {
        if (index < firstPacket || packet.recipient != recipient) return null
        return client.receive(packet, clock.millisAt(packet.tick) / 50.0)
    }

    fun advanceToMillis(elapsed: Double) = client.advanceTo(elapsed / 50.0)
}
