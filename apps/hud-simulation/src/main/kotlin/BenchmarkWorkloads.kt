package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.Client
import dev.tarkan.titlemanager.hud.PlayerListPacket

internal const val benchmarkVersion = "1.20.4"

internal fun benchmarkWorkloads(players: Int): List<BenchmarkWorkload> {
    require(players in 1..1000) { "Select 1–1000 players. Idle always has zero." }
    fun displays(header: String, footer: String, rows: List<String>) = mapOf(
        "player-list.yml" to "enabled: true\nheader: '$header'\nfooter: '$footer'\n",
        "scoreboard.yml" to "enabled: true\ntitle: '$header'\ncontent: |-\n  ${rows.joinToString("\n  ")}\n"
    )
    val frame = "\${pulse}"
    return listOf(
        BenchmarkWorkload("idle", 0),
        BenchmarkWorkload("static", players, displays("Welcome", "Lobby", listOf("News", "Rules"))),
        BenchmarkWorkload("default", players),
        BenchmarkWorkload("heavy", players, displays(frame, frame, List(15) { "Row $it $frame" }) +
            ("animations/pulse.txt" to "[0;1;0]Blue\n[0;1;0]Gold\n")),
        BenchmarkWorkload("placeholders", players, displays(
            "%{name} %hud_rank%", "%{online} online %{server-time}", listOf("%{name}", "%hud_rank%", "%{server-time}")
        ))
    )
}

internal fun visibilityWorkload(players: Int): BenchmarkWorkload {
    require(players in 1..1000)
    return BenchmarkWorkload("visibility", players, mapOf(
        "player-list.yml" to "header: '%{name}'\nfooter: '%{safe-online}/%{online}'\n",
        "scoreboard.yml" to "title: Players\ncontent: '%{safe-online}'\n"
    ))
}

internal class BenchmarkWorkload(
    val name: String,
    val players: Int,
    private val overrides: Map<String, String> = emptyMap()
) {
    private val names = (1..players).map { "Player$it" }
    private val integrations = if (name == "placeholders") {
        IntegrationResponses(ranks = names.associateWith { "Rank$it" })
    } else IntegrationResponses()

    fun run(block: Scenario.(Map<String, String>) -> Unit) =
        withViewerFiles(overrides) { directory ->
            scenario(benchmarkVersion, directory, integrations = integrations) {
                capacity(maxOf(1, players))
                names.forEach { join(it) }
                if (name == "visibility") {
                    for (i in 1 until players step 2) visibility(names[i], names.first(), false)
                }
                advanceTo(5)
                // Enable the HUD on existing players to avoid measuring welcome messages.
                val inputs = ViewerFiles(directory).read() + ("advanced.yml" to "usingConfig: true\n")
                block(inputs)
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
            val rows = sidebar.rows.map { it.text }
            val valid = when (name) {
                "static" -> header == "Welcome" && footer == "Lobby" &&
                    sidebar.title == header && rows == listOf("Rules", "News")
                "default" -> frames.size > 1 && "My Server" in header.plain() &&
                    "Online Players" in footer.plain() && "My Server" in sidebar.title.plain() &&
                    rows.any { it.plain() == player }
                "heavy" -> frames.map { it.header }.toSet() == setOf("Blue", "Gold") &&
                    frames.map { it.footer }.toSet() == setOf("Blue", "Gold") &&
                    sidebar.title in setOf("Blue", "Gold") && rows.size == 15 &&
                    rows.reversed().withIndex().all { (i, row) -> row == "Row $i Blue" || row == "Row $i Gold" }
                "visibility" -> {
                    val visible = players - (player.removePrefix("Player").toInt() + 1) % 2
                    header == player && footer == "$visible/$players" && rows == listOf("$visible")
                }
                "placeholders" -> header == "$player Rank$player" && footer.startsWith("$players online ") &&
                    player in rows && "Rank$player" in rows && "%{" !in footer
                else -> false
            }
            check(valid) { "$name: unexpected HUD for $player: $header / $footer / $sidebar, ${frames.size} frames" }
        }
    }

    private fun String.plain() = replace(Regex("§."), "")
}
