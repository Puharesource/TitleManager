package dev.tarkan.titlemanager.hud

import kotlin.test.Test
import kotlin.test.assertEquals

class BrowserSidebarTest {
    @Test
    fun `packet inspection separates the entry display name from the score format`() {
        val client = BrowserClient("1.20.4", BrowserClock("{}"), "Alice", 0)
        val objective = client.receive(
            0,
            0.0,
            "Alice",
            0x5c,
            "036f626a0208000548656c6c6f0001010a010004626f6c6401080005636f6c6f720004676f6c6400",
        )
        assertEquals("styled", objective.format?.type)
        assertEquals("§6§l", objective.format.style)
        val score = client.receive(1, 0.0, "Alice", 0x5f, "0161036f626a020108000450696e67010208000436316d73")
        assertEquals("a", score.entry)
        assertEquals("Ping", score.display)
        assertEquals(2, score.score)
        assertEquals("fixed", score.format.type)
        assertEquals("61ms", score.format.text)
    }

    @Test
    fun `the browser exposes both Sidebar columns throughout a reference replay`() {
        verifySidebarValues { version ->
            val client = BrowserClient(version, BrowserClock("{}"), "Alice", 0)
            var index = 0
            fun receive(hex: String): Sidebar? {
                client.receive(index++, 0.0, "Alice", hex.take(2).toInt(16), hex.drop(2))
                val board = client.sidebar ?: return null
                return Sidebar(
                    board.title,
                    List(board.rows.length) { i ->
                        val row = board.rows[i]
                        SidebarRow(row.text, row.score, row.value)
                    },
                )
            }
            ::receive
        }
    }
}
