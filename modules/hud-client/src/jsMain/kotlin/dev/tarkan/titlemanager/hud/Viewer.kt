package dev.tarkan.titlemanager.hud

import kotlinx.browser.document

private external val traces: Array<Trace>

private external interface Trace {
    val version: String
    val adapter: String
    val packets: Array<WirePacket>
}

private external interface WirePacket {
    val tick: Double
    val recipient: String
    val id: Int
    val payload: String
}

fun main() {
    val main = requireNotNull(document.querySelector("main"))
    for (trace in traces) {
        val section = document.createElement("section")
        val client = Client(trace.version)
        val output = document.createElement("output")
        val packets = document.createElement("ol")
        section.appendChild(document.createElement("h2").apply { textContent = "Minecraft ${trace.version}" })
        section.appendChild(document.createElement("p").apply { textContent = trace.adapter })
        section.appendChild(output)
        section.appendChild(packets)
        main.appendChild(section)
        try {
            for (wire in trace.packets) {
                val packet = Packet(wire.tick.toLong(), wire.recipient, wire.id, wire.payload.hexToByteArray())
                val row = document.createElement("li")
                row.textContent = "Tick ${packet.tick} · ${packet.recipient} · 0x${packet.id.toString(16)}"
                row.appendChild(document.createElement("code").apply { textContent = wire.payload })
                packets.appendChild(row)
                client.receive(packet)
            }
            output.textContent = requireNotNull(client.title) { "Missing title" }
        } catch (failure: Exception) {
            output.className = "error"
            output.textContent = failure.message
        }
    }
}
