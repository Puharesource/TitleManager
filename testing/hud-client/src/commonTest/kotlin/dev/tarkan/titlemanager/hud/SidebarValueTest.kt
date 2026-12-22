package dev.tarkan.titlemanager.hud

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

// Independent Paper packet writer captures, see testing/hud-simulation/SIDEBAR.md.
internal fun verifySidebarValues(replay: (String) -> (String) -> Sidebar?) {
    val empty = Sidebar("Hello", emptyList())
    val legacy = replay("1.20.2")
    assertNull(legacy("5a036f626a00267b226578747261223a5b7b2274657874223a2248656c6c6f227d5d2c2274657874223a22227d00"))
    assertEquals(empty, legacy("5301036f626a"))
    assertEquals(Sidebar("Hello", listOf(SidebarRow("row", 0, "§c0"))), legacy("5d03726f7700036f626a00"))
    assertEquals(Sidebar("Hello", listOf(SidebarRow("row", 42, "§c42"))), legacy("5d03726f7700036f626a2a"))
    assertEquals(empty, legacy("5d03726f770100"))
    assertNull(legacy("5a036f626a01"))

    val receive = replay("1.20.4")
    assertNull(receive("5c036f626a0008000548656c6c6f0000"))
    assertEquals(empty, receive("5501036f626a"))
    val second = SidebarRow("Ping", 1, "§c1")
    assertEquals(Sidebar("Hello", listOf(second)), receive("5f0162036f626a010108000450696e6700"))
    fun update(hex: String, first: SidebarRow) {
        assertEquals(Sidebar("Hello", listOf(first, second)), receive(hex))
    }
    update(
        "5f0161036f626a020108000450696e6701020a080005636f6c6f720005677265656e08000474657874000432346d7300",
        SidebarRow("Ping", 2, "§a24ms"),
    )
    update("5f0161036f626a020108000450696e67010208000436316d73", SidebarRow("Ping", 2, "61ms"))
    update("5f0161036f626a020108000450696e670102080000", SidebarRow("Ping", 2, ""))
    update("5f0161036f626a020108000450696e670100", SidebarRow("Ping", null))
    update(
        "5f0161036f626a020108000450696e6701010a0100066974616c696301010004626f6c6400080005636f6c6f7200072331324142454600",
        SidebarRow("Ping", 2, "§x§1§2§a§b§e§f§o2"),
    )
    val styled = SidebarRow("Ping", 2, "§6§l2")
    update("5f0161036f626a020108000450696e6701010a010004626f6c6401080005636f6c6f720004676f6c6400", styled)

    // Objective formats affect only scores without an override.
    fun objective(hex: String, inherited: SidebarRow) {
        assertEquals(Sidebar("Hello", listOf(styled, inherited)), receive(hex))
    }
    objective("5c036f626a0208000548656c6c6f000100", SidebarRow("Ping", null))
    objective("5c036f626a0208000548656c6c6f0001020800026d73", SidebarRow("Ping", 1, "ms"))
    objective(
        "5c036f626a0208000548656c6c6f0001010a010004626f6c6401080005636f6c6f720004676f6c6400",
        SidebarRow("Ping", 1, "§6§l1"),
    )
    objective("5c036f626a0208000548656c6c6f0000", second)

    update("5f0161036f626a020108000450696e6700", SidebarRow("Ping", 2, "§c2"))
    update("5f0161036f626a020000", SidebarRow("a", 2, "§c2"))
    assertEquals(Sidebar("Hello", listOf(second)), receive("42016101036f626a"))
    assertNull(receive("5c036f626a01"))
    assertNull(receive("5c036f626a0008000548656c6c6f0000"))
    assertEquals(empty, receive("5501036f626a"))
}

private fun Client.receiveHex(hex: String): Sidebar? {
    receive(Packet(0, "Alice", hex.take(2).toInt(16), hex.drop(2).hexToByteArray()))
    return sidebar
}

class SidebarValueTest {
    @Test
    fun `an unknown score format identifies the invalid update and preserves the last value`() {
        val client = Client("1.20.4")
        client.receiveHex("5c036f626a0008000548656c6c6f0000")
        client.receiveHex("5501036f626a")
        client.receiveHex("5f0161036f626a020108000450696e67010208000436316d73")
        val failure = assertFailsWith<IllegalArgumentException> {
            client.receiveHex("5f0161036f626a020108000450696e670103") // Replace the fixed format with unknown ID 3.
        }
        assertContains(failure.message.orEmpty(), "Unsupported Sidebar score format 3")
        assertEquals(SidebarRow("Ping", 2, "61ms"), client.sidebar!!.rows.single())
    }

    @Test
    fun `fixed values can change and clear without moving duplicate rows`() {
        verifySidebarValues { version -> Client(version)::receiveHex }
    }
}
