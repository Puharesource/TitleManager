package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.TitlePacket
import dev.tarkan.titlemanager.time.Timing
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ScenarioTest {
    @Test
    fun `native final frames fade and explicit deadlines follow their own clocks at ten TPS`(@TempDir folder: File) {
        folder.resolve("animations").mkdir()
        folder.resolve("animations/quest.txt").writeText("[0;20;0]Ready\n[0;20;0]Go")
        for (version in listOf("1.8.8", "1.20.4")) {
            scenario(version, folder) {
                timing(tps = 10)
                join("Alice")
                join("Bob")
                join("Carol")
                command("tm amsg Alice \${quest}")
                command("tm amsg -duration=1s -expiration=fade Bob \${quest}")
                command("tm amsg -duration=20t -expiration=clear Carol \${quest}")
                advanceTo(11)
                assertEquals("Go", client("Alice").actionbar)
                assertEquals("Ready", client("Bob").actionbar)
                assertEquals("Go", client("Carol").actionbar)
                advanceTo(21)
                assertEquals(null, client("Carol").actionbar)
                advanceTo(31)
                assertEquals(null, client("Bob").actionbar)
                advanceTo(36)
                assertEquals(0.5, client("Alice").actionbarOpacity)
                advanceTo(41)
                assertEquals(null, client("Alice").actionbar)
                assertEquals(listOf(1L, 11L), packets("Alice").map { it.tick })
                assertEquals(listOf(1L), packets("Bob").map { it.tick })
                assertEquals(listOf(1L, 11L, 21L), packets("Carol").map { it.tick })
            }
        }
    }

    @Test
    fun `zero fade commands respect the explicit stay without animation overlap`() {
        for (version in listOf("1.8.8", "1.20.4")) {
            val timing = "-fadein=0 -stay=2 -fadeout=0"
            for (message in listOf("msg $timing Alice Hello<nl>Hi", "msg $timing Alice Hello", "broadcast $timing Hello<nl>Hi")) {
                scenario(version) {
                    join("Alice")
                    command("tm $message")
                    advanceTo(2)
                    assertEquals(TitlePacket.Times(0, 2, 0), decoded("Alice").filterIsInstance<TitlePacket.Times>().first())
                    assertEquals("Hello", client("Alice").title)
                    advanceTo(4)
                    assertEquals(null, client("Alice").title)
                }
            }
        }
    }

    @Test
    fun `the API delivers both lines on the next tick to Alice alone`() {
        for (version in listOf("1.8.8", "1.20.4")) {
            scenario(version) {
                val alice = join("Alice")
                join("Bob")
                api.titles.show(alice, "Hello", "World", Timing.createStatic(2500u))
                assertEquals(emptyList(), packets("Alice"))
                advanceTo(1)
                assertEquals(listOf(1L, 1L, 1L), packets("Alice").map { it.tick })
                assertEquals(
                    listOf(TitlePacket.Times(0, 70, 0), TitlePacket.Title("Hello"), TitlePacket.Subtitle("World")),
                    decoded("Alice"),
                )
                assertEquals("World", client("Alice").subtitle)
                assertEquals(emptyList(), packets("Bob"))
            }
        }
    }

    @Test
    fun `a player command replaces both lines and stale API closure preserves them`() {
        for (version in listOf("1.8.8", "1.20.4")) {
            scenario(version) {
                val alice = join("Alice")
                val bob = join("Bob").apply { isOp = true }
                val previous = api.titles.show(alice, "First", "One")
                advanceTo(1)
                assertEquals("First", client("Alice").title)
                command("tm title msg Alice Next<nl>Two", bob)
                advanceTo(2)
                assertEquals("Next", client("Alice").title)
                assertEquals("Two", client("Alice").subtitle)
                previous.close()
                assertEquals("Next", client("Alice").title)
                assertEquals("Two", client("Alice").subtitle)
                assertEquals(emptyList(), packets("Bob"))
            }
        }
    }

    @Test
    fun `a delayed animation and the server clock advance together offline`() {
        val folder = createTempDirectory().toFile()
        try {
            folder.resolve("placeholder.yml").writeText("dateFormat: 'HH:mm:ss z'\n")
            folder.resolve("animations").mkdir()
            folder.resolve("animations/long-delay.txt").writeText("[0;72000;0]Before\n[0;20;0]After")
            val trace = scenario("1.8.8", dataDirectory = folder) {
                val alice = join("Alice")
                api.titles.show(alice, "\${long-delay}", "", Timing.default)
                advanceTo(72_000)
                assertEquals("Before", client("Alice").title)
                advanceTo(72_001)
                assertEquals("After", client("Alice").title)
                api.titles.show(alice, "%{server-time}", "", Timing.default)
                advanceTo(72_002)
                assertEquals("01:00:00 UTC", client("Alice").title)
                advanceTo(73_000)
            }
            assertEquals(null, trace.client("Alice").title)
            assertEquals(false, folder.resolve("playerinfo.sqlite").exists())
            assertEquals(true, folder.resolve("advanced.yml").exists())
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `a repeat run preserves same-tick order and identifies the first different packet`() {
        fun run(title: String) = scenario("1.8.8") {
            val alice = join("Alice")
            val bob = join("Bob")
            advanceTo(72_000)
            api.titles.show(bob, "Bob", "", Timing.default)
            api.titles.show(alice, title, "", Timing.default)
            advanceTo(72_001)
        }

        val first = run("Alice")
        assertEquals(listOf("Bob", "Bob", "Bob", "Alice", "Alice", "Alice"), first.packets.map { it.recipient })
        run("Alice").assertMatches(first)
        val failure = assertFailsWith<AssertionError> { run("Other").assertMatches(first) }
        for (detail in listOf("1.8.8", "legacy-direct-nms-v1_8_R3", "tick 72001", "packet #5", "Alice", "0x45")) {
            assertContains(failure.message.orEmpty(), detail)
        }
    }

    @Test
    fun `equal server ticks can reach different points in a title fade`() {
        fun run(lag: Long) = scenario("1.8.8") {
            join("Alice")
            command("tm msg -fadein=4 -stay=2 -fadeout=6 Alice Hello<nl>Hi")
            advanceTo(1)
            timing(lagMillis = lag)
            advanceTo(3)
        }
        val normal = run(0)
        val delayed = run(25)
        assertEquals(0.5, normal.client("Alice").opacity)
        assertEquals(0.75, delayed.client("Alice").opacity)
        val failure = assertFailsWith<AssertionError> { delayed.assertMatches(normal) }
        assertContains(failure.message.orEmpty(), "tick 1: expected 50 ms, got 75 ms")
    }

    @Test
    fun `a failed HUD assertion reports version adapter and tick`() {
        val failure = assertFailsWith<AssertionError> {
            scenario("1.8.8") {
                join("Alice")
                advanceTo(123)
                assertEquals("Missing", client("Alice").title)
            }
        }
        for (detail in listOf("1.8.8", "legacy-direct-nms-v1_8_R3", "tick 123", "Missing")) {
            assertContains(failure.message.orEmpty(), detail)
        }
    }

    @Test
    fun `command fade parameters reach both clients as distinct phases`() {
        for (version in listOf("1.8.8", "1.20.4")) {
            scenario(version) {
                join("Alice")
                command("tm msg -fadein=4 -stay=2 -fadeout=6 Alice Hello<nl>Hi")
                advanceTo(1)
                assertEquals(TitlePacket.Times(4, 2, 6), decoded("Alice").first())
                advanceTo(3)
                assertEquals(0.5, client("Alice").opacity)
                advanceTo(6)
                assertEquals(1.0, client("Alice").opacity)
                advanceTo(10)
                assertEquals(0.5, client("Alice").opacity)
                advanceTo(13)
                assertEquals(null, client("Alice").subtitle)
            }
        }
    }

    @Test
    fun `the viewer can identify the broken input and retry without a stale plugin`() {
        val folder = createTempDirectory().toFile()
        try {
            val advanced = folder.resolve("advanced.yml")
            advanced.writeText("usingConfig: []")
            val failure = assertFailsWith<IllegalStateException> {
                scenario("1.8.8", dataDirectory = folder) {}
            }
            assertContains(failure.message.orEmpty(), "advanced.yml")
            advanced.writeText("usingConfig: false")
            assertEquals(emptyList(), scenario("1.8.8", dataDirectory = folder) {}.packets)
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `an authored countdown replaces the builtin only for this installation`() {
        val folder = createTempDirectory().toFile()
        try {
            folder.resolve("animations").mkdir()
            folder.resolve("animations/countdown.txt").writeText("[0;20;0]Conflict")
            scenario("1.8.8", dataDirectory = folder) {
                join("Alice")
                command("tm title send Alice \${countdown}")
                advanceTo(1)
                assertEquals("Conflict", client("Alice").title)
            }
            assertEquals("10", runTitle("1.8.8", "\${countdown:10}").client("Alice").title)
            assertEquals("Hello", runTitle("1.8.8", "Hello").client("Alice").title)
        } finally {
            folder.deleteRecursively()
        }
    }
}
