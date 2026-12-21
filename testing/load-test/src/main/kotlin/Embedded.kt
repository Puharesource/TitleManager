import dev.tarkan.titlemanager.hud.Client
import dev.tarkan.titlemanager.hud.Packet
import dev.tarkan.titlemanager.hud.TitlePacket
import dev.tarkan.titlemanager.hud.paperProtocols

/** Run only from embedded.py against the same protocol as Quick. */
fun main(args: Array<String>) {
    val player = "ArenaTest"
    val client = Client("1.21.11")
    val ids = paperProtocols.getValue("1.21.11").run { setOf(title, subtitle, times, clear) }
    val expected = listOf(
        TitlePacket.Times(0, 60, 0),
        TitlePacket.Title("Round ready"),
        TitlePacket.Subtitle(""),
        TitlePacket.Times(0, 0, 0),
        TitlePacket.Title(""),
        TitlePacket.Subtitle(""),
    )
    var start = 0L
    var received = 0
    var bytes = 0
    connect(player, args.single().toInt(), { start = System.nanoTime() }) { id, data ->
        if (id in ids) {
            check(start != 0L)
            val tick = (System.nanoTime() - start) / 50_000_000L
            val packet = Packet(tick, player, id, data.readBytes())
            val decoded = client.receive(packet)
            bytes += 1 + packet.payload.size
            check(decoded == expected[received]) { "Expected ${expected[received]}, got $decoded" }
            received++
            if (received == 3) check(client.title == "Round ready")
        }
        received == expected.size
    }
    check(client.title.isNullOrEmpty())
    check(bytes == 76) { "Expected 76 Title bytes, got $bytes" }
    println("Verified Arena Title and clear, $received packets, $bytes bytes")
}
