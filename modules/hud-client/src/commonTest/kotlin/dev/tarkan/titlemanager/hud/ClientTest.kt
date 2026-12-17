package dev.tarkan.titlemanager.hud

import dev.tarkan.titlemanager.text.RichStyle
import dev.tarkan.titlemanager.text.RichText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

// Reference titles from CraftChatMessage and the title packet writers,
// captured independently with git-Spigot-e4d4710-e1ebe52 and git-Paper-499.
class ClientTest {
    @Test
    fun onlyCapableClientsApplyShadowOverridesInTheSameTitlePacket() {
        // PrismarineJS reference from hud-simulation/REFERENCES.md, protocol 769.
        // 1.21.3 uses the same Title ID and NBT layout but ignores shadow_color.
        val payload = "0a09000565787472610a0000000203000c736861646f775f636f6c6f72951267ab0800047465787400014200" +
            "03000c736861646f775f636f6c6f720000000008000474657874000143000800047465787400014100"
        fun shadows(version: String): List<Int?> {
            val client = Client(version)
            client.receive(Packet(0, "Alex", 0x6c, payload.hexToByteArray()))
            assertEquals("ABC", client.title)
            return client.richTitle!!.runs().map { it.style.shadow?.argb }
        }
        assertEquals(listOf(null, 0x951267AB.toInt(), 0), shadows("1.21.4"))
        assertEquals(listOf(null, null, null), shadows("1.21.3"))
    }

    @Test
    fun titleSiblingsInheritTheGreetingStyleIndependently() {
        val client = Client("1.20.2")
        // Hand-authored JSON component with a single-byte VarInt length.
        val json = """{"text":"Welcome ","color":"gold","bold":true,"extra":[{"text":"Alex","color":"green","bold":false},"!"]}"""
        client.receive(Packet(0, "Alex", 0x61, byteArrayOf(json.length.toByte()) + json.encodeToByteArray()))
        val gold = RichStyle(color = "gold", bold = true)
        assertEquals(listOf(
            RichText("Welcome ", gold),
            RichText("Alex", RichStyle(color = "green", bold = false)),
            RichText("!", gold)
        ), client.richTitle?.runs())
        assertEquals("§6§lWelcome §aAlex§6§l!", client.title)
        client.advanceTo(100)
        assertEquals(null, client.richTitle)
    }

    @Test
    fun paperTitleWithSupplementaryCharacterUsesModifiedUtf8() {
        val client = Client("1.20.4")
        val title = "0a090005657874726108000000010006eda0bdedb88008000474657874000000"
        client.receive(Packet(0, "Alex", 0x63, title.hexToByteArray()))
        assertEquals("😀", client.title)
    }

    @Test
    fun paperLinkMetadataLeavesTitleTextVisible() {
        val client = Client("1.20.4")
        val title = "0a09000565787472610a000000010a000a636c69636b4576656e74080006616374696f6e00086f70656e5f75726c" +
            "08000576616c75650012687474703a2f2f6578616d706c652e6f72670008000474657874000b6578616d706c652e6f72670008000474657874000000"
        client.receive(Packet(0, "Alex", 0x63, title.hexToByteArray()))
        assertEquals("example.org", client.title)
    }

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
