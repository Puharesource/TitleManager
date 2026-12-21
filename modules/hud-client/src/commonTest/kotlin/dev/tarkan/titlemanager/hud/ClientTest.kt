package dev.tarkan.titlemanager.hud

import dev.tarkan.titlemanager.text.InlineObject
import dev.tarkan.titlemanager.text.RichStyle
import dev.tarkan.titlemanager.text.RichText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

// Reference titles from CraftChatMessage and the title packet writers,
// captured independently with git-Spigot-e4d4710-e1ebe52 and git-Paper-499.
class ClientTest {
    @Test
    fun objectTitlesRetainTheWireAtlasAndAllThreeProfileForms() {
        // Independent 1.21.9 and 1.21.11 Title fixtures in hud-simulation/REFERENCES.md.
        val prefix = "0a09000565787472610a00000005"
        val items = "08000561746c6173000f6d696e6563726166743a6974656d73"
        val objects = "08000673707269746500166d696e6563726166743a6974656d2f6469616d6f6e640008000561746c617300076875643a6172" +
            "74080006737072697465000d6875643a6974656d2f727562790001000368617400080006706c617965720005416c69636500" +
            "010003686174010a0006706c617965720b000269640000000412345678123412341234123456789abc000001000368617401" +
            "0a0006706c617965720800077465787475726500226d696e6563726166743a656e746974792f706c617965722f776964652f" +
            "737465766500000800047465787400014100"
        for (version in listOf("1.21.9", "1.21.11")) {
            val client = Client(version)
            val payload = prefix + (if (version == "1.21.9") "" else items) + objects
            client.receive(Packet(0, "Alex", 0x70, payload.hexToByteArray()))
            val atlas = if (version == "1.21.9") "minecraft:blocks" else "minecraft:items"
            assertEquals("A" + "\uFFFC".repeat(5), client.title)
            assertEquals(
                listOf(
                    InlineObject.Sprite("minecraft:item/diamond", atlas),
                    InlineObject.Sprite("hud:item/ruby", "hud:art"),
                    InlineObject.PlayerHead("Alice", hat = false),
                    InlineObject.PlayerHead("12345678-1234-1234-1234-123456789abc"),
                    InlineObject.PlayerHead("minecraft:entity/player/wide/steve"),
                ),
                client.richTitle!!.runs().mapNotNull { it.inlineObject },
            )
        }
    }

    @Test
    fun aHeadAloneKeepsTheActionbarVisibleWithItsOuterLayerAndShadowSettings() {
        // Independent 1.21.9-head.hex component from hud-simulation/REFERENCES.md.
        val head = "0a0100036861740003000c736861646f775f636f6c6f72951267ab080006706c617965720005416c69636500"
        val client = Client("1.21.9")
        client.receive(Packet(0, "Alex", 0x55, head.hexToByteArray()))
        assertEquals("\uFFFC", client.actionbar)
        val run = client.richActionbar!!.runs().single()
        assertEquals(InlineObject.PlayerHead("Alice", hat = false), run.inlineObject)
        assertEquals(0x951267AB.toInt(), run.style.shadow?.argb)
        assertFailsWith<IllegalArgumentException> {
            Client("1.21.5").receive(Packet(0, "Alex", 0x50, head.hexToByteArray()))
        }
    }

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
        assertEquals(
            listOf(
                RichText("Welcome ", gold),
                RichText("Alex", RichStyle(color = "green", bold = false)),
                RichText("!", gold),
            ),
            client.richTitle?.runs(),
        )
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
