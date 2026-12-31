package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.hud.Client
import dev.tarkan.titlemanager.hud.Sidebar
import dev.tarkan.titlemanager.hud.SidebarPacket
import dev.tarkan.titlemanager.hud.SidebarRow
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SidebarDeliveryTest {
    @Test
    fun `2_3_6 lines keep their displayed order and scores through upgrade and restart`(@TempDir folder: File) {
        val original = """
            config-version: 7
            using-config: true
            scoreboard:
              enabled: true
              title: Lobby
              lines:
              - Top
              - Same
              - ''
              - Same
              - Bottom
              disabled-worlds: [arena]
        """.trimIndent()
        folder.resolve("config.yml").writeText(original)
        // Tag 2.3.6, ScoreboardServiceSpigotNms: the first line gets size - 1 and the last gets 0.
        val expected = Sidebar(
            "Lobby",
            listOf(SidebarRow("Top", 4), SidebarRow("Same", 3), SidebarRow("", 2), SidebarRow("Same", 1), SidebarRow("Bottom", 0)),
        )
        repeat(2) {
            ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, folder.toPath())
            val trace = scenario("1.20.4", folder) {
                join("Alice")
                advanceTo(5)
                assertEquals(expected, client("Alice").sidebar)
                advanceTo(60)
                changeWorld("Alice", "arena")
                advanceTo(65)
                assertNull(client("Alice").sidebar)
            }
            assertEquals(HudWork(), trace.work(6L..59, "Alice", Display.SIDEBAR))
            assertEquals(original, folder.resolve("config.yml.legacy-backup").readText())
        }
    }

    @Test
    fun `legacy content keeps bottom-first order and the default Nether replacement`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("advanced.yml").writeText("usingConfig: true\n")
            val file = folder.resolve("scoreboard.yml")
            val legacy = "title: Old\ncontent: |-\n  Bottom\n\n  Top\n"
            file.writeText(legacy)
            scenario("1.20.4", folder) {
                join("Alice")
                advanceTo(5)
                val rows = listOf(SidebarRow("Top", 2), SidebarRow("", 1), SidebarRow("Bottom", 0))
                assertEquals(Sidebar("Old", rows), client("Alice").sidebar)
                changeWorld("Alice", "world_nether")
                advanceTo(10)
                val nether = assertNotNull(client("Alice").sidebar)
                assertEquals(10, nether.rows.size)
                assertEquals(9, nether.rows.first().score)
            }
            assertEquals(legacy, file.readText())
            file.writeText(legacy + "worlds: {}\nshowScores: false\n")
            scenario("1.20.4", folder) {
                join("Alice", world = "world_nether")
                advanceTo(5)
                assertEquals(
                    listOf(SidebarRow("Top", null), SidebarRow("", null), SidebarRow("Bottom", null)),
                    client("Alice").sidebar!!.rows,
                )
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `a fresh structured Sidebar shows the player before the online count in every world`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("advanced.yml").writeText("usingConfig: true\n")
            scenario("1.20.4", folder) {
                join("Alice")
                for ((index, world) in listOf("world", "world_nether", "world_the_end").withIndex()) {
                    if (index > 0) changeWorld("Alice", world)
                    advanceTo(5L * (index + 1))
                    val rows = assertNotNull(client("Alice").sidebar).rows
                    assertTrue(rows.all { it.score == null })
                    val name = rows.indexOfFirst { "Alice" in it.text }
                    val online = rows.indexOfFirst { "players" in it.text }
                    assertTrue(name >= 0 && name < online, rows.toString())
                }
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `structured scores hide on capable servers and remain visible with a warning on older servers`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("advanced.yml").writeText("usingConfig: true\n")
            folder.resolve("scoreboard.yml").writeText(
                """
                title: Order
                rows:
                  - Top
                  - { text: Middle, showScore: true }
                  - End
                """.trimIndent(),
            )
            for ((version, adapter) in listOf("1.20.4" to null, "1.20.4" to "nms-v1_20_R3", "1.20.2" to null)) {
                scenario(version, folder, adapter) {
                    join("Alice", world = "world_nether")
                    advanceTo(5)
                    val capable = version == "1.20.4"
                    val rows = listOf(
                        SidebarRow("Top", if (capable) null else 2),
                        SidebarRow("Middle", 1),
                        SidebarRow("End", if (capable) null else 0),
                    )
                    assertEquals(Sidebar("Order", rows), client("Alice").sidebar)
                    if (capable) assertNull(hudWarning) else assertContains(assertNotNull(hudWarning), "scores remain visible")
                    val before = decoded("Alice").filterIsInstance<SidebarPacket>()
                    advanceTo(60)
                    assertEquals(before, decoded("Alice").filterIsInstance<SidebarPacket>())
                }
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `invalid structured layouts leave all fifteen active rows on screen`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("advanced.yml").writeText("usingConfig: true\n")
            val full = "title: Full\nrows:\n" + "  - \"\"\n".repeat(15)
            folder.resolve("scoreboard.yml").writeText(full)
            scenario("1.20.4", folder) {
                join("Alice")
                advanceTo(5)
                val before = assertNotNull(client("Alice").sidebar)
                assertEquals(15, before.rows.size)
                for ((bad, message) in listOf(
                    full + "worlds:\n  lobby:\n    rows:\n      - {value: coins, fallback: '\${missing}'}\n" to "worlds.lobby.rows[0].fallback",
                    "rows: [{text: Never, fallback: '\${absent}'}]" to "rows[0].fallback",
                    full + "  - Extra\n" to "16",
                    full + "content: \"\"\n" to "content",
                    full + "worlds:\n  lobby: { content: Legacy, rows: [] }\n" to "content",
                )) {
                    val error = assertFailsWith<dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException> {
                        reload(mapOf("scoreboard.yml" to bad))
                    }
                    assertContains(error.message.orEmpty(), "scoreboard.yml")
                    assertContains(error.message.orEmpty(), message)
                    assertEquals(before, client("Alice").sidebar)
                }
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `structured rows preserve reading order and blank slots when changing worlds`() {
        val config = kotlin.io.path.createTempDirectory().toFile()
        try {
            config.resolve("advanced.yml").writeText("usingConfig: true\n")
            config.resolve("scoreboard.yml").writeText(
                """
                title: Home
                showScores: true
                rows:
                  - Top
                  - { text: Same }
                  - ""
                  - Same
                worlds:
                  world_nether:
                    title: Nether
                  lobby:
                    rows: [Lobby]
                  world_the_end:
                    enabled: false
                """.trimIndent(),
            )
            scenario("1.20.4", config) {
                join("Alice")
                advanceTo(5)
                val rows = listOf(SidebarRow("Top", 3), SidebarRow("Same", 2), SidebarRow("", 1), SidebarRow("Same", 0))
                assertEquals(Sidebar("Home", rows), client("Alice").sidebar)
                changeWorld("Alice", "world_nether")
                advanceTo(10)
                assertEquals(Sidebar("Nether", rows), client("Alice").sidebar)
                changeWorld("Alice", "lobby")
                advanceTo(15)
                assertEquals(Sidebar("Home", listOf(SidebarRow("Lobby", 0))), client("Alice").sidebar)
                changeWorld("Alice", "world_the_end")
                advanceTo(20)
                assertNull(client("Alice").sidebar)
            }
        } finally {
            config.deleteRecursively()
        }
    }

    @Test
    fun `sidebar clipping reports each field and its limit once`() {
        for ((version, limit) in mapOf("1.8.8" to 32, "1.13" to 128, "1.17.1" to 128)) {
            scenario(version) {
                val long = "Q".repeat(limit + 1)
                api.sidebars.show(join("Alice"), long, listOf(long, long))
                advanceTo(3)
                val warning = assertNotNull(hudWarning)
                assertContains(warning, "sidebar heading")
                assertContains(warning, "sidebar row")
                assertEquals(2, Regex("$limit").findAll(warning).count())
                assertEquals("Q".repeat(limit), client("Alice").sidebar!!.rows.first().text)
            }
        }
    }

    @Test
    fun `Spigot 1_17 uses both 64 character fields`() {
        scenario("1.17.1") {
            val prefix = "A".repeat(64)
            val suffix = "B".repeat(64)
            val alice = join("Alice")
            api.sidebars.show(alice, "Stats", listOf(prefix, prefix + "B", prefix + suffix))
            advanceTo(3)
            assertEquals(listOf(prefix + suffix, prefix + "B", prefix), client("Alice").sidebar!!.rows.map { it.text })
            assertNull(hudWarning)
        }
    }

    private val versions = listOf("1.8.8", "1.12.2", "1.13") +
        titleTargets.filter { it.release.protocol >= 755 }.map { it.version }

    @Test
    fun `sidebar sessions preserve repeated and blank rows in descending score order and replace only their owner`() {
        for (version in versions) {
            scenario(version) {
                val alice = join("Alice")
                join("Bob")
                val first = api.sidebars.show(alice, "Stats", listOf("End", "", "End", "Start"))
                advanceTo(2)
                assertEquals(
                    Sidebar(
                        "Stats",
                        listOf(
                            SidebarRow("Start", 3),
                            SidebarRow("End", 2),
                            SidebarRow("", 1),
                            SidebarRow("End", 0),
                        ),
                    ),
                    client("Alice").sidebar,
                )
                val count = packets("Alice").size
                advanceTo(100)
                assertEquals(count, packets("Alice").size, "unchanged rows")
                val session = api.sidebars.show(alice, "Next", listOf("End"))
                first.close()
                advanceTo(102)
                assertEquals(Sidebar("Next", listOf(SidebarRow("End", 0))), client("Alice").sidebar)
                session.close()
                advanceTo(104)
                assertNull(client("Alice").sidebar)
                val objectives = decoded("Alice").filterIsInstance<SidebarPacket.Objective>().filter { it.mode != 2 }
                assertEquals(listOf(0, 1, 0, 1), objectives.map { it.mode })
                assertNotEquals(objectives.first().name, objectives.last().name)
                assertEquals(objectives[0].name, objectives[1].name)
                assertEquals(objectives[2].name, objectives[3].name)
                assertTrue(packets("Bob").isEmpty())
            }
        }
    }

    @Test
    fun `Spigot 1_13 raises heading and both team field limits`() {
        for ((version, limit) in mapOf("1.12.2" to 16, "1.13" to 64)) {
            scenario(version) {
                val alice = join("Alice")
                val line = "P".repeat(limit) + "S".repeat(limit) + "!"
                api.sidebars.show(alice, "H".repeat(limit * 2 + 1), listOf(line))
                advanceTo(2)
                val team = decoded("Alice").filterIsInstance<SidebarPacket.Team>().last()
                assertEquals("H".repeat(2 * limit), client("Alice").sidebar!!.title)
                assertEquals("P".repeat(limit), team.prefix)
                assertEquals("S".repeat(limit), team.suffix)
            }
        }
    }

    @Test
    fun `a split never cuts a formatting pair and active styles resume after the entry`() {
        for ((version, limit) in mapOf("1.12.2" to 16, "1.13" to 64)) {
            scenario(version) {
                val split = "a".repeat(limit - 1)
                val styled = "b".repeat(limit - 4)
                val heading = "H".repeat(limit * 2 - 1)
                api.sidebars.show(join("Alice"), heading + "&aX", listOf(split + "&aNext", "&a&l" + styled + "Bold"))
                advanceTo(2)
                assertEquals(heading, client("Alice").sidebar!!.title)
                val updates = decoded("Alice").filterIsInstance<SidebarPacket.Team>().filter { it.mode == 2 }
                assertEquals(split, updates.last { it.name == "§1" }.prefix)
                assertEquals("§aNext", updates.last { it.name == "§1" }.suffix)
                assertEquals("§a§lBold", updates.last { it.name == "§2" }.suffix)
            }
        }
    }

    @Test
    fun `toggling restores the configured sidebar and overflow leaves all fifteen rows intact`() {
        val config = kotlin.io.path.createTempDirectory().toFile()
        try {
            config.resolve("advanced.yml").writeText("usingConfig: true\n")
            config.resolve("scoreboard.yml").writeText("enabled: true\ntitle: Restored\ncontent: Coins\n")
            for (version in versions) {
                scenario(version, config) {
                    val alice = join("Alice").apply { isOp = true }
                    val session = api.sidebars.show(alice, "Full", List(15) { "Row" })
                    advanceTo(2)
                    assertFailsWith<IllegalArgumentException> { api.sidebars.show(alice, "Overflow", List(16) { "" }) }
                    assertEquals((14 downTo 0).toList(), client("Alice").sidebar!!.rows.map { it.score })
                    command("tm sidebar toggle", alice)
                    advanceTo(4)
                    assertEquals("Full", client("Alice").sidebar?.title)
                    session.close()
                    assertNull(client("Alice").sidebar)
                    command("tm sidebar toggle", alice)
                    advanceTo(6)
                    assertEquals(Sidebar("Restored", listOf(SidebarRow("Coins", 0))), client("Alice").sidebar)
                }
            }
        } finally {
            config.deleteRecursively()
        }
    }

    @Test
    fun `automatic and forced adapter replays reproduce every sidebar byte`() {
        for (version in versions) {
            fun run(adapter: String?) = scenario(version, adapter = adapter) {
                val alice = join("Alice")
                val session = api.sidebars.show(alice, "Stats", listOf("TitleManager"))
                advanceTo(2)
                session.close()
            }
            val automatic = run(null)
            run(null).assertMatches(automatic)
            run(automatic.adapter).assertMatches(automatic)
            if (version == "1.20.2" || version == "1.20.4") {
                val adapter = if (version == "1.20.2") "nms-v1_20_R2" else "nms-v1_20_R3"
                val forced = run(adapter)
                run(adapter).assertMatches(forced)
                val packets = forced.packets.map(Client(version)::receive)
                assertEquals(listOf(0, null), packets.filterIsInstance<SidebarPacket.Score>().map { it.value })
                assertEquals(listOf(0, 1), packets.filterIsInstance<SidebarPacket.Team>().map { it.mode })
                assertNull(forced.client("Alice").sidebar)
            }
        }
    }
}
