import dev.tarkan.titlemanager.hud.PlayerList
import dev.tarkan.titlemanager.hud.Sidebar
import dev.tarkan.titlemanager.hud.TitlePacket
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

private val animatedRows = (4..15).map { "Row " + it.toString().padStart(2, '0') }

data class Snapshot(
    val name: String, val list: PlayerList, val sidebar: Sidebar?,
    val message: String?, val timing: TitlePacket.Times?, val opacity: Double, val actionbar: String?
) {
    fun matches(workload: String, count: Int): Boolean {
        val title = sidebar?.title?.plain() ?: return false
        // The Sidebar displays descending scores. Fixture line one has score zero.
        val rows = sidebar.rows.asReversed().map { it.text.plain() }
        val header = list.header.plain()
        val footer = list.footer.plain()
        val world = if (workload.startsWith("world-") && (name.drop(2).toInt() - 1) % count < count / 2) "world_nether" else "world"
        return when (workload) {
            "steady" -> title == "My Server" && header == "My Server" && "Online Players" in footer &&
                name in rows && "$count players" in rows
            "static" -> title == "Static" && header == "Static header" && footer == "Static footer" &&
                rows == listOf("First", "Second", "Third")
            "animated", "broadcast", "world-change", "world-broadcast" ->
                title == "Animated" && header == "Animated $name" && footer == "Playing $world" &&
                    rows == listOf("Player $name", "World $world", "Online $count") + animatedRows
            else -> error("Unknown workload $workload")
        }
    }
}

private class HudCheck(val phase: String, val clients: List<QuickHud>) {
    private val workload = phase.removePrefix("reload-")
    private val start = System.nanoTime()
    private var nextWindow = 2000L
    private var initial = clients.map { it.snapshot() }
    private val progress = mutableSetOf<String>()
    private var visible = false

    fun complete(): Boolean {
        val current = clients.map { it.snapshot() }
        val elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)
        val bad = current.firstOrNull { !it.matches(workload, clients.size) }
        if (phase.startsWith("reload-") || phase == "world-change") {
            check(elapsed < 10000) { "Timed out in $phase: $bad" }
            return bad == null
        }
        check(bad == null) { "Incorrect HUD during $phase: $bad" }
        return when (workload) {
            "broadcast", "world-broadcast" -> broadcast(current, elapsed)
            "static" -> elapsed >= 6000
            else -> animated(current, elapsed)
        }
    }

    private fun animated(current: List<Snapshot>, elapsed: Long): Boolean {
        current.forEachIndexed { index, hud ->
            val before = initial[index]
            if (hud.list != before.list && hud.sidebar != before.sidebar) progress.add(hud.name)
        }
        if (elapsed < nextWindow) return false
        check(progress.size == clients.size) { "Frozen animation in $phase: ${clients.map { it.name } - progress}" }
        initial = current
        progress.clear()
        nextWindow += 2000
        return elapsed >= 6000
    }

    private fun broadcast(current: List<Snapshot>, elapsed: Long): Boolean {
        val restricted = phase == "world-broadcast"
        val recipients = if (restricted) clients.size / 2 else clients.size
        if (restricted) {
            check(current.drop(recipients).all { it.actionbar == null }) { "Actionbar outside Nether" }
        }
        if (elapsed in 500..1000) {
            for (hud in current.take(recipients)) {
                if (restricted) {
                    check(hud.actionbar == "Nether") { "Missing Nether Actionbar: $hud" }
                } else {
                    check(hud.message == "Global" && hud.timing == TitlePacket.Times(5, 20, 5) && hud.opacity == 1.0) {
                        "Incorrect timed broadcast: $hud"
                    }
                }
            }
            visible = true
        }
        val expiry = if (restricted) 3500 else 2000
        if (elapsed < expiry) return false
        check(visible) { "Missed $phase timing window" }
        check(current.all { if (restricted) it.actionbar == null else it.message == null }) { "$phase did not expire" }
        return true
    }
}

fun verifyWorkload(clients: List<QuickHud>, prefix: String, awaitEvents: () -> Unit) {
    var previous = ""
    while (true) {
        awaitEvents()
        val phase = Files.readString(Path.of("phase.txt")).removePrefix(prefix)
        if (phase == "disconnect") {
            if (Files.readString(Path.of("active-phase.txt")) == prefix + phase) return
            continue
        }
        if (phase == previous || phase in setOf("join", "warmup", "diagnostics") || phase.startsWith("retain-")) continue
        val start = clients.map { it.volume() }
        val check = HudCheck(phase, clients)
        while (!check.complete()) awaitEvents()
        val end = clients.map { it.volume() }
        val packets = end.sumOf { it.first } - start.sumOf { it.first }
        val bytes = end.sumOf { it.second } - start.sumOf { it.second }
        println("Checked $prefix$phase players=${clients.size} packets=$packets bytes=$bytes")
        previous = phase
    }
}
