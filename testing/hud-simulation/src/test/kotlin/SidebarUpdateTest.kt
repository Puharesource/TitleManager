package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.SidebarPacket
import kotlin.test.Test
import kotlin.test.assertEquals

class SidebarUpdateTest {
    @Test
    fun `a short row changes only the prefix and a shortened row clears the suffix`() {
        for ((version, limit) in mapOf("1.12.2" to 16, "1.13" to 64, "1.17.1" to 64)) {
            val prefix = "A".repeat(limit)
            val frames = listOf("Red", "Blue", prefix + "Old", prefix + "New", "End")
            val animation = frames.joinToString("\n") { "[0;4;0]$it" }
            val trace = withScenarioFiles(mapOf("animations/row.txt" to animation)) { folder ->
                scenario(version, folder) {
                    api.sidebars.show(join("Alice"), "Stats", listOf("\${row}"))
                    for ((i, frame) in frames.withIndex()) {
                        advanceTo(2L + i * 4)
                        assertEquals(frame, client("Alice").sidebar!!.rows.single().text)
                    }
                    val changes = decoded("Alice").filterIsInstance<SidebarPacket.Team>().filter { it.mode == 2 }
                    // Each changed Bukkit field emits a complete team definition.
                    assertEquals(
                        listOf(
                            "Red" to "",
                            "Blue" to "",
                            prefix to "",
                            prefix to "Old",
                            prefix to "New",
                            "End" to "New",
                            "End" to "",
                        ),
                        changes.map { it.prefix to it.suffix },
                    )
                }
            }
            assertEquals(listOf(6L, 10L, 10L, 14L, 18L, 18L), trace.packets.map { it.tick }.filter { it > 1 })
            assertEquals(
                HudWork(
                    renders = 6,
                    conversions = 6,
                    scheduled = 14,
                    packets = 13,
                    preparedFrames = 5,
                    bytes = if (version == "1.12.2") 422 else 1102,
                ),
                trace.work(),
            )
        }
    }

    @Test
    fun `different tails beyond the heading and row limits produce no changes`() {
        for ((version, limit) in mapOf("1.12.2" to 32, "1.13" to 128, "1.17.1" to 128, "1.20.4" to 128)) {
            val visible = "A".repeat(limit)
            val animation = "[0;4;0]${visible}X\n[0;4;0]${visible}Y\n[0;4;0]${visible}Y"
            val trace = withScenarioFiles(mapOf("animations/clipped.txt" to animation)) { folder ->
                scenario(version, folder) {
                    val frame = "\${clipped}"
                    val row = if (version == "1.20.4") "Row" else frame
                    api.sidebars.show(join("Alice"), frame, listOf(row))
                    for (tick in listOf(2L, 6L, 10L)) {
                        advanceTo(tick)
                        val sidebar = client("Alice").sidebar!!
                        assertEquals(visible, sidebar.title)
                        assertEquals(if (version == "1.20.4") "Row" else visible, sidebar.rows.single().text)
                    }
                }
            }
            val fields = if (version == "1.20.4") 1 else 2
            assertEquals(HudWork(renders = 1, conversions = fields, scheduled = 5), trace.work(3L..10))
        }
    }

    @Test
    fun `a superseded color does not resend either Paper field but a new style does`() {
        val animation = "[0;4;0]&c&aNew\n[0;4;0]&b&aNew\n[0;4;0]&a&lNew"
        for ((version, direct) in mapOf("1.20.2" to "nms-v1_20_R2", "1.20.4" to "nms-v1_20_R3")) {
            for (route in listOf(null, direct)) {
                val trace = withScenarioFiles(mapOf("animations/style.txt" to animation)) { folder ->
                    scenario(version, folder, adapter = route) {
                        val frame = "\${style}"
                        api.sidebars.show(join("Alice"), frame, listOf(frame))
                        for (tick in listOf(2L, 6L, 10L)) {
                            advanceTo(tick)
                            val text = if (tick == 10L) "§a§lNew" else "§aNew"
                            val sidebar = client("Alice").sidebar!!
                            assertEquals(text, sidebar.title)
                            assertEquals(text, sidebar.rows.single().text)
                        }
                    }
                }
                assertEquals(HudWork(renders = 1, conversions = 2, scheduled = 3), trace.work(3L..6))
                val bytes = when (version) {
                    "1.20.2" -> if (route == null) 351L else 369L
                    else -> if (route == null) 282L else 300L
                }
                assertEquals(
                    HudWork(renders = 1, conversions = 2, scheduled = 3, packets = 2, bytes = bytes),
                    trace.work(7L..10),
                )
            }
        }
    }

    @Test
    fun `Spigot ignores a leading overwritten color and retains every RGB digit`() {
        val animation = "[0;4;0]&aNew\n[0;4;0]&b&aNew\n[0;4;0]%{color:#fe5555}New\n[0;4;0]%{color:#ff5555}New"
        for (version in listOf("1.13", "1.16.1", "1.17.1")) {
            val trace = withScenarioFiles(mapOf("animations/color.txt" to animation)) { folder ->
                scenario(version, folder) {
                    val frame = "\${color}"
                    api.sidebars.show(join("Alice"), frame, listOf(frame))
                    advanceTo(6)
                    assertEquals("§aNew", client("Alice").sidebar!!.rows.single().text)
                    advanceTo(10)
                    assertEquals(
                        if (version == "1.13") "§cNew" else "§x§f§e§5§5§5§5New",
                        client("Alice").sidebar!!.title,
                    )
                    advanceTo(14)
                    assertEquals(
                        if (version == "1.13") "§cNew" else "§x§f§f§5§5§5§5New",
                        client("Alice").sidebar!!.rows.single().text,
                    )
                }
            }
            assertEquals(HudWork(renders = 2, conversions = 2, scheduled = 4), trace.work(3L..6))
            val colorChange = trace.work(11L..14)
            if (version == "1.13") {
                assertEquals(HudWork(renders = 2, lookups = 2, scheduled = 3), colorChange)
            } else {
                assertEquals(HudWork(renders = 2, lookups = 2, conversions = 2, scheduled = 4, packets = 2, bytes = 357), colorChange)
            }
        }
    }
}
