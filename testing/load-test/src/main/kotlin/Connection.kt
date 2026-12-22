import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

// Offline loopback sessions only. Packet IDs follow minecraft-data 3.120.0, PC 1.21.11.
private fun DataInputStream.varInt(): Int {
    var value = 0
    for (shift in 0..28 step 7) {
        val part = readUnsignedByte()
        value = value or ((part and 127) shl shift)
        if (part < 128) return value
    }
    error("Invalid VarInt")
}

private fun DataOutputStream.varInt(value: Int) {
    var rest = value
    while (rest >= 128) {
        writeByte(rest or 128)
        rest = rest ushr 7
    }
    writeByte(rest)
}

private fun DataOutputStream.text(value: String) {
    val bytes = value.encodeToByteArray()
    varInt(bytes.size)
    write(bytes)
}

private class Connection(socket: Socket) {
    private val input = DataInputStream(socket.getInputStream().buffered())
    private val output = DataOutputStream(socket.getOutputStream())

    private fun send(id: Int, body: DataOutputStream.() -> Unit = {}) {
        val packet = ByteArrayOutputStream()
        DataOutputStream(packet).apply {
            varInt(id)
            body()
        }
        output.varInt(packet.size())
        packet.writeTo(output)
    }

    private fun read(): Pair<Int, DataInputStream> {
        val length = input.varInt()
        require(length in 1..0x1fffff) { "Invalid packet length $length" }
        val payload = DataInputStream(ByteArray(length).also(input::readFully).inputStream())
        return payload.varInt() to payload
    }

    fun login(name: String, port: Int) {
        send(0) {
            varInt(774)
            text("127.0.0.1")
            writeShort(port)
            varInt(2)
        }
        send(0) {
            text(name)
            val uuid = UUID.nameUUIDFromBytes("OfflinePlayer:$name".encodeToByteArray())
            writeLong(uuid.mostSignificantBits)
            writeLong(uuid.leastSignificantBits)
        }
        val (id, reply) = read()
        check(id == 2) { "Login failed ($id) ${reply.readBytes().decodeToString()}" }
        send(3)
        while (true) {
            val (packet, data) = read()
            when (packet) {
                2 -> error("Disconnected during configuration ${data.readBytes().decodeToString()}")
                3 -> return send(3)
                4 -> send(4) { writeLong(data.readLong()) }
                5 -> send(5) { writeInt(data.readInt()) }
                14 -> send(7) { varInt(0) } // No cached data packs
            }
        }
    }

    fun play(joined: () -> Unit, receive: (Int, DataInputStream) -> Boolean) {
        while (true) {
            val (packet, data) = read()
            when (packet) {
                0x0b -> send(0x0a) { writeFloat(10f) }

                // Acknowledge chunk batch
                0x20 -> error("Disconnected during play ${data.readBytes().decodeToString()}")

                0x2b -> send(0x1b) { writeLong(data.readLong()) }

                0x30 -> joined()

                0x3b -> send(0x2c) { writeInt(data.readInt()) }

                0x46 -> {
                    send(0) { varInt(data.varInt()) } // Confirm teleport
                    send(0x2b) // Player loaded
                }

                else -> if (receive(packet, data)) return
            }
        }
    }
}

fun connect(name: String, port: Int, hud: QuickHud) {
    connect(name, port, hud::joined) { packet, data ->
        hud.receive(packet, data)
        false
    }
}

internal fun connect(name: String, port: Int, joined: () -> Unit, receive: (Int, DataInputStream) -> Boolean) {
    Socket().use { socket ->
        socket.connect(InetSocketAddress("127.0.0.1", port), 5000)
        socket.tcpNoDelay = true
        Connection(socket).apply {
            login(name, port)
            play(joined, receive)
        }
    }
}
