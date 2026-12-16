package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertEquals

class AnimationStallTest {
    private val files = mapOf("animations/pulse.txt" to "[4]Blue\n[4]Gold\n[4]Pink\n")

    @Test
    fun `a slow Bukkit tick delivers only the current frame and keeps the original deadlines`() {
        for (lag in listOf(59800L, 400L)) {
            val trace = withViewerFiles(files) { folder ->
                scenario("1.20.4", folder) {
                    api.setPlayerListHeaderAndFooter(join("Alice"), "\${pulse}", "")
                    fun header() = client("Alice").apply { playerListOpen = true }.playerList!!.header
                    advanceTo(1)
                    assertEquals("Blue", header())
                    timing(lagMillis = lag)
                    advanceTo(2) // 500 ms into a 600 ms loop

                    assertEquals("Pink", header())
                    timing(lagMillis = 0)
                    advanceTo(4)
                    assertEquals("Pink", header())
                    advanceTo(6)
                    assertEquals("Blue", header())
                }
            }
            assertEquals(listOf(1L, 2L, 6L), trace.packets.map { it.tick })
            assertEquals(HudWork(renders = 1, conversions = 1, scheduled = 5, packets = 1, bytes = 11), trace.work(2L..2))
        }
    }
}
