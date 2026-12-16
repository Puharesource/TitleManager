package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertEquals

class PlayerListDeliveryTest {
    @Test
    fun `the roster reaches existing and new connections through the target player info writers`() {
        for ((version, reference) in listOf(
            "1.8.8" to listOf(
                "38000110920508d5d83eed93d292f193afe7d705416c69636500000000",
                "380001faa5dca3c3d4354bae1bdde9e5a14b3b03426f6200000000",
                "380201faa5dca3c3d4354bae1bdde9e5a14b3bc502",
                "380401faa5dca3c3d4354bae1bdde9e5a14b3b"
            ),
            "1.20.4" to listOf(
                "3c3f0110920508d5d83eed93d292f193afe7d705416c696365000000010000",
                "3c3f01faa5dca3c3d4354bae1bdde9e5a14b3b03426f62000000010000",
                "3c1001faa5dca3c3d4354bae1bdde9e5a14b3bc502",
                "3b01faa5dca3c3d4354bae1bdde9e5a14b3b"
            )
        )) serverScenario(version, roster = true) {
            join("Alice")
            advanceTo(1)
            join("Bob")
            advanceTo(2)
            updatePlayer("Bob", ping = 325)
            advanceTo(3)
            disconnect("Bob")
            fun bytes(name: String) = packets(name).map { it.id.toString(16) + it.payload.toHexString() }
            assertEquals(reference, bytes("Alice"))
            assertEquals(listOf(0L, 1L, 2L, 3L), packets("Alice").map { it.tick })
            assertEquals(reference.take(3), bytes("Bob"))
            assertEquals(listOf(1L, 1L, 2L), packets("Bob").map { it.tick })
        }
    }

    @Test
    fun `Bukkit conversion preserves a styled multiline header and bold footer`() {
        assertEquals("git-Paper-499", System.getProperty("hud.build.1.20.4"))
        serverScenario("1.20.4") {
            join("Alice").setPlayerListHeaderFooter("§aHello\n\nAlice", "§lBye")
            val packet = packets("Alice").single()
            assertEquals(0x6a, packet.id)
            assertEquals(
                "0a080005636f6c6f720005677265656e08000474657874000c48656c6c6f0a0a416c69636500" +
                    "0a010004626f6c640108000474657874000342796500",
                packet.payload.toHexString()
            )
        }
    }

    @Test
    fun `automatic and forced sends match the header and footer references with unchanged updates suppressed`() {
        for ((version, adapter) in listOf("1.8.8" to null, "1.20.4" to null, "1.20.4" to "nms-v1_20_R3")) {
            scenario(version, adapter = adapter) {
                val alice = join("Alice")
                join("Bob")
                api.setPlayerListHeaderAndFooter(alice, "Hello", "")
                advanceTo(100)
                api.clearPlayerListHeaderAndFooter(alice)
                advanceTo(102)
                val expected = if (version == "1.8.8") listOf("47072248656c6c6f22022222", "47022222022222")
                    else listOf("6a08000548656c6c6f080000", "6a080000080000")
                assertEquals(expected, packets("Alice").map { it.id.toString(16) + it.payload.toHexString() })
                assertEquals(emptyList(), packets("Bob"))
            }
        }
    }

    @Test
    fun `the roster balances columns at twenty rows and reveals the next player after a departure`() {
        serverScenario("1.8.8", roster = true) {
            fun columns() = client("Player01").apply { playerListOpen = true }.playerList!!.columns
            capacity(100)
            val sizes = mapOf(
                20 to listOf(20), 21 to listOf(11, 10), 40 to listOf(20, 20),
                41 to listOf(14, 14, 13), 61 to listOf(16, 16, 16, 13), 81 to listOf(20, 20, 20, 20)
            )
            for (i in 1..81) {
                join("Player" + i.toString().padStart(2, '0'))
                sizes[i]?.let { assertEquals(it, columns().map { it.size }, "$i players") }
            }
            assertEquals("Player80", columns().last().last().name)
            disconnect("Player10")
            assertEquals("Player81", columns().last().last().name)
        }
    }

    @Test
    fun `toggling the configured player list affects only the sender and preserves both rosters`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("advanced.yml").writeText("usingConfig: true")
            for (file in listOf("scoreboard", "welcome-title", "welcome-actionbar")) {
                folder.resolve("$file.yml").writeText("enabled: false")
            }
            folder.resolve("player-list.yml").writeText("""
                header: |-
                  &aHello

                  %{name}
                footer: '&lBye'
            """.trimIndent())
            for (version in listOf("1.8.8", "1.20.4")) scenario(version, folder, roster = true) {
                val alice = join("Alice", returning = true)
                join("Bob", returning = true)
                updatePlayer("Alice", permissions = setOf("titlemanager.command.playerlist.toggle"))
                fun overlay(name: String) = client(name).apply { playerListOpen = true }.playerList!!
                advanceTo(5)
                val before = overlay("Alice")
                assertEquals("§aHello\n\nAlice", before.header)
                assertEquals("§lBye", before.footer)
                assertEquals("§aHello\n\nBob", overlay("Bob").header)
                val bob = packets("Bob")
                command("tm playerlist toggle", alice)
                advanceTo(10)
                assertEquals(before.copy(header = "", footer = ""), overlay("Alice"))
                command("tm playerlist toggle", alice)
                advanceTo(15)
                assertEquals(before, overlay("Alice"))
                assertEquals(bob, packets("Bob"))
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `a full roster explains how to admit another player`() {
        scenario("1.20.4", roster = true) {
            capacity(1)
            join("Alice")
            val error = kotlin.test.assertFailsWith<IllegalArgumentException> { join("Bob") }
            kotlin.test.assertContains(error.message.orEmpty(), "capacity")
            capacity(2)
            join("Bob")
            assertEquals(2, client("Bob").apply { playerListOpen = true }.playerList!!.columns.single().size)
        }
    }
}
