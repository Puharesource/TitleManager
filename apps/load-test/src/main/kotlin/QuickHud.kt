import dev.tarkan.titlemanager.hud.*
import java.io.DataInputStream
import java.util.concurrent.TimeUnit

private const val VERSION = "1.21.11"
private val hudIds = paperProtocols.getValue(VERSION).run {
    setOf(title, subtitle, times, clear, actionbar, header, objective, display, team, score, reset)
}
private val formatting = Regex("§.")
private val identity = Regex("TM[0-9]{4}")
private fun String.plain() = replace(formatting, "").trim()

class QuickHud(private val name: String, private val verified: () -> Unit) {
    private val client = Client(VERSION).apply { playerListOpen = true }
    private var start = 0L
    private var packets = 0L
    private var bytes = 0L
    private var complete = false
    private var titleAt: Long? = null
    private var actionAt: Long? = null
    private var timings: TitlePacket.Times? = null
    private var sidebar = false
    private var list = false

    fun joined() {
        start = System.nanoTime()
        println("Joined $name")
    }

    fun receive(id: Int, data: DataInputStream) {
        if (id !in hudIds) return
        val ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)
        val packet = Packet(ms / 50, name, id, data.readBytes())
        packets++
        bytes += 1 + packet.payload.size
        val decoded = client.receive(packet)
        if (complete) return

        when (decoded) {
            is TitlePacket.Times -> timings = decoded
            is TitlePacket.Title -> titleAt = ms
            is ActionbarPacket -> actionAt = ms
            is PlayerListPacket.HeaderFooter -> {
                list = decoded.header.plain() == "My Server" && "Online Players" in decoded.footer.plain()
            }
            is SidebarPacket -> {
                val display = client.sidebar ?: return
                val rows = display.rows.map { it.text.plain() }
                for (row in rows) {
                    check(identity.findAll(row).all { it.value == name }) { "$name Sidebar showed $row" }
                }
                sidebar = display.title.plain() == "My Server" && name in rows
            }
            else -> Unit
        }
        if (list && sidebar && titleAt != null && actionAt != null && timings != null && client.subtitle != null) {
            check(client.title?.plain() == "Welcome to My Server" &&
                client.subtitle?.plain() == "Hope you enjoy your stay" &&
                timings == TitlePacket.Times(20, 40, 20) && titleAt in 500L..5000L
            ) { "$name Title ${client.title} / ${client.subtitle} $timings at ${titleAt}ms" }
            check(client.actionbar?.plain() == "Welcome to My Server" && actionAt in 0L..5000L) {
                "$name Actionbar ${client.actionbar} at ${actionAt}ms"
            }
            println("Verified $name Title=${titleAt}ms Actionbar=${actionAt}ms Player list=My Server Sidebar=$name")
            complete = true
            verified()
        }
    }

    fun report() {
        println("HUD received $name packets=$packets bytes=$bytes")
    }
}
