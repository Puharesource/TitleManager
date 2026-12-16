package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.Sidebar
import dev.tarkan.titlemanager.hud.Client
import dev.tarkan.titlemanager.hud.SidebarPacket
import dev.tarkan.titlemanager.hud.SidebarRow
import kotlin.test.*

class SidebarDeliveryTest {
    @Test
    fun `sidebar clipping reports each field and its limit once`() {
        for ((version, limit) in mapOf("1.8.8" to 32, "1.13" to 128, "1.17.1" to 128)) {
            scenario(version) {
                val long = "Q".repeat(limit + 1)
                api.setSidebar(join("Alice"), long, listOf(long, long))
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
            api.setSidebar(alice, "Stats", listOf(prefix, prefix + "B", prefix + suffix))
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
                val first = api.setSidebar(alice, "Stats", listOf("End", "", "End", "Start"))
                advanceTo(2)
                assertEquals(Sidebar("Stats", listOf(
                    SidebarRow("Start", 3), SidebarRow("End", 2), SidebarRow("", 1), SidebarRow("End", 0)
                )), client("Alice").sidebar)
                val count = packets("Alice").size
                advanceTo(100)
                assertEquals(count, packets("Alice").size, "unchanged rows")
                api.setSidebar(alice, "Next", listOf("End"))
                first.close()
                advanceTo(102)
                assertEquals(Sidebar("Next", listOf(SidebarRow("End", 0))), client("Alice").sidebar)
                api.clearSidebar(alice)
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
                api.setSidebar(alice, "H".repeat(limit * 2 + 1), listOf(line))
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
                api.setSidebar(join("Alice"), heading + "&aX", listOf(split + "&aNext", "&a&l" + styled + "Bold"))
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
            config.resolve("scoreboard.yml").writeText("enabled: true\ntitle: Restored\ncontent: Coins\n")
            for (version in versions) {
                scenario(version, config) {
                    val alice = join("Alice").apply { isOp = true }
                    api.setSidebar(alice, "Full", List(15) { "Row" })
                    advanceTo(2)
                    assertFailsWith<IllegalArgumentException> { api.setSidebar(alice, "Overflow", List(16) { "" }) }
                    assertEquals((14 downTo 0).toList(), client("Alice").sidebar!!.rows.map { it.score })
                    command("tm sidebar toggle", alice)
                    advanceTo(4)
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
                api.setSidebar(alice, "Stats", listOf("TitleManager"))
                advanceTo(2)
                api.clearSidebar(alice)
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
