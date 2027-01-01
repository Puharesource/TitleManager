package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.SidebarPacket
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.measureTime

class AnimatedShadowTest {
    private val gradient = listOf("red", "#ff6149", "#ff6d3d", "#ff7931", "#ff8624", "#ff9218", "#ff9e0c", "gold")
    private val example = File(System.getProperty("hudExamples"), "shadows")

    @Test
    fun `the warning pulses over a fixed gradient then disables and restores each column's shadow`(@TempDir folder: File) {
        example.copyRecursively(folder)
        scenario("1.21.4", folder) {
            val players = listOf("Alice", "Bob")
            players.forEach { join(it) }
            val shadows = listOf(0x4CFF5555, 0x99FF5555.toInt(), 0xFFFF5555.toInt(), 0x99FF5555.toInt(), 0, null)
            repeat(2) { cycle ->
                for ((index, shadow) in shadows.withIndex()) {
                    val tick = 4L + cycle * 60 + index * 10
                    advanceTo(tick)
                    for (player in players) {
                        val row = assertNotNull(client(player).sidebar).rows.single()
                        val label = assertNotNull(row.richText).runs()
                        val name = assertNotNull(row.richValue).runs().single()
                        val parent = 0xCC000000.toInt()
                        assertEquals("Warning! •", label.joinToString("") { it.text })
                        assertEquals(gradient, label.dropLast(1).map { it.style.color })
                        assertTrue(label.all { it.style.bold == true })
                        assertEquals(List(8) { shadow ?: parent } + parent, label.map { it.style.shadow?.argb }, "tick $tick")
                        assertEquals(player, name.text)
                        assertEquals("aqua", name.style.color)
                        assertEquals(shadow, name.style.shadow?.argb, "tick $tick")
                    }
                }
            }
        }
    }

    @Test
    fun `only visible pulses cost Sidebar packets and shadows add no provider reads`(@TempDir temp: File) {
        val ranks = (1..16).associate { "Viewer$it" to "Rank $it" }
        for (version in listOf("1.21.3", "1.21.4")) {
            fun measure(animated: Boolean, pulse: Boolean): Int {
                val folder = temp.resolve("$version-$animated-$pulse")
                example.copyRecursively(folder)
                val frames = folder.resolve("animations/recipient.txt")
                frames.writeText(frames.readText().replace("%{player}", "%{papi:hud_rank}"))
                if (!pulse) {
                    folder.resolve("styles.yml").writeText("styles: {alert: {bold: true}}")
                    if (animated) {
                        // Repeat the unshadowed frame at the same cadence as the pulse.
                        for (file in listOf(frames, folder.resolve("animations/warning.txt"))) {
                            file.writeText((file.readLines().last() + "\n").repeat(6))
                        }
                    } else {
                        folder.resolve("sidebar.yml").writeText(
                            """
                        textFormat: minimessage
                        title: '<gold>Server alerts</gold>'
                        rows:
                          - text: '<style:alert><gradient:red:gold>Warning!</gradient> •</style>'
                            value: '<aqua>%{papi:hud_rank}</aqua>'
                            """.trimIndent(),
                        )
                    }
                }
                var reads = 0
                scenario(version, folder, integrations = IntegrationResponses(ranks = ranks)) {
                    ranks.keys.forEach { join(it) }
                    advanceTo(4)
                    fun updates(name: String) = decoded(name).filterIsInstance<SidebarPacket>()
                    val setup = ranks.keys.associateWith { updates(it).size }
                    val before = placeholderRequests
                    val elapsed = measureTime { advanceTo(124) }
                    reads = placeholderRequests - before
                    val count = if (pulse && version == "1.21.4") 12 else 0
                    for ((name, rank) in ranks) {
                        val changes = updates(name).drop(setup.getValue(name))
                        assertEquals(count, changes.count { it is SidebarPacket.Team })
                        assertEquals(count, changes.count { it is SidebarPacket.Score })
                        assertEquals(2 * count, changes.size)
                        val row = assertNotNull(client(name).sidebar).rows.single()
                        assertEquals("§b$rank", row.value)
                        val label = assertNotNull(row.richText).runs()
                        assertEquals("Warning! •", label.joinToString("") { it.text })
                        assertEquals(gradient, label.dropLast(1).map { it.style.color })
                        assertTrue(label.all { it.style.bold == true })
                        if (count == 0) {
                            assertTrue(label.all { it.style.shadow == null })
                            assertNull(assertNotNull(row.richValue).runs().single().style.shadow)
                        }
                    }
                    println("Sidebar $version, animated=$animated, pulse=$pulse, 16 players, 120 ticks, $reads provider reads in $elapsed")
                }
                return reads
            }
            assertEquals(6 * ranks.size, measure(animated = false, pulse = false))
            val baseline = measure(animated = true, pulse = false)
            // The one-second provider cache spans two ten-tick animation frames.
            assertEquals(6 * ranks.size, baseline)
            assertEquals(baseline, measure(animated = true, pulse = true), version)
        }
    }
}
