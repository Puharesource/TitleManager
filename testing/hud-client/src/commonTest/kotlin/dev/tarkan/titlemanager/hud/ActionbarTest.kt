package dev.tarkan.titlemanager.hud

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ActionbarTest {
    @Test
    fun spigotSystemChatMustHaveTheOverlayFlag() {
        for ((version, id) in mapOf("1.20.4" to 0x69, "1.21.3" to 0x73, "26.1.2" to 0x79)) {
            val client = Client(version)
            fun receive(flag: String) = client.receive(Packet(0, "Alice", id, ("08000548656c6c6f" + flag).hexToByteArray()))
            for (invalid in listOf("", "00", "02", "0100")) {
                assertFailsWith<IllegalArgumentException> { receive(invalid) }
            }
            assertEquals(ActionbarPacket("Hello", null), receive("01"))
            assertEquals("Hello", client.actionbar)
        }
    }

    @Test
    fun paper117DeliversDedicatedActionbarPackets() {
        val client = Client("1.17.1")
        val packet = Packet(0, "Alice", 0x41, "107b2274657874223a2248656c6c6f227d".hexToByteArray())
        assertEquals(ActionbarPacket("Hello", null), client.receive(packet))
        assertEquals("Hello", client.actionbar)
    }

    @Test
    fun combinedTitleActionsIn111KeepTheActionbarAcrossClearAndReset() {
        // git-Spigot-3fb9445-fbb47e8, Hello, 0/70/0. Action 2 was timings through 1.10.
        val client = Client("1.11.2")
        fun receive(payload: String) = client.receive(Packet(0, "Alice", 0x45, payload.hexToByteArray()))
        assertEquals(TitlePacket.Times(0, 70, 0), receive("03000000000000004600000000"))
        receive("00107b2274657874223a2248656c6c6f227d")
        assertEquals(ActionbarPacket("Hello", null), receive("02107b2274657874223a2248656c6c6f227d"))
        assertEquals("Hello", client.title)
        assertEquals(TitlePacket.Clear(false), receive("04"))
        assertEquals(null, client.title)
        assertEquals(TitlePacket.Clear(true), receive("05"))
        assertEquals("Hello", client.actionbar)
    }

    @Test
    fun legacyChatMustTargetTheActionbar() {
        val client = Client("1.8.8")
        fun receive(suffix: String) = client.receive(Packet(0, "Alice", 2, ("072248656c6c6f22" + suffix).hexToByteArray()))
        for (invalid in listOf("", "00", "01", "0200")) {
            assertFailsWith<IllegalArgumentException> { receive(invalid) }
        }
        assertEquals(ActionbarPacket("Hello", 2), receive("02"))
        assertEquals("Hello", client.actionbar)
    }

    @Test
    fun aRepeatedDedicatedActionbarRestartsItsSixtyTickLifetime() {
        val client = Client("1.20.4")
        val packet = Packet(0, "Alice", 0x4a, "08000548656c6c6f".hexToByteArray())
        assertEquals(ActionbarPacket("Hello", null), client.receive(packet))
        client.advanceTo(40)
        assertEquals(1.0, client.actionbarOpacity)
        client.advanceTo(50.5)
        assertEquals(0.475, client.actionbarOpacity)
        client.receive(packet, 50.5)
        assertEquals(1.0, client.actionbarOpacity)
        client.advanceTo(110)
        assertEquals("Hello", client.actionbar)
        assertEquals(0.025, client.actionbarOpacity)
        client.advanceTo(110.5)
        assertEquals(null, client.actionbar)
        assertEquals(0.0, client.actionbarOpacity)
    }

    @Test
    fun legacyActionbarsOnlyDisplayFormattingEmbeddedInTheText() {
        val client = Client("1.8.8")
        val styled = "2c7b22626f6c64223a747275652c22636f6c6f72223a22677265656e222c2274657874223a2248656c6c6f227d02"
        client.receive(Packet(0, "Alice", 2, styled.hexToByteArray()))
        assertEquals("Hello", client.actionbar)
        client.receive(Packet(1, "Alice", 2, "0d22c2a761c2a76c48656c6c6f2202".hexToByteArray()))
        assertEquals("§a§lHello", client.actionbar)
    }

    @Test
    fun aLargeGuiScaleLeavesRoomForTheActionbarAndTitle() {
        for (version in listOf("1.8.8", "1.20.4")) {
            val client = Client(version)
            assertEquals(2, client.guiScale(886, 498, 4))
            assertEquals(3, client.guiScale(1280, 720, 4))
            assertEquals(4, client.guiScale(1920, 1080, 4))
            assertEquals(1, client.guiScale(1920, 1080, 1))
            assertEquals(2, client.guiScale(959, 1080, 4))
        }
    }
}
