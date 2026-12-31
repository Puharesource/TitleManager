package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.sidebar
import dev.tarkan.titlemanager.hud.Sidebar
import dev.tarkan.titlemanager.hud.SidebarPacket
import dev.tarkan.titlemanager.hud.SidebarRow
import dev.tarkan.titlemanager.text.richText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ManagedSidebarTest {
    @Test
    fun `Kotlin caller keeps two columns in place as placeholders change`() {
        scenario("1.20.4") {
            val alice = join("Alice")
            val session = api.sidebars.show(
                alice,
                sidebar {
                    title("Stats for %{name}")
                    row("Ping", "%{ping}ms")
                    emptyRow()
                    row("End")
                },
            )
            advanceTo(5)
            fun expected(ping: Int) = Sidebar(
                "Stats for Alice",
                listOf(
                    SidebarRow("Ping", 2, "${ping}ms"),
                    SidebarRow("", null),
                    SidebarRow("End", null),
                ),
            )
            assertEquals(expected(0), client("Alice").sidebar)
            val sent = decoded("Alice").filterIsInstance<SidebarPacket>()
            updatePlayer("Alice", ping = 54)
            advanceTo(60)
            assertEquals(expected(54), client("Alice").sidebar)
            assertIs<SidebarPacket.Score>(decoded("Alice").filterIsInstance<SidebarPacket>().drop(sent.size).single())
            session.close()
            advanceTo(65)
            assertNull(client("Alice").sidebar)
        }
    }

    @Test
    fun `Java caller controls score visibility and styling or supplies an inline replacement`() {
        for (version in listOf("1.20.4", "1.20.2")) {
            scenario(version) {
                val alice = join("Alice")
                val session = SidebarExample.show(api, alice)
                advanceTo(5)
                val rows = if (version == "1.20.4") {
                    listOf(
                        SidebarRow("First", 4, "§6§l4"),
                        SidebarRow("Second", 3, "§83"),
                        SidebarRow("Caption", null),
                        SidebarRow("Empty", null),
                        SidebarRow("", 0, "§bAlice"),
                    )
                } else {
                    listOf(
                        SidebarRow("First", 4),
                        SidebarRow("Second", 3),
                        SidebarRow("Caption", 2),
                        SidebarRow("Empty", 1),
                        SidebarRow("Player Alice", 0),
                    )
                }
                assertEquals(Sidebar("§bStats", rows), client("Alice").sidebar)
                if (version == "1.20.2") assertContains(assertNotNull(hudWarning), "inline")
                session.close()
                advanceTo(10)
                assertNull(client("Alice").sidebar)
            }
        }
    }

    @Test
    fun `literal rich spans and Sidebar MiniMessage templates can share either column`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("scoreboard.yml").writeText("textFormat: minimessage")
            for (version in listOf("1.20.4", "1.20.2")) {
                scenario(version, folder) {
                    val alice = join("Alice")
                    api.sidebars.show(
                        alice,
                        sidebar {
                            title(richText("Stats", color = "aqua"))
                            row {
                                text(richText("%{name}", bold = true))
                                value("<green>%{name}</green>")
                                fallback(richText("Inline %{name}", color = "gold"))
                            }
                            row("<gray>Literal</gray>", richText("<red>Hi", color = "yellow"))
                            row {
                                text("Position")
                                showScore(true)
                                scoreStyle("<gold><bold>")
                            }
                        },
                    )
                    advanceTo(5)
                    val rows = if (version == "1.20.4") {
                        listOf(
                            SidebarRow("§l%{name}", 2, "§aAlice"),
                            SidebarRow("§7Literal", 1, "§e<red>Hi"),
                            SidebarRow("Position", 0, "§6§l0"),
                        )
                    } else {
                        listOf(
                            SidebarRow("§6Inline %{name}", 2),
                            SidebarRow("§7Literal§r §e<red>Hi", 1),
                            SidebarRow("Position", 0),
                        )
                    }
                    assertEquals(Sidebar("§bStats", rows), client("Alice").sidebar)
                    val sent = decoded("Alice").filterIsInstance<SidebarPacket>()
                    advanceTo(105)
                    assertEquals(sent, decoded("Alice").filterIsInstance<SidebarPacket>())
                }
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `invalid replacements leave all fifteen positions and their original session active`() {
        scenario("1.20.4") {
            val alice = join("Alice")
            val full = sidebar {
                title("Full")
                showScores(true)
                repeat(15) { row("Same") }
            }
            val session = api.sidebars.show(alice, full)
            advanceTo(5)
            val expected = Sidebar("Full", (14 downTo 0).map { SidebarRow("Same", it) })
            assertEquals(expected, client("Alice").sidebar)
            assertFailsWith<IllegalArgumentException> { sidebar { repeat(16) { emptyRow() } } }
            for (bad in listOf(
                sidebar { scoreStyle("&6points") },
                sidebar { row { scoreStyle("points") } },
            )) {
                val error = assertFailsWith<IllegalArgumentException> { api.sidebars.show(alice, bad) }
                assertContains(error.message.orEmpty(), "scoreStyle")
                assertContains(error.message.orEmpty(), "value")
            }
            advanceTo(10)
            assertEquals(expected, client("Alice").sidebar)
            session.close()
            advanceTo(15)
            assertNull(client("Alice").sidebar)
        }
    }

    @Test
    fun `the old JVM signature and source callers keep bottom-first rows when replacing a structured session`() {
        scenario("1.20.4") {
            val alice = join("Alice")
            val first = api.sidebars.show(alice, sidebar { row("Old", "%{name}") })
            advanceTo(5)
            val linked = SidebarExample.legacyBinary(api, alice)
            first.close()
            advanceTo(10)
            val expected = Sidebar("§bLegacy", listOf(SidebarRow("Top", 1), SidebarRow("Bottom", 0)))
            assertEquals(expected, client("Alice").sidebar)
            val source = api.sidebars.show(alice, title = "&bLegacy", lines = listOf("Bottom", "Top"))
            linked.close()
            advanceTo(15)
            assertEquals(expected, client("Alice").sidebar)
            val current = api.sidebars.show(alice, sidebar { row("New") })
            source.close()
            advanceTo(20)
            assertEquals(listOf(SidebarRow("New", null)), client("Alice").sidebar!!.rows)
            current.close()
            current.close()
            advanceTo(25)
            assertNull(client("Alice").sidebar)
        }
    }

    @Test
    fun `disconnect stops live updates and a previous connection cannot clear the new session`() {
        scenario("1.20.4") {
            val first = api.sidebars.show(join("Alice"), sidebar { row("Online", "%{online}") })
            advanceTo(5)
            assertEquals("1", client("Alice").sidebar!!.rows.single().value)
            disconnect("Alice")
            val sent = decoded("Alice").filterIsInstance<SidebarPacket>()
            join("Bob")
            join("Eve")
            advanceTo(65)
            assertEquals(sent, decoded("Alice").filterIsInstance<SidebarPacket>())
            val returning = join("Alice")
            val active = api.sidebars.show(returning, sidebar { row("Name", "%{name}") })
            first.close()
            advanceTo(70)
            assertEquals(listOf(SidebarRow("Name", 0, "Alice")), client("Alice").sidebar!!.rows)
            active.close()
            active.close()
            advanceTo(75)
            assertNull(client("Alice").sidebar)
        }
    }

    @Test
    fun `invalid formatting is rejected before the previous Sidebar is removed`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("scoreboard.yml").writeText("textFormat: minimessage")
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                api.sidebars.show(alice, sidebar { row("Keep") })
                advanceTo(5)
                for ((field, invalid) in listOf(
                    "rows[0].fallback" to sidebar {
                        row {
                            value("Hi")
                            fallback("\${absent}")
                        }
                    },
                    "value" to sidebar { row("Bad", "<color:missing>Hi</color>") },
                    "fallback" to sidebar {
                        row {
                            value("Hi")
                            fallback("<font:HUD:bad>Hi</font>")
                        }
                    },
                    "title" to sidebar { title(richText("Bad", color = "missing")) },
                )) {
                    val error = assertFailsWith<IllegalArgumentException> { api.sidebars.show(alice, invalid) }
                    assertContains(error.message.orEmpty(), field)
                }
                advanceTo(10)
                assertEquals(listOf(SidebarRow("Keep", null)), client("Alice").sidebar!!.rows)
            }
        } finally {
            folder.deleteRecursively()
        }
    }
}
