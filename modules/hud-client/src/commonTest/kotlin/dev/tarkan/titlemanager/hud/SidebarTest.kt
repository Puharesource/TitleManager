package dev.tarkan.titlemanager.hud

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SidebarTest {
    // Paper 499 writer samples, see apps/hud-simulation/SIDEBAR.md.
    @Test
    fun `membership decorates an existing score and the objective controls score visibility`() {
        val client = Client("1.20.4")
        fun receive(hex: String) {
            client.receive(Packet(0, "Alice", hex.take(2).toInt(16), hex.drop(2).hexToByteArray()))
        }
        receive("5c036f626a0008000548656c6c6f0000")
        receive("5f03726f77036f626a2a0000")
        assertNull(client.sidebar)
        receive("5501036f626a")
        assertEquals(Sidebar("Hello", listOf(SidebarRow("row", 42))), client.sidebar)
        receive("5e047465616d0008000548656c6c6f0306616c7761797306616c7761797315080003707265080004706f73740103726f77")
        assertEquals(SidebarRow("prerowpost", 42), client.sidebar!!.rows.single())
        receive("5e047465616d040103726f77")
        assertEquals("row", client.sidebar!!.rows.single().text)
        receive("5e047465616d030103726f77")
        receive("5c036f626a0208000548656c6c6f000100")
        assertEquals(SidebarRow("prerowpost", null), client.sidebar!!.rows.single())
        receive("4203726f7701036f626a")
        assertEquals(emptyList(), client.sidebar!!.rows)
        receive("5e047465616d01")
        receive("5c036f626a01")
        assertNull(client.sidebar)
    }
}
