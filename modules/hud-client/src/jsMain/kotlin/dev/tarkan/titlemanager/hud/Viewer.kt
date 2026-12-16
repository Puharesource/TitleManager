package dev.tarkan.titlemanager.hud

import kotlin.js.json

/** Keep the packet parser and state machine in commonMain, including in the viewer. */
@OptIn(ExperimentalJsExport::class)
@JsExport
class BrowserClient(version: String) {
    private val client = Client(version)
    val title get() = client.title
    val subtitle get() = client.subtitle
    val opacity get() = client.opacity

    fun advanceTo(tick: Double) = client.advanceTo(tick)

    fun receive(tick: Double, recipient: String, id: Int, payload: String): dynamic {
        val packet = Packet(tick.toLong(), recipient, id, payload.hexToByteArray())
        return when (val decoded = client.receive(packet, tick)) {
            is TitlePacket.Title -> json("type" to "Title", "text" to decoded.text)
            is TitlePacket.Subtitle -> json("type" to "Subtitle", "text" to decoded.text)
            is TitlePacket.Clear -> json("type" to "Clear titles", "reset" to decoded.reset)
            is TitlePacket.Times -> json(
                "type" to "Title times", "fadeIn" to decoded.fadeIn, "stay" to decoded.stay, "fadeOut" to decoded.fadeOut
            )
        }
    }
}
