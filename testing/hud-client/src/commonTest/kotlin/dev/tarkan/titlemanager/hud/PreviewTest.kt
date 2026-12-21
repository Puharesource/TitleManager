package dev.tarkan.titlemanager.hud

import dev.tarkan.titlemanager.text.RichStyle
import dev.tarkan.titlemanager.text.RichText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PreviewTest {
    // Hand-authored JSON, independent of the plugin component writer.
    private val greeting = """{"text":"Hi","font":"hud:heading","color":"gold","extra":[{"text":"A","color":"#12AB34","font":"hud:badge"},"!"]}"""
    private val json = byteArrayOf(greeting.length.toByte()) + greeting.encodeToByteArray()
    private val heading = RichStyle("gold", "hud:heading")
    private val runs = listOf(
        RichText("Hi", heading),
        RichText("A", RichStyle("#12AB34", "hud:badge")),
        RichText("!", heading),
    )

    @Test
    fun combinedAndSplitJsonPacketsKeepFontsUntilTheMessageEnds() {
        for (version in listOf("1.16.5", "1.17.1", "1.20.2")) {
            val client = Client(version)
            val combined = version == "1.16.5"
            fun message(action: Int, id: Int) = client.receive(
                if (combined) Packet(0, "A", 0x4f, byteArrayOf(action.toByte()) + json) else Packet(0, "A", id, json),
            )
            message(0, if (version == "1.17.1") 0x59 else 0x61)
            message(1, if (version == "1.17.1") 0x57 else 0x5f)
            if (version == "1.17.1") {
                client.receive(Packet(0, "A", 0x0f, json + 2 + ByteArray(16)))
            } else {
                message(2, 0x48)
            }
            assertEquals(runs, client.richTitle?.runs())
            assertEquals(runs, client.richSubtitle?.runs())
            assertEquals(runs, client.richActionbar?.runs())
            client.advanceTo(60)
            assertNull(client.richActionbar)
            assertEquals(runs, client.richSubtitle?.runs())
            client.advanceTo(100)
            assertNull(client.richSubtitle)
            assertNull(client.richTitle)
        }
    }

    // Unnamed NBT compound with font, text and italic. The final zero ends the compound.
    private val nbt = "0a080004666f6e7400096875643a6261646765080004746578740001410100066974616c69630100".hexToByteArray()
    private val badge = RichText("A", RichStyle(font = "hud:badge", italic = true))

    @Test
    fun reopeningThePlayerListShowsOnlyTheLatestStyledHeaderAndFooter() {
        for ((version, id, payload) in listOf(
            Triple("1.20.2", 0x68, json),
            Triple("1.20.4", 0x6a, nbt),
        )) {
            val client = Client(version)
            val empty = if (version == "1.20.2") "022222".hexToByteArray() else "080000".hexToByteArray()
            val expected = if (version == "1.20.2") runs else listOf(badge)
            client.receive(Packet(0, "A", id, payload + empty))
            client.playerListOpen = true
            assertEquals(expected, client.playerList?.richHeader?.runs())
            client.playerListOpen = false
            client.receive(Packet(1, "A", id, empty + payload))
            client.playerListOpen = true
            assertEquals(emptyList(), client.playerList?.richHeader?.runs())
            assertEquals(expected, client.playerList?.richFooter?.runs())
        }
    }

    @Test
    fun sidebarPreservesTheFontsOfTheHeadingLabelAndFixedOrStyledValue() {
        val client = Client("1.20.4")
        fun receive(id: Int, bytes: ByteArray) = client.receive(Packet(0, "A", id, bytes))
        receive(0x5c, "036f626a00".hexToByteArray() + nbt + "0000".hexToByteArray())
        receive(0x55, "01036f626a".hexToByteArray())
        val label = "0161036f626a0201".hexToByteArray() + nbt
        receive(0x5f, label + "0102".hexToByteArray() + nbt)
        val sidebar = requireNotNull(client.sidebar)
        assertEquals(badge, sidebar.richTitle)
        assertEquals(listOf(badge), sidebar.rows.single().richText?.runs())
        assertEquals(badge, sidebar.rows.single().richValue)
        // Styled score format, with a style compound containing only a font key.
        receive(0x5f, label + "01010a080004666f6e7400096875643a73636f726500".hexToByteArray())
        assertEquals(RichText("2", RichStyle(font = "hud:score")), client.sidebar?.rows?.single()?.richValue)
        receive(0x5f, label + "0100".hexToByteArray())
        assertNull(client.sidebar?.rows?.single()?.richValue)
    }

    @Test
    fun teamPrefixAndSuffixDoNotLeakIntoTheRowEntry() {
        val client = Client("1.20.2")
        fun receive(id: Int, bytes: ByteArray) = client.receive(Packet(0, "A", id, bytes))
        receive(0x5a, "036f626a00".hexToByteArray() + json + 0)
        receive(0x53, "01036f626a".hexToByteArray())
        // Team t, create, empty display name, flags, visibility, collision, colour, prefix, suffix, one entry.
        receive(0x5c, "01740002222200000000".hexToByteArray() + json + json + "010161".hexToByteArray())
        receive(0x5d, "016100036f626a01".hexToByteArray())
        assertEquals(runs, client.sidebar?.richTitle?.runs())
        assertEquals(runs + RichText("a") + runs, client.sidebar?.rows?.single()?.richText?.runs())
    }

    @Test
    fun aResetInsideAGradientClearsInheritedDecorationsForOneSpan() {
        val text = """{"text":"G","color":"#ff0000","bold":true,"extra":[{"text":"o","color":"reset"},"!"]}"""
        val client = Client("1.20.2")
        client.receive(Packet(0, "A", 0x61, byteArrayOf(text.length.toByte()) + text.encodeToByteArray()))
        val red = RichStyle("#ff0000", bold = true)
        val runs = client.richTitle!!.runs()
        assertEquals(RichText("G", red), runs[0])
        assertEquals(false, runs[1].style.bold)
        assertEquals(RichText("!", red), runs[2])
    }

    @Test
    fun jsonComponentArraysUseTheFirstComponentAsParent() {
        val text = """[{"text":"Hi","font":"hud:heading","color":"gold"},{"text":"A","color":"#12AB34","font":"hud:badge"},"!"]"""
        val client = Client("1.20.2")
        client.receive(Packet(0, "A", 0x61, byteArrayOf(text.length.toByte()) + text.encodeToByteArray()))
        assertEquals(runs, client.richTitle?.runs())
        assertEquals("§6Hi§x§1§2§a§b§3§4A§6!", client.title)
    }

    @Test
    fun repeatedFramesStayIsolatedAcrossViewersAndExpireIndependently() {
        val clock = ReplayClock(emptyMap())
        val viewers = List(25) { Replay("1.20.4", clock, "Player$it", 0) }
        repeat(40) { frame ->
            val payload = if (frame % 2 == 0) nbt else "0800024f4b".hexToByteArray()
            val packet = Packet(frame.toLong(), "Player0", 0x4a, payload)
            for (viewer in viewers) viewer.receive(frame, packet)
            assertEquals(if (frame % 2 == 0) badge else RichText("OK"), viewers.first().client.richActionbar)
            viewers.drop(1).forEach { assertNull(it.client.richActionbar) }
        }
        viewers.first().advanceToMillis(4950.0)
        assertNull(viewers.first().client.richActionbar)
    }
}
