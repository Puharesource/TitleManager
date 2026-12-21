package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.ScoreFormat
import dev.tarkan.titlemanager.hud.SidebarPacket
import dev.tarkan.titlemanager.hud.SidebarRow
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class SidebarValueDeliveryTest {
    @Test
    fun `a balance change sends only the affected players score and static worlds stay idle`() {
        val files = mapOf(
            "advanced.yml" to "usingConfig: true",
            "sidebar.yml" to """
                textFormat: minimessage
                title: "<aqua>Shop</aqua>"
                rows:
                  - {text: Coins, value: "<green>%{balance}</green>", fallback: "Balance %{balance}"}
                  - ""
                  - Home
                worlds:
                  island: {rows: [{text: Coins, value: "<green>0</green>"}]}
            """.trimIndent(),
        )
        fun accounts(alice: Double) = IntegrationResponses(mapOf("Alice" to alice, "Bob" to 20.0))
        val trace = withViewerFiles(files) { folder ->
            scenario("1.20.4", folder, integrations = accounts(10.0)) {
                join("Alice")
                join("Bob")
                join("Claire", world = "island")
                advanceTo(5)
                fun rows(balance: Int) = listOf(SidebarRow("Coins", 2, "§a$balance"), SidebarRow("", null), SidebarRow("Home", null))
                assertEquals(rows(10), client("Alice").sidebar!!.rows)
                assertEquals(rows(20), client("Bob").sidebar!!.rows)
                assertEquals("§bShop", client("Claire").sidebar!!.title)
                val before = decoded("Alice").filterIsInstance<SidebarPacket>()
                val score = before.filterIsInstance<SidebarPacket.Score>().single { it.value == 2 }
                integrations(accounts(35.0))
                advanceTo(19)
                assertEquals(rows(10), client("Alice").sidebar!!.rows)
                advanceTo(25)
                assertEquals(rows(35), client("Alice").sidebar!!.rows)
                assertEquals(rows(20), client("Bob").sidebar!!.rows)
                assertEquals(listOf(SidebarRow("Coins", 0, "§a0")), client("Claire").sidebar!!.rows)
                assertEquals(listOf(score.copy(format = ScoreFormat.Fixed("§a35"))), decoded("Alice").filterIsInstance<SidebarPacket>().drop(before.size))
                advanceTo(200)
            }
        }
        assertEquals(1, trace.work(6L..200, "Alice", Display.SIDEBAR).packets)
        assertEquals(0, trace.work(6L..200, "Bob", Display.SIDEBAR).packets)
        assertEquals(HudWork(), trace.work(6L..200, "Claire", Display.SIDEBAR))
    }

    @Test
    fun `automatic delivery selects native formats or readable inline rows for the same layout`() {
        val yaml = """
            title: Stats
            showScores: true
            rows:
              - { text: Ping, value: "&a%{ping}ms", fallback: "Latency=%{ping}" }
              - { text: Player, value: "%{name}" }
              - { text: Place, scoreStyle: "&6&l" }
              - { text: Hidden, showScore: false }
              - Native
        """
        for (version in listOf("1.20.2", "1.20.4")) {
            withLayout(yaml, version) {
                val alice = join("Alice")
                advanceTo(5)
                if (version == "1.20.4") {
                    assertEquals(
                        listOf(
                            SidebarRow("Ping", 4, "§a0ms"),
                            SidebarRow("Player", 3, "Alice"),
                            SidebarRow("Place", 2, "§6§l2"),
                            SidebarRow("Hidden", null),
                            SidebarRow("Native", 0),
                        ),
                        client("Alice").sidebar!!.rows,
                    )
                    assertNull(hudWarning)
                } else {
                    assertEquals(
                        listOf(
                            SidebarRow("Latency=0", 4),
                            SidebarRow("Player Alice", 3),
                            SidebarRow("Place", 2),
                            SidebarRow("Hidden", 1),
                            SidebarRow("Native", 0),
                        ),
                        client("Alice").sidebar!!.rows,
                    )
                    val warning = assertNotNull(hudWarning)
                    assertContains(warning, "inline")
                    assertContains(warning, "cannot style")
                    assertContains(warning, "scores remain visible")
                }
                val replacement = api.setSidebar(alice, "Next", listOf("Native"))
                advanceTo(10)
                assertEquals(listOf(SidebarRow("Native", 0)), client("Alice").sidebar!!.rows)
                replacement.close()
                advanceTo(15)
                assertNull(client("Alice").sidebar)
            }
        }
    }

    @Test
    fun `changes beyond the visible inline limit do not resend clipped rows`() {
        for ((version, limit) in mapOf("1.8.8" to 32, "1.13" to 128, "1.17.1" to 128)) {
            val label = "A".repeat(limit - 2)
            withLayout(
                """
                title: Stats
                rows:
                  - { text: "$label", value: "%{displayname}" }
                  - { value: Ignored, fallback: "$label %{displayname}" }
            """,
                version,
            ) {
                join("Alice")
                advanceTo(5)
                fun rows(initial: String) = listOf(SidebarRow("$label $initial", 1), SidebarRow("$label $initial", 0))
                assertEquals(rows("A"), client("Alice").sidebar!!.rows)
                assertContains(assertNotNull(hudWarning), "$limit UTF-16")
                val before = decoded("Alice").filterIsInstance<SidebarPacket>()
                updatePlayer("Alice", displayName = "Andy")
                advanceTo(60)
                assertEquals(before, decoded("Alice").filterIsInstance<SidebarPacket>())
                updatePlayer("Alice", displayName = "Bob")
                advanceTo(120)
                assertEquals(rows("B"), client("Alice").sidebar!!.rows)
            }
        }
    }

    @Test
    fun `a value changes and clears without rewriting labels or exposing a score`() {
        for (adapter in listOf(null, "nms-v1_20_R3")) {
            withLayout(
                """
            title: Stats
            showScores: true
            rows:
              - { text: Same, value: "%{displayname}" }
              - { text: Same, value: "" }
              - { value: "&a%{ping}ms", showScore: false }
        """,
                adapter = adapter,
            ) {
                join("Alice")
                advanceTo(5)
                val rows = listOf(SidebarRow("Same", 2, "Alice"), SidebarRow("Same", null), SidebarRow("", 0, "§a0ms"))
                assertEquals(rows, client("Alice").sidebar!!.rows)
                val before = decoded("Alice").filterIsInstance<SidebarPacket>()
                val scores = before.filterIsInstance<SidebarPacket.Score>()
                assertTrue(scores.all { it.format != null && it.display == null }, scores.toString())
                val first = scores.single { it.value == 2 }
                updatePlayer("Alice", displayName = "")
                advanceTo(45)
                assertEquals(listOf(SidebarRow("Same", null)) + rows.drop(1), client("Alice").sidebar!!.rows)
                updatePlayer("Alice", displayName = "Other")
                advanceTo(100)
                assertEquals(listOf(SidebarRow("Same", 2, "Other")) + rows.drop(1), client("Alice").sidebar!!.rows)
                assertEquals(
                    listOf(first.copy(format = ScoreFormat.Blank), first.copy(format = ScoreFormat.Fixed("Other"))),
                    decoded("Alice").filterIsInstance<SidebarPacket>().drop(before.size),
                )
            }
        }
    }

    @Test
    fun `visible scores use the row style before the layout style`() {
        for (adapter in listOf(null, "nms-v1_20_R3")) {
            withLayout(
                """
            title: Stats
            showScores: true
            scoreStyle: "&8"
            rows:
              - { text: First, scoreStyle: "&6&l" }
              - Second
              - { text: Hidden, showScore: false }
              - { text: Fixed, value: "&a12", scoreStyle: "&b" }
              - { text: RGB, scoreStyle: "%{color:#fe5555}&o" }
        """,
                adapter = adapter,
            ) {
                join("Alice")
                advanceTo(5)
                assertEquals(
                    listOf(
                        SidebarRow("First", 4, "§6§l4"),
                        SidebarRow("Second", 3, "§83"),
                        SidebarRow("Hidden", null),
                        SidebarRow("Fixed", 1, "§a12"),
                        SidebarRow("RGB", 0, "§x§f§e§5§5§5§5§o0"),
                    ),
                    client("Alice").sidebar!!.rows,
                )
                assertEquals(
                    ScoreFormat.Styled("§6§l"),
                    decoded("Alice").filterIsInstance<SidebarPacket.Score>().single { it.value == 4 }.format,
                )
            }
        }
    }

    @Test
    fun `literal score styles fail reload and explain how to display text`() {
        withLayout("title: Valid\nrows: [Keep]") {
            join("Alice")
            advanceTo(5)
            val before = assertNotNull(client("Alice").sidebar)
            for (bad in listOf(
                """scoreStyle: "&6points"""",
                """rows: [{ text: Bad, scoreStyle: "abc&l" }]""",
                """worlds: { lobby: { scoreStyle: "&a " } }""",
            )) {
                val failure = assertFailsWith<dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException> {
                    reload(mapOf("scoreboard.yml" to bad))
                }
                val message = failure.message.orEmpty()
                assertContains(message, "scoreboard.yml")
                assertContains(message, "scoreStyle")
                assertContains(message, "value")
                assertEquals(before, client("Alice").sidebar)
            }
        }
    }

    @Test
    fun `inline values keep one separator and authored fallbacks replace the whole row`() {
        withLayout(
            """
            title: Stats
            rows:
              - { text: Ping, value: "%{ping}ms" }
              - { value: "%{name}" }
              - { text: Empty, value: "" }
              - { text: Unused, value: Other, fallback: "Latency=%{ping}" }
              - { value: "unused", fallback: "" }
        """,
            "1.20.2",
        ) {
            join("Alice")
            advanceTo(5)
            assertEquals(
                listOf("Ping 0ms", "Alice", "Empty", "Latency=0", ""),
                client("Alice").sidebar!!.rows.map { it.text },
            )
            updatePlayer("Alice", ping = 54)
            advanceTo(60)
            assertEquals(
                listOf(
                    SidebarRow("Ping 54ms", 4),
                    SidebarRow("Alice", 3),
                    SidebarRow("Empty", 2),
                    SidebarRow("Latency=54", 1),
                    SidebarRow("", 0),
                ),
                client("Alice").sidebar!!.rows,
            )
            assertContains(assertNotNull(hudWarning), "inline")
        }
    }

    @Test
    fun `continuous animations refresh both columns even when frames are faster than the interval`() {
        for (adapter in listOf(null, "nms-v1_20_R3")) {
            withLayout(
                """
            title: Stats
            updateIntervalMilliseconds: 150
            rows:
              - { text: "${'$'}{label}", value: "${'$'}{amount}" }
        """,
                adapter = adapter,
                animations = mapOf(
                    "label" to "[0;4;0]&bOne\n[0;4;0]&bTwo",
                    "amount" to "[0;2;0]&a10\n[0;2;0]&a20",
                ),
            ) {
                join("Alice")
                advanceTo(30)
                val packets = decoded("Alice").filterIsInstance<SidebarPacket>()
                // Bukkit registers an empty team and adds the member before setting the prefix.
                val teams = packets.filterIsInstance<SidebarPacket.Team>()
                val labels = if (adapter == null) teams.filter { it.mode == 2 } else teams
                assertEquals(setOf("§bOne", "§bTwo"), labels.map { it.prefix }.toSet())
                val scores = packets.filterIsInstance<SidebarPacket.Score>()
                assertEquals(setOf(ScoreFormat.Fixed("§a10"), ScoreFormat.Fixed("§a20")), scores.map { it.format }.toSet())
                assertTrue(scores.size <= 11, "At most one score update per interval")
            }
        }
    }

    @Test
    fun `fifteen positions send only visible frame changes and stop on toggle`() {
        val fixed = """  - { text: "<gradient:red:blue>AB</gradient>", value: "<gradient:blue:red>BA</gradient>" }""" + "\n"
        val frames = mapOf("amount" to "[0;10;0]<green>10</green>\n[0;10;0]<green>20</green>")
        for (version in listOf("1.20.2", "1.20.4")) {
            for (animated in listOf(false, true)) {
                val value = if (animated) "\${amount}" else "<green>10</green>"
                val middle = """  - { text: "<gray>%{name}</gray>", value: "$value", fallback: "Player %{name}" }"""
                val yaml = "textFormat: minimessage\ntitle: Stats\nrows:\n" +
                    fixed.repeat(7) + middle + "\n" + fixed.repeat(7)
                withLayout(yaml, version, frames) {
                    val alice = join("Alice").apply { isOp = true }
                    advanceTo(5)
                    val modern = version == "1.20.4"
                    val expected = (14 downTo 0).map { score ->
                        when {
                            score == 7 && modern -> SidebarRow("§7Alice", 7, "§a10")
                            score == 7 -> SidebarRow("Player Alice", 7)
                            modern -> SidebarRow("§cA§9B", score, "§9B§cA")
                            else -> SidebarRow("§cA§9B§r §9B§cA", score)
                        }
                    }
                    assertEquals(expected, client("Alice").sidebar!!.rows)
                    fun updates() = decoded("Alice").filterIsInstance<SidebarPacket>()
                    val setup = updates().size
                    advanceTo(105)
                    assertEquals(expected, client("Alice").sidebar!!.rows)
                    val changes = updates().drop(setup)
                    if (modern && animated) {
                        assertEquals(10, changes.size)
                        for ((index, packet) in changes.withIndex()) {
                            val score = assertIs<SidebarPacket.Score>(packet)
                            assertEquals(7, score.value)
                            assertEquals(ScoreFormat.Fixed(if (index % 2 == 0) "§a20" else "§a10"), score.format)
                        }
                    } else {
                        assertTrue(changes.isEmpty(), changes.toString())
                    }

                    command("tm sidebar toggle", alice)
                    advanceTo(110)
                    assertNull(client("Alice").sidebar)
                    val closed = updates()
                    advanceTo(210)
                    assertEquals(closed, updates())
                }
            }
        }
    }

    private fun withLayout(
        yaml: String,
        version: String = "1.20.4",
        animations: Map<String, String> = emptyMap(),
        adapter: String? = null,
        run: Scenario.() -> Unit,
    ) {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("advanced.yml").writeText("usingConfig: true\n")
            folder.resolve("scoreboard.yml").writeText(yaml.trimIndent())
            for ((name, frames) in animations) {
                val file = folder.resolve("animations/$name.txt")
                file.parentFile.mkdirs()
                file.writeText(frames)
            }
            scenario(version, folder, adapter, run = run)
        } finally {
            folder.deleteRecursively()
        }
    }
}
