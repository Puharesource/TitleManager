import dev.tarkan.titlemanager.hud.ActionbarPacket
import dev.tarkan.titlemanager.hud.Client
import dev.tarkan.titlemanager.hud.Packet
import dev.tarkan.titlemanager.hud.PlayerListPacket
import dev.tarkan.titlemanager.hud.SidebarPacket
import dev.tarkan.titlemanager.hud.TitlePacket
import dev.tarkan.titlemanager.hud.paperProtocols
import java.io.DataInputStream
import java.time.Instant
import java.util.concurrent.TimeUnit

private const val VERSION = "1.21.11"
private val hudIds = paperProtocols.getValue(VERSION).run {
    setOf(title, subtitle, times, clear, actionbar, header, objective, display, team, score, reset)
}
private val formatting = Regex("§.")
private val identity = Regex("TM[0-9]{4,}")
fun String.plain() = replace(formatting, "").trim()

class QuickHud(val name: String, private val verified: () -> Unit) {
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
        println("Joined $name at ${Instant.now()}")
    }

    @Synchronized
    fun snapshot(): Snapshot {
        client.advanceTo(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) / 50)
        return Snapshot(
            name,
            checkNotNull(client.playerList),
            client.sidebar,
            client.title?.plain(),
            timings,
            client.opacity,
            client.actionbar?.plain(),
        )
    }

    @Synchronized
    fun receive(id: Int, data: DataInputStream) {
        if (id !in hudIds) return
        check(start != 0L) { "$name received HUD before Play login" }
        val ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)
        val packet = Packet(ms / 50, name, id, data.readBytes())
        packets++
        bytes += 1 + packet.payload.size
        val decoded = client.receive(packet)
        if (decoded is TitlePacket.Times) timings = decoded
        if (complete) return
        check(ms <= 5000) { "$name HUD delivery timed out at ${ms}ms" }

        when (decoded) {
            is TitlePacket.Title -> titleAt = ms

            is ActionbarPacket -> actionAt = ms

            is PlayerListPacket.HeaderFooter -> {
                list = decoded.header.plain() == "My Server" && "Online Players" in decoded.footer.plain()
            }

            is SidebarPacket -> {
                val display = client.sidebar
                if (display == null) {
                    sidebar = false
                    return
                }
                val rows = display.rows.map { it.text.plain() }
                for (row in rows) {
                    check(identity.findAll(row).all { it.value == name }) { "$name Sidebar showed $row" }
                }
                sidebar = display.title.plain() == "My Server" && name in rows
            }

            else -> Unit
        }
        if (list && sidebar && titleAt != null && actionAt != null && timings != null && client.subtitle != null) {
            check(
                client.title?.plain() == "Welcome to My Server" &&
                    client.subtitle?.plain() == "Hope you enjoy your stay" &&
                    timings == TitlePacket.Times(20, 40, 20) && titleAt in 500L..5000L,
            ) { "$name Title ${client.title} / ${client.subtitle} $timings at ${titleAt}ms" }
            check(client.actionbar?.plain() == "Welcome to My Server" && actionAt in 0L..5000L) {
                "$name Actionbar ${client.actionbar} at ${actionAt}ms"
            }
            println("Verified $name Title=${titleAt}ms Actionbar=${actionAt}ms Player list=My Server Sidebar=$name")
            complete = true
            verified()
        }
    }

    @Synchronized
    fun volume() = packets to bytes

    fun report() {
        if (!complete) {
            val missing = buildList {
                if (start == 0L) add("Play login")
                if (titleAt == null || timings == null || client.subtitle == null) add("Title")
                if (actionAt == null) add("Actionbar")
                if (!list) add("Player list")
                if (!sidebar) add("Sidebar")
            }
            println(
                "$name missing or incorrect $missing, Title=${client.title}, Actionbar=${client.actionbar}, " +
                    "Player list=${client.playerList}, Sidebar=${client.sidebar}",
            )
        }
        println("HUD received $name packets=$packets bytes=$bytes")
    }
}
