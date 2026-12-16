package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.ActionbarPacket
import dev.tarkan.titlemanager.hud.Packet
import dev.tarkan.titlemanager.time.Timing
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertContains

class ActionbarDeliveryTest {
    @Test
    fun `Spigot diagnostics identify the actionbar fallback after delivery`() {
        scenario("1.17.1") {
            val alice = join("Alice").apply { isOp = true }
            api.sendActionbar(alice, "Hello")
            advanceTo(2)
            assertEquals("Hello", client("Alice").actionbar)
            command("tm diagnostics", alice)
            advanceTo(4)
            val diagnostics = generateSequence { alice.nextMessage() }.joinToString()
            assertContains(diagnostics, "actionbar=available (Spigot ChatMessageType API)")
        }
    }

    // Independent CraftPlayer.sendActionBar(String) captures, see REFERENCES.md.
    private val apiHello = "4a0a09000565787472610800000001000548656c6c6f08000474657874000000"
    private val apiReset = "4a0a09000565787472610a000000010100066974616c69630001000a756e6465726c696e656400" +
        "010004626f6c640001000a6f6266757363617465640001000d737472696b657468726f756768000800047465787400000008000474657874000000"

    private fun packet(tick: Long, hex: String) = Packet(tick, "Alice", hex.take(2).toInt(16), hex.drop(2).hexToByteArray())

    @Test
    fun `Paper string conversion skips empty messages but sends an empty component for a formatting reset`() {
        assertEquals("git-Paper-499", System.getProperty("hud.build.1.20.4"))
        val trace = serverScenario("1.20.4") {
            val alice = join("Alice")
            alice.sendActionBar("Hello")
            alice.sendActionBar("")
            alice.sendActionBar("§r")
        }
        trace.assertMatches(Trace("1.20.4", "server", listOf(packet(0, apiHello), packet(0, apiReset))))
    }

    @Test
    fun `closing the current actionbar session immediately clears the player's screen`() {
        val trace = scenario("1.20.4") {
            val session = api.sendActionbar(join("Alice"), "Hello")
            advanceTo(1)
            assertEquals("Hello", client("Alice").actionbar)
            session.close()
        }
        trace.assertMatches(Trace("1.20.4", "bukkit-api", listOf(packet(1, apiHello), packet(1, apiReset))))
        assertEquals(null, trace.client("Alice").actionbar)
    }

    @Test
    fun `a formatted command replaces the message and closing a stale session leaves the replacement visible`() {
        val references = listOf(
            Reference(
                "1.8.8", "legacy-direct-nms-v1_8_R3", "git-Spigot-e4d4710-e1ebe52",
                "02072248656c6c6f2202", "020d22c2a761c2a76c48656c6c6f2202", "0202222202"
            ),
            Reference(
                "1.20.4", "bukkit-api", "git-Paper-499", apiHello,
                "4a0a09000565787472610a000000010100066974616c69630001000a756e6465726c696e656400010004626f6c6401" +
                    "080005636f6c6f720005677265656e01000a6f6266757363617465640001000d737472696b657468726f7567680008000474657874000548656c6c6f0008000474657874000000",
                apiReset
            ),
            Reference(
                "1.20.4", "nms-v1_20_R3", "git-Paper-499", "4a08000548656c6c6f",
                "4a0a010004626f6c6401080005636f6c6f720005677265656e08000474657874000548656c6c6f00", "4a080000"
            )
        )
        for (reference in references) {
            val (version, adapter, build, hello, styled, clear) = reference
            assertEquals(build, System.getProperty("hud.build.$version"))
            val trace = scenario(version, adapter = adapter.takeIf { it == "nms-v1_20_R3" }) {
                val alice = join("Alice")
                join("Bob")
                val first = api.sendActionbar(alice, "Hello")
                advanceTo(1)
                command("/tm actionbar msg Alice &a&lHello")
                advanceTo(2)
                first.close()
                assertEquals("§a§lHello", client("Alice").actionbar)
                val latest = api.sendActionbar(alice, "Hello")
                advanceTo(3)
                latest.close()
                assertEquals(null, client("Alice").actionbar)
            }
            trace.assertMatches(Trace(version, adapter, listOf(packet(1, hello), packet(2, styled), packet(3, hello), packet(3, clear))))
        }
    }

    @Test
    fun `an actionbar refresh restarts its fade without interrupting the title`() {
        for (version in listOf("1.8.8", "1.20.4")) {
            scenario(version) {
                val alice = join("Alice")
                api.showTitle(alice, "Quest", "Active", Timing.createStatic(6000u))
                api.sendActionbar(alice, "Ready")
                advanceTo(51)
                assertEquals(0.5, client("Alice").actionbarOpacity)
                api.sendActionbar(alice, "Ready")
                advanceTo(52)
                val message = ActionbarPacket("Ready", if (version == "1.8.8") 2 else null)
                assertEquals(listOf(message, message), decoded("Alice").filterIsInstance<ActionbarPacket>())
                assertEquals(1.0, client("Alice").actionbarOpacity)
                advanceTo(111)
                assertEquals("Ready", client("Alice").actionbar)
                advanceTo(112)
                val display = client("Alice")
                assertEquals(null, display.actionbar)
                assertEquals("Quest", display.title)
                assertEquals("Active", display.subtitle)
                assertEquals(1.0, display.opacity)
            }
        }
    }

    private data class Reference(
        val version: String, val adapter: String, val build: String,
        val hello: String, val styled: String, val clear: String
    )
}
