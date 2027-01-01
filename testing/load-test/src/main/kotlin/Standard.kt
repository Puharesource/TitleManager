import dev.tarkan.titlemanager.hud.PlayerList
import dev.tarkan.titlemanager.hud.Sidebar
import dev.tarkan.titlemanager.hud.TitlePacket
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

private val animatedRows = (4..15).map { "Row " + it.toString().padStart(2, '0') }

private fun String.shines() = "§3" in this || "§b" in this
private val clock = Regex("""(?:[01]\d|2[0-3]):[0-5]\d""")

data class Snapshot(
    val name: String,
    val list: PlayerList,
    val sidebar: Sidebar?,
    val message: String?,
    val timing: TitlePacket.Times?,
    val opacity: Double,
    val actionbar: String?,
) {
    fun matches(phase: String, count: Int): Boolean {
        val workload = phase.removePrefix("reload-")
        val board = sidebar ?: return false
        return when (workload) {
            "steady" -> steady(board, count)

            "static" ->
                board.title.plain() == "Static" && list.header.plain() == "Static header" && list.footer.plain() == "Static footer" &&
                    board.fixtureRows() == listOf("First", "Second", "Third")

            "animated", "broadcast", "world-change", "world-broadcast" ->
                animated(board, count, workload.startsWith("world-"))

            else -> error("Unknown workload $workload")
        }
    }

    // The Sidebar displays descending scores. Fixture line one has score zero.
    private fun Sidebar.fixtureRows() = rows.asReversed().map { it.text.plain() }

    private fun steady(board: Sidebar, count: Int): Boolean {
        val values = board.rows.map { it.value.plain() }
        val footer = list.footer.plain()
        return board.title.plain() == "Status" && list.header.plain() == "Skyhaven" && "§l" in list.header && "§l" in board.title &&
            board.rows.map { it.text.plain() } == listOf("Player", "Online", "Time") &&
            values[0] == name && values[1] == "$count" && clock.matches(values[2]) &&
            footer.startsWith("Online  $count   •   Time  ") && clock.matches(footer.substringAfter("Time  "))
    }

    private fun animated(board: Sidebar, count: Int, changedWorld: Boolean): Boolean {
        val nether = changedWorld && (name.drop(2).toInt() - 1) % count < count / 2
        val world = if (nether) "world_nether" else "world"
        return board.title.plain() == "Animated" && list.header.plain() == "Animated $name" && list.footer.plain() == "Playing $world" &&
            board.fixtureRows() == listOf("Player $name", "World $world", "Online $count") + animatedRows &&
            list.header.shines() && ("§4" in list.footer || "§c" in list.footer) &&
            board.title.shines() && board.rows.all { it.text.shines() }
    }
}

// Compare formatted fields independently. A clock or roster update must
// never count as progress for a neighboring animation.
private class Progress(
    initial: List<Snapshot>,
    private val duration: Long,
    private val fields: (Snapshot) -> Map<String, String>,
) {
    private var end = duration
    private var waiting = initial.map { fields(it).toMutableMap() }

    fun sample(current: List<Snapshot>, elapsed: Long, phase: String) {
        current.forEachIndexed { index, hud ->
            val pending = waiting[index]
            if (pending.isNotEmpty()) {
                val now = fields(hud)
                pending.entries.removeIf { (field, before) -> now.getValue(field) != before }
            }
            check(elapsed < end || pending.isEmpty()) { "Frozen animation in $phase for ${hud.name}: ${pending.keys}" }
        }
        if (elapsed >= end) {
            waiting = current.map { fields(it).toMutableMap() }
            end += duration
        }
    }
}

internal class HudCheck(val phase: String, initial: List<Snapshot>) {
    private val workload = phase.removePrefix("reload-")
    private val count = initial.size
    private val start = System.nanoTime()
    private val progress = when (phase) {
        "steady" -> listOf(
            // The identical end and start frames hold the same color for 2.5 seconds.
            Progress(initial, 3000) { hud ->
                mapOf("header" to hud.list.header, "heading" to hud.sidebar!!.title)
            },
        )

        "animated", "broadcast", "world-broadcast" -> listOf(
            Progress(initial, 2000) { hud ->
                buildMap {
                    put("header", hud.list.header)
                    put("footer", hud.list.footer)
                    put("heading", hud.sidebar!!.title)
                    for (row in hud.sidebar.rows) put("row ${row.score}", row.text)
                }
            },
        )

        else -> emptyList()
    }
    private var visible = false

    fun complete(
        current: List<Snapshot>,
        elapsed: Long = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start),
    ): Boolean {
        val bad = current.firstOrNull { !it.matches(phase, count) }
        if (phase.startsWith("reload-") || phase == "world-change") {
            check(elapsed < 10000) { "Timed out in $phase: $bad" }
            return bad == null
        }
        check(bad == null) { "Incorrect HUD during $phase: $bad" }
        for (window in progress) window.sample(current, elapsed, phase)
        return when (workload) {
            "broadcast", "world-broadcast" -> broadcast(current, elapsed)
            else -> elapsed >= 6000
        }
    }

    private fun broadcast(current: List<Snapshot>, elapsed: Long): Boolean {
        val restricted = phase == "world-broadcast"
        val recipients = if (restricted) count / 2 else count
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
        val check = HudCheck(phase, clients.map { it.snapshot() })
        while (!check.complete(clients.map { it.snapshot() })) awaitEvents()
        val end = clients.map { it.volume() }
        val packets = end.sumOf { it.first } - start.sumOf { it.first }
        val bytes = end.sumOf { it.second } - start.sumOf { it.second }
        println("Checked $prefix$phase players=${clients.size} packets=$packets bytes=$bytes")
        previous = phase
    }
}
