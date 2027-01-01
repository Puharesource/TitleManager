package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.Client
import dev.tarkan.titlemanager.hud.PlayerListPacket
import dev.tarkan.titlemanager.hud.Sidebar
import kotlinx.serialization.json.Json

internal const val BENCHMARK_VERSION = "1.20.4"

internal fun benchmarkWorkloads(players: Int): List<BenchmarkWorkload> {
    require(players in 1..1000) { "Select 1–1000 players. Idle always has zero." }
    fun displays(header: String, footer: String, rows: List<String>) = mapOf(
        "player-list.yml" to "enabled: true\nheader: '$header'\nfooter: '$footer'\n",
        "scoreboard.yml" to "enabled: true\ntitle: '$header'\ncontent: |-\n  ${rows.joinToString("\n  ")}\n",
    )
    // Use the same input files at startup and activation, even if the plugin now generates more files.
    val fixture = Json.decodeFromString<Map<String, String>>(
        checkNotNull(BenchmarkWorkload::class.java.getResource("/benchmark-4c4dcaaa.json")).readText(),
    )
    val frame = "\${pulse}"
    return listOf(
        BenchmarkWorkload("idle", 0, fixture),
        BenchmarkWorkload("static", players, fixture + displays("Welcome", "Lobby", listOf("News", "Rules"))),
        BenchmarkWorkload("default", players, fixture),
        BenchmarkWorkload(
            "heavy",
            players,
            fixture + displays(frame, frame, List(15) { "Row $it $frame" }) +
                ("animations/pulse.txt" to "[0;1;0]Blue\n[0;1;0]Gold\n"),
        ),
        BenchmarkWorkload(
            "placeholders",
            players,
            fixture + displays(
                "%{name} %hud_rank%",
                "%{online} online %{server-time}",
                listOf("%{name}", "%hud_rank%", "%{server-time}"),
            ),
        ),
    )
}

internal fun visibilityWorkload(players: Int): BenchmarkWorkload {
    require(players in 1..1000)
    return BenchmarkWorkload(
        "visibility",
        players,
        mapOf(
            "player-list.yml" to "header: '%{name}'\nfooter: '%{safe-online}/%{online}'\n",
            "scoreboard.yml" to "title: Players\ncontent: '%{safe-online}'\n",
        ),
    )
}

internal class BenchmarkWorkload(
    val name: String,
    val players: Int,
    private val overrides: Map<String, String> = emptyMap(),
) {
    private val names = (1..players).map { "Player$it" }
    private val integrations = if (name == "placeholders") {
        IntegrationResponses(ranks = names.associateWith { "Rank$it" })
    } else {
        IntegrationResponses()
    }

    fun run(block: Scenario.(Map<String, String>) -> Unit) = withScenarioFiles(overrides) { directory ->
        val files = ScenarioFiles(directory)
        val configured = if (name == "shipped") {
            // A standard startup installs the bundled animation files before API-only setup.
            files.initialize(mapOf("config.yml" to checkNotNull(javaClass.getResource("/DefaultConfigs/config.yml")).readText()))
            scenario(BENCHMARK_VERSION, directory) {}
            "config.yml" to files.read().getValue("config.yml").also {
                val disabled = it.replace("mode: standard", "mode: api-only")
                check(it != disabled)
                files.save("config.yml", disabled)
            }
        } else {
            "advanced.yml" to "usingConfig: true\n"
        }
        scenario(BENCHMARK_VERSION, directory, integrations = integrations) {
            capacity(maxOf(1, players))
            names.forEach { join(it) }
            if (name == "visibility" || name == "shipped") {
                for (i in 1 until players step 2) visibility(names[i], names.first(), false)
            }
            advanceTo(5)
            // Enable the HUD on existing players to avoid measuring welcome messages.
            val inputs = if (name == "shipped" || name == "visibility") files.read() else overrides
            block(inputs + configured)
        }
    }

    fun validate() {
        val trace = run { inputs ->
            reload(inputs)
            advanceTo(30)
        }
        check(trace.environment!!.online.size == players)
        val byPlayer = trace.packets.groupBy { it.recipient }
        check(byPlayer.keys == names.toSet()) { "$name: unexpected packet recipients ${byPlayer.keys}" }
        for ((player, packets) in byPlayer) {
            val client = Client(trace.version).apply { playerListOpen = true }
            val frames = packets.map(client::receive).filterIsInstance<PlayerListPacket.HeaderFooter>().distinct()
            val (header, footer) = client.playerList!!
            val sidebar = checkNotNull(client.sidebar) { "$name: missing Sidebar for $player" }
            val valid = ExpectedHud(player, header, footer, sidebar, frames).matches()
            check(valid) { "$name: unexpected HUD for $player: $header / $footer / $sidebar, ${frames.size} frames" }
        }
    }

    private inner class ExpectedHud(
        val player: String,
        val header: String,
        val footer: String,
        val sidebar: Sidebar,
        val frames: List<PlayerListPacket.HeaderFooter>,
    ) {
        private val rows = sidebar.rows.map { it.text }
        private val visible = players - (player.removePrefix("Player").toInt() + 1) % 2

        fun matches(): Boolean = when (name) {
            "static" -> header == "Welcome" && footer == "Lobby" && sidebar.title == header && rows == listOf("Rules", "News")
            "default" -> historical()
            "shipped" -> shipped()
            "heavy" -> heavy()
            "visibility" -> header == player && footer == "$visible/$players" && rows == listOf("$visible")
            "placeholders" -> placeholders()
            else -> false
        }

        private fun historical() = frames.size > 1 && "My Server" in header.plain() &&
            "Online Players" in footer.plain() && "My Server" in sidebar.title.plain() &&
            rows.any { it.plain() == player } && sidebar.rows.all { it.score != null }

        private fun shipped() = frames.map { it.header }.distinct().size > 1 && header.plain() == "Skyhaven" &&
            footer.plain() == "Online  $visible   •   Time  00:00" && sidebar.title.plain() == "Status" &&
            rows.map { it.plain() } == listOf("Player", "Online", "Time") &&
            sidebar.rows.map { it.value.plain() } == listOf(player, "$visible", "00:00")

        private fun heavy() = frames.map { it.header }.toSet() == setOf("Blue", "Gold") &&
            frames.map { it.footer }.toSet() == setOf("Blue", "Gold") &&
            sidebar.title in setOf("Blue", "Gold") && rows.size == 15 &&
            rows.reversed().withIndex().all { (i, row) -> row == "Row $i Blue" || row == "Row $i Gold" }

        private fun placeholders() = header == "$player Rank$player" && footer.startsWith("$players online ") &&
            player in rows && "Rank$player" in rows && "%{" !in footer
    }

    private fun String.plain() = replace(Regex("§."), "")
}
