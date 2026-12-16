package dev.tarkan.titlemanager.hud

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

// Reference packets for title "Hello", empty subtitle and timings 0/70/0,
// captured independently with git-Spigot-e4d4710-e1ebe52 and git-Paper-499.
class ClientTest {
    @Test
    fun legacyTitleFromJsonString() {
        val client = Client("1.8.8")
        client.receive(Packet(0, "Alex", 0x45, "00072248656c6c6f22".hexToByteArray()))
        assertEquals("Hello", client.title)
    }

    @Test
    fun legacyTimingAndSubtitleKeepTheMainTitle() {
        val client = Client("1.8.8")
        client.receive(Packet(0, "Alex", 0x45, "02000000000000004600000000".hexToByteArray()))
        client.receive(Packet(0, "Alex", 0x45, "00072248656c6c6f22".hexToByteArray()))
        client.receive(Packet(0, "Alex", 0x45, "01022222".hexToByteArray()))
        assertEquals("Hello", client.title)
    }

    @Test
    fun modernTitleFromThePlainTextComponentInThePacketStream() {
        val client = Client("1.20.4")
        client.receive(Packet(0, "Alex", 0x64, "000000000000004600000000".hexToByteArray()))
        val title = "0a09000565787472610800000001000548656c6c6f08000474657874000000"
        client.receive(Packet(0, "Alex", 0x63, title.hexToByteArray()))
        client.receive(Packet(0, "Alex", 0x61, "080000".hexToByteArray()))
        assertEquals("Hello", client.title)
    }

    @Test
    fun trailingBytesFailWithoutReplacingTheTitle() {
        val client = Client("1.8.8")
        client.receive(Packet(0, "Alex", 0x45, "00072248656c6c6f22".hexToByteArray()))
        assertFailsWith<IllegalArgumentException> {
            client.receive(Packet(1, "Alex", 0x45, "000422486922ff".hexToByteArray()))
        }
        assertEquals("Hello", client.title)
    }

    @Test
    fun overflowingLengthDoesNotWrapIntoAValidTitle() {
        val client = Client("1.8.8")
        assertFailsWith<IllegalArgumentException> {
            client.receive(Packet(0, "Alex", 0x45, "00848080801022486922".hexToByteArray()))
        }
    }
}
