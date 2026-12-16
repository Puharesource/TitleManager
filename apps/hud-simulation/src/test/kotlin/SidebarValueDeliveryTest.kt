package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.ScoreFormat
import dev.tarkan.titlemanager.hud.SidebarPacket
import dev.tarkan.titlemanager.hud.SidebarRow
import kotlin.test.*

class SidebarValueDeliveryTest {
    @Test
    fun `a value changes and clears without rewriting labels or exposing a score`() {
        withLayout("""
            title: Stats
            showScores: true
            rows:
              - { text: Same, value: "%{displayname}" }
              - { text: Same, value: "" }
              - { value: "&a%{ping}ms", showScore: false }
        """) {
            join("Alice")
            advanceTo(5)
            val rows = listOf(SidebarRow("Same", 2, "Alice"), SidebarRow("Same", null), SidebarRow("", 0, "§a0ms"))
            assertEquals(rows, client("Alice").sidebar!!.rows)
            val before = decoded("Alice").filterIsInstance<SidebarPacket>()
            val first = before.filterIsInstance<SidebarPacket.Score>().single { it.value == 2 }
            updatePlayer("Alice", displayName = "")
            advanceTo(45)
            assertEquals(listOf(SidebarRow("Same", null)) + rows.drop(1), client("Alice").sidebar!!.rows)
            updatePlayer("Alice", displayName = "Other")
            advanceTo(100)
            assertEquals(listOf(SidebarRow("Same", 2, "Other")) + rows.drop(1), client("Alice").sidebar!!.rows)
            assertEquals(listOf(first.copy(format = ScoreFormat.Blank), first.copy(format = ScoreFormat.Fixed("Other"))),
                decoded("Alice").filterIsInstance<SidebarPacket>().drop(before.size))
        }
    }

    @Test
    fun `visible scores use the row style before the layout style`() {
        withLayout("""
            title: Stats
            showScores: true
            scoreStyle: "&8"
            rows:
              - { text: First, scoreStyle: "&6&l" }
              - Second
              - { text: Hidden, showScore: false }
              - { text: Fixed, value: "&a12", scoreStyle: "&b" }
              - { text: RGB, scoreStyle: "%{color:#fe5555}&o" }
        """) {
            join("Alice")
            advanceTo(5)
            assertEquals(listOf(
                SidebarRow("First", 4, "§6§l4"), SidebarRow("Second", 3, "§83"),
                SidebarRow("Hidden", null), SidebarRow("Fixed", 1, "§a12"),
                SidebarRow("RGB", 0, "§x§f§e§5§5§5§5§o0")
            ), client("Alice").sidebar!!.rows)
            assertEquals(ScoreFormat.Styled("§6§l"),
                decoded("Alice").filterIsInstance<SidebarPacket.Score>().single { it.value == 4 }.format)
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
                """worlds: { lobby: { scoreStyle: "&a " } }"""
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
        withLayout("""
            title: Stats
            rows:
              - { text: Ping, value: "%{ping}ms" }
              - { value: "%{name}" }
              - { text: Empty, value: "" }
              - { text: Unused, value: Other, fallback: "Latency=%{ping}" }
              - { value: "unused", fallback: "" }
        """, "1.20.2") {
            join("Alice")
            advanceTo(5)
            assertEquals(listOf("Ping 0ms", "Alice", "Empty", "Latency=0", ""),
                client("Alice").sidebar!!.rows.map { it.text })
            updatePlayer("Alice", ping = 54)
            advanceTo(60)
            assertEquals(listOf(
                SidebarRow("Ping 54ms", 4), SidebarRow("Alice", 3), SidebarRow("Empty", 2),
                SidebarRow("Latency=54", 1), SidebarRow("", 0)
            ), client("Alice").sidebar!!.rows)
            assertContains(assertNotNull(hudWarning), "inline")
        }
    }

    @Test
    fun `continuous animations refresh both columns even when frames are faster than the interval`() {
        withLayout("""
            title: Stats
            updateIntervalMilliseconds: 150
            rows:
              - { text: "${'$'}{label}", value: "${'$'}{amount}" }
        """, animations = mapOf(
            "label" to "[0;4;0]&bOne\n[0;4;0]&bTwo",
            "amount" to "[0;2;0]&a10\n[0;2;0]&a20"
        )) {
            join("Alice")
            advanceTo(30)
            val packets = decoded("Alice").filterIsInstance<SidebarPacket>()
            assertEquals(setOf("§bOne", "§bTwo"), packets.filterIsInstance<SidebarPacket.Team>().map { it.prefix }.toSet())
            val scores = packets.filterIsInstance<SidebarPacket.Score>()
            assertEquals(setOf(ScoreFormat.Fixed("§a10"), ScoreFormat.Fixed("§a20")), scores.map { it.format }.toSet())
            assertTrue(scores.size <= 11, "At most one score update per interval")
        }
    }

    private fun withLayout(
        yaml: String,
        version: String = "1.20.4",
        animations: Map<String, String> = emptyMap(),
        run: Scenario.() -> Unit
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
            scenario(version, folder, if (version == "1.20.4") "nms-v1_20_R3" else null, run = run)
        } finally {
            folder.deleteRecursively()
        }
    }
}
