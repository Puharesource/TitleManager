package dev.tarkan.titlemanager.hud

data class ListedPlayer(val name: String, val ping: Int)
data class PlayerList(val header: String, val footer: String, val columns: List<List<ListedPlayer>>)

sealed interface PlayerListPacket : HudPacket {
    data class HeaderFooter(val header: String, val footer: String) : PlayerListPacket
    data class Add(val players: Map<String, ListedPlayer>) : PlayerListPacket
    data class Latency(val updates: Map<String, Int>) : PlayerListPacket
    data class Remove(val ids: List<String>) : PlayerListPacket
}

internal class Roster {
    private var text = PlayerListPacket.HeaderFooter("", "")
    private val entries = mutableMapOf<String, ListedPlayer>()

    fun overlay(): PlayerList {
        val players = entries.values.sortedBy { it.name.lowercase() }.take(80)
        val columns = maxOf(1, (players.size + 19) / 20)
        val rows = maxOf(1, (players.size + columns - 1) / columns)
        return PlayerList(text.header, text.footer, players.chunked(rows))
    }

    fun apply(packet: PlayerListPacket) {
        when (packet) {
            is PlayerListPacket.HeaderFooter -> text = packet
            is PlayerListPacket.Add -> entries.putAll(packet.players)
            is PlayerListPacket.Remove -> packet.ids.forEach(entries::remove)
            is PlayerListPacket.Latency -> packet.updates.forEach { (id, ping) ->
                entries[id]?.let { entries[id] = it.copy(ping = ping) }
            }
        }
    }
}

internal fun Payload.playerListPacket(version: String, id: Int): PlayerListPacket? {
    val wire = paperProtocols[version]
    val modern = (wire?.rosterFlags ?: 0) != 0
    val legacy = legacyHud(version)
    if (wire == null && legacy == null && version != "1.17.1") return null
    val header = wire?.header ?: legacy?.header ?: 0x5e
    val roster = wire?.info ?: legacy?.roster ?: 0x36
    fun uuid() = ByteArray(16) { byte().toByte() }.toHexString()
    fun count() = varInt().also { require(it in 0..16384) { "Invalid roster size" } }
    fun text() = if (wire?.nbt == true) component() else jsonComponent()

    val packet = when (id) {
        header -> PlayerListPacket.HeaderFooter(text(), text())
        roster -> {
            // The simulation sends offline survival profiles without skins, chat keys or custom list names.
            val action = if (modern) byte() else varInt()
            val size = count()
            when (action) {
                wire?.rosterFlags ?: 0 -> PlayerListPacket.Add(buildMap {
                    repeat(size) {
                        val id = uuid()
                        val name = string()
                        require(name.length <= 16 && varInt() == 0) { "Expected a plain game profile" }
                        if (modern) require(byte() == 0) { "Unexpected chat session" }
                        require(varInt() == 0) { "Expected survival mode" }
                        if (modern) require(byte() == 1) { "Expected a listed player" }
                        put(id, ListedPlayer(name, varInt()))
                        require(byte() == 0) { "Unexpected list name" }
                        if (version == "1.19" || version == "1.19.2") require(byte() == 0) { "Unexpected profile key" }
                        if (action >= 0x7f) require(varInt() == 0) { "Unexpected list order" }
                        if (action == 0xff) require(byte() in 0..1) { "Invalid hat flag" }
                    }
                })
                if (modern) 0x10 else 2 -> PlayerListPacket.Latency(buildMap {
                    repeat(size) { put(uuid(), varInt()) }
                })
                4 -> {
                    require(!modern)
                    PlayerListPacket.Remove(List(size) { uuid() })
                }
                else -> throw IllegalArgumentException("Unsupported player info action $action")
            }
        }
        wire?.remove ?: 0x3b -> if (modern) PlayerListPacket.Remove(List(count()) { uuid() }) else return null
        else -> return null
    }
    requireEnd()
    return packet
}
