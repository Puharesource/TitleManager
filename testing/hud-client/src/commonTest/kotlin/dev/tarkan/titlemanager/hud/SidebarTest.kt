package dev.tarkan.titlemanager.hud

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SidebarTest {
    // Paper 499 writer samples, see testing/hud-simulation/SIDEBAR.md.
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

    @Test
    fun `score format boundaries preserve visible values until a blank format is requested`() {
        fun Client.accept(hex: String) = receive(Packet(0, "Alice", hex.take(2).toInt(16), hex.drop(2).hexToByteArray()))
        val json = Client("1.20.2")
        json.accept("5a036f626a00107b2274657874223a2248656c6c6f227d00")
        json.accept("5301036f626a")
        json.accept("5d03726f7700036f626a2a")
        assertEquals(SidebarRow("row", 42), json.sidebar!!.rows.single())
        json.accept("5d03726f7701036f626a")
        assertEquals(emptyList(), json.sidebar!!.rows)

        val nbt = Client("26.3")
        nbt.accept("6c036f626a0008000548656c6c6f0000")
        nbt.accept("6401036f626a")
        nbt.accept("7003726f77036f626a2a0000")
        assertEquals(SidebarRow("row", 42), nbt.sidebar!!.rows.single())
        nbt.accept("7003726f77036f626a2a0108000548656c6c6f0100")
        assertEquals(SidebarRow("Hello", null), nbt.sidebar!!.rows.single())
        nbt.accept("5003726f7701036f626a")
        assertEquals(emptyList(), nbt.sidebar!!.rows)
    }

    @Test
    fun `the shared team ID cannot hide the field reordering in 26_2`() {
        fun team(hex: String) = Packet(0, "Alice", 0x6d, hex.hexToByteArray())
        val old = team("047465616d0208000548656c6c6f03000015080003707265080004706f7374")
        val red = team("047465616d0208000548656c6c6f080003707265080004706f73740000010c03")
        val expected = SidebarPacket.Team("team", 2, "pre", "post", emptyList())
        val before = Client("26.1.2")
        val after = Client("26.2")
        assertEquals(expected, before.receive(old))
        assertEquals(expected, after.receive(red))
        kotlin.test.assertFailsWith<IllegalArgumentException> { after.receive(old) }
        kotlin.test.assertFailsWith<IllegalArgumentException> { before.receive(red) }
    }
}
