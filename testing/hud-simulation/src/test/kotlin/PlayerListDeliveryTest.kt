package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertEquals

internal const val STYLED_PLAYER_LIST_REFERENCE =
    "0a080005636f6c6f720005677265656e08000474657874000c48656c6c6f0a0a416c69636500" +
        "0a010004626f6c640108000474657874000342796500"

class PlayerListDeliveryTest {
    @Test
    fun `adding global settings updates inheritance for an online player without editing the list`() {
        val inputs = mapOf(
            "advanced.yml" to "usingConfig: true\ntextFormat: legacy",
            "styles.yml" to "styles: {}",
            "icons.yml" to "icons: {}",
            "player-list.yml" to "header: Main\nfooter: Shared\nworlds: {island: {header: Island}}",
        )
        withScenarioFiles(inputs) { folder ->
            scenario("1.20.4", folder) {
                join("Alice")
                changeWorld("Alice", "island")
                advanceTo(5)
                fun list() = client("Alice").apply { playerListOpen = true }.playerList!!
                assertEquals("Island", list().header)
                kotlin.test.assertContains(list().footer, "World time:")
                reload(ScenarioFiles(folder).read() + ("config.yml" to "schemaVersion: 1\nformatting: {textFormat: legacy}"))
                advanceTo(10)
                assertEquals("Island", list().header)
                assertEquals("Shared", list().footer)
            }
        }
    }

    @Test
    fun `changing and clearing individual fields preserves the other field and both rosters`() {
        fun header(value: String) = IntegrationResponses(ranks = mapOf("Alice" to value))
        for ((version, adapter) in listOf("1.8.8" to null, "1.20.4" to null, "1.20.4" to "nms-v1_20_R3")) {
            val trace = scenario(version, adapter = adapter, roster = true, integrations = header("&aHello\n\nAlice")) {
                val alice = join("Alice")
                join("Bob")
                fun overlay(name: String) = client(name).apply { playerListOpen = true }.playerList!!
                val before = overlay("Alice")
                val bob = overlay("Bob")
                fun checkAt(tick: Long, top: String, bottom: String) {
                    advanceTo(tick)
                    assertEquals(before.copy(header = top, footer = bottom), overlay("Alice"))
                    assertEquals(bob, overlay("Bob"))
                }
                updatePlayer("Alice", displayName = "&lBye")
                api.playerLists.show(alice, "%hud_rank%", "%{nick}")
                checkAt(1, "&aHello\n\nAlice", "&lBye")
                integrations(header("&bWelcome\n\nAlice"))
                checkAt(22, "&bWelcome\n\nAlice", "&lBye")
                updatePlayer("Alice", displayName = "&lBack")
                checkAt(42, "&bWelcome\n\nAlice", "&lBack")
                integrations(header(""))
                checkAt(62, "", "&lBack")
                integrations(header("&aHello\n\nAlice"))
                checkAt(82, "&aHello\n\nAlice", "&lBack")
                updatePlayer("Alice", displayName = "")
                checkAt(102, "&aHello\n\nAlice", "")
                assertEquals(listOf(1L, 21L, 42L, 61L, 81L, 102L), packets("Alice").filter { it.tick > 0 }.map { it.tick })
            }
            // Exclude the initial pair and the join roster. Each subsequent update
            // converts one field but writes both, even when one becomes empty.
            val bytes = if (version == "1.8.8") 166L else 118L
            assertEquals(
                HudWork(renders = 5, lookups = 5, formats = 2, conversions = 5, scheduled = 14, packets = 5, bytes = bytes),
                trace.work(2L..102, "Alice", Display.PLAYER_LIST),
            )
            assertEquals(HudWork(), trace.work(1L..102, "Bob"))
        }
    }

    @Test
    fun `only Clients supporting RGB see a change between nearby reds after a redundant color span`() {
        val red = "%{color:#fe5555}"
        val inputs = mapOf(
            "animations/color.txt" to
                "[0;4;0]${red}Hello\n[0;4;0]${red}He${red}llo\n[0;4;0]%{color:#fd5555}Hello\n",
        )
        for ((version, adapter) in listOf("1.8.8" to null, "1.20.4" to null, "1.20.4" to "nms-v1_20_R3")) {
            withScenarioFiles(inputs) { folder ->
                scenario(version, folder, adapter = adapter) {
                    api.playerLists.show(join("Alice"), "\${color}", "")
                    fun header() = client("Alice").apply { playerListOpen = true }.playerList!!.header
                    val legacy = version == "1.8.8"
                    advanceTo(6)
                    assertEquals(if (legacy) "§cHello" else "§x§f§e§5§5§5§5Hello", header())
                    assertEquals(listOf(1L), packets("Alice").map { it.tick })
                    advanceTo(10)
                    assertEquals(if (legacy) "§cHello" else "§x§f§d§5§5§5§5Hello", header())
                    assertEquals(if (legacy) listOf(1L) else listOf(1L, 10L), packets("Alice").map { it.tick })
                }
            }
        }
    }

    @Test
    fun `a redundant formatting reset sends no new Player list packet`() {
        val inputs = mapOf("animations/equivalent.txt" to "[0;4;0]Hello\n[0;4;0]&rHello\n")
        for ((version, adapter) in listOf(
            "1.8.8" to null,
            "1.8.8" to "legacy-direct-nms-v1_8_R3",
            "1.16.5" to null,
            "1.20.4" to null,
            "1.20.4" to "nms-v1_20_R3",
        )) {
            fun replay() = withScenarioFiles(inputs) { folder ->
                scenario(version, folder, adapter = adapter) {
                    api.playerLists.show(join("Alice"), "\${equivalent}", "")
                    join("Bob")
                    advanceTo(1)
                    assertEquals("Hello", client("Alice").apply { playerListOpen = true }.playerList!!.header)
                    advanceTo(11)
                    assertEquals("Hello", client("Alice").apply { playerListOpen = true }.playerList!!.header)
                }
            }
            val trace = replay()
            val bytes = if (version == "1.16.5") 52L else 12L
            assertEquals(
                HudWork(renders = 3, conversions = 4, scheduled = 6, packets = 1, bytes = bytes, preparedFrames = 2),
                trace.work(player = "Alice"),
            )
            assertEquals(HudWork(), trace.work(player = "Bob"))
            val repeated = replay()
            repeated.assertMatches(trace)
            assertEquals(trace.operations, repeated.operations)
        }
    }

    @Test
    fun `the roster reaches existing and new connections through the target player info writers`() {
        for ((version, reference) in listOf(
            "1.8.8" to listOf(
                "38000110920508d5d83eed93d292f193afe7d705416c69636500000000",
                "380001faa5dca3c3d4354bae1bdde9e5a14b3b03426f6200000000",
                "380201faa5dca3c3d4354bae1bdde9e5a14b3bc502",
                "380401faa5dca3c3d4354bae1bdde9e5a14b3b",
            ),
            "1.20.4" to listOf(
                "3c3f0110920508d5d83eed93d292f193afe7d705416c696365000000010000",
                "3c3f01faa5dca3c3d4354bae1bdde9e5a14b3b03426f62000000010000",
                "3c1001faa5dca3c3d4354bae1bdde9e5a14b3bc502",
                "3b01faa5dca3c3d4354bae1bdde9e5a14b3b",
            ),
        )) {
            serverScenario(version, roster = true) {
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
    }

    @Test
    fun `Bukkit conversion preserves a styled multiline header and bold footer`() {
        assertEquals("git-Paper-499", System.getProperty("hud.build.1.20.4"))
        serverScenario("1.20.4") {
            join("Alice").setPlayerListHeaderFooter("§aHello\n\nAlice", "§lBye")
            val packet = packets("Alice").single()
            assertEquals(0x6a, packet.id)
            assertEquals(
                STYLED_PLAYER_LIST_REFERENCE,
                packet.payload.toHexString(),
            )
        }
    }

    @Test
    fun `automatic and forced sends match the header and footer references with unchanged updates suppressed`() {
        for ((version, adapter) in listOf("1.8.8" to null, "1.20.4" to null, "1.20.4" to "nms-v1_20_R3")) {
            scenario(version, adapter = adapter) {
                val alice = join("Alice")
                join("Bob")
                val session = api.playerLists.show(alice, "Hello", "")
                advanceTo(100)
                session.close()
                advanceTo(102)
                val expected = if (version == "1.8.8") {
                    listOf("47072248656c6c6f22022222", "47022222022222")
                } else {
                    listOf("6a08000548656c6c6f080000", "6a080000080000")
                }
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
                20 to listOf(20),
                21 to listOf(11, 10),
                40 to listOf(20, 20),
                41 to listOf(14, 14, 13),
                61 to listOf(16, 16, 16, 13),
                81 to listOf(20, 20, 20, 20),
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
    fun `toggling and changing worlds replace only the affected Player list and preserve both rosters`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("advanced.yml").writeText("usingConfig: true")
            for (file in listOf("scoreboard", "welcome-title", "welcome-actionbar")) {
                folder.resolve("$file.yml").writeText("enabled: false")
            }
            folder.resolve("player-list.yml").writeText(
                """
                header: |-
                  &aHello

                  %{name}
                footer: '&lBye'
                worlds:
                  island:
                    header: '&bIsland'
                    footer: ''
                """.trimIndent(),
            )
            for ((version, adapter) in listOf("1.8.8" to null, "1.20.4" to null, "1.20.4" to "nms-v1_20_R3")) {
                scenario(version, folder, adapter = adapter, roster = true) {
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
                    changeWorld("Alice", "island")
                    advanceTo(17)
                    assertEquals(before.copy(header = "§bIsland", footer = ""), overlay("Alice"))
                    changeWorld("Alice", "world")
                    advanceTo(19)
                    assertEquals(before, overlay("Alice"))
                    assertEquals(bob, packets("Bob"))
                }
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
