package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.hud.PlayerListPacket
import dev.tarkan.titlemanager.hud.SidebarPacket
import dev.tarkan.titlemanager.hud.TitlePacket
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.World.Environment
import org.bukkit.attribute.Attribute
import org.bukkit.attribute.AttributeModifier
import org.bukkit.block.Biome
import org.junit.jupiter.api.io.TempDir
import org.mockbukkit.mockbukkit.block.BiomeMock
import java.io.File
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IntegrationScenarioTest {
    @Test
    fun `dynamic diagnostics are bounded and successful reload retires stale keys`() {
        scenario("1.20.4", integrations = IntegrationResponses()) {
            join("Alice")
            repeat(80) { index ->
                command("tm msg Alice %{papi:hud_unknown$index}")
                advanceTo(environment().tick + 1)
            }
            val warnings = hudWarning.orEmpty()
            assertTrue("hud_unknown79" in warnings)
            assertTrue("hud_unknown0'" !in warnings)
            command("tm reload")
            assertTrue("hud_unknown" !in hudWarning.orEmpty())
        }
    }

    @Test
    fun `a shared player name preserves independent transformations`() {
        scenario("1.20.4") {
            api.playerLists.show(join("Alice"), "%{name} %{name|upper}", "%{name|lower}")
            advanceTo(5)
            val list = client("Alice").apply { playerListOpen = true }.playerList!!
            assertEquals("Alice ALICE", list.header)
            assertEquals("alice", list.footer)
        }
    }

    @Test
    fun `animated mining rows update only the value and reuse one profile per connection`(@TempDir folder: File) {
        val example = File(System.getProperty("hudExamples"), "mining")
        val names = (1..8).map { "Miner$it" }
        fun measure(graphics: Boolean): List<Long> {
            val root = folder.resolve(if (graphics) "graphics" else "text")
            example.copyRecursively(root)
            root.resolve("advanced.yml").writeText("usingConfig: true")
            if (!graphics) {
                root.resolve("sidebar.yml").writeText(
                    """
                    textFormat: minimessage
                    title: 'Mining targets'
                    rows:
                      - {text: '%{player}', value: '${'$'}{target}'}
                      - {text: 'Alex', value: 'Stone'}
                    """.trimIndent(),
                )
                root.resolve("animations/target.txt").writeText("[0;20;0]Diamond\n[0;20;0]Emerald")
            }
            val ticks = mutableListOf<Long>()
            scenario("1.21.11", root) {
                val players = names.map { join(it) as SimulatedPlayer }
                advanceTo(5)
                for (player in players) {
                    val first = client(player.name).sidebar!!.rows.first()
                    assertEquals(if (graphics) "\uFFFC${player.name}" else player.name, first.text)
                }
                advanceTo(105)
                for (player in players) {
                    assertEquals(if (graphics) 1 else 0, player.profileReads, player.name)
                    val updates = packets(player.name).filter { it.tick > 5 && it.id in 0x6b..0x6c }
                    assertEquals(List(5) { 0x6c }, updates.map { it.id }, player.name)
                    ticks += updates.map { it.tick }
                }
            }
            return ticks
        }
        assertEquals(measure(false), measure(true))
    }

    @Test
    fun `animated icons change between native Player list frames without leaking recipient data`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("animations/badge.txt").apply {
            parentFile.mkdirs()
            writeText("[0;10;0]<shadow:#1267AB95><head:%{player}:false></shadow>\n[0;10;0]<sprite:item/diamond>")
        }
        folder.resolve("player-list.yml").writeText("header: '\${badge}'\nfooter: 'Online'")
        scenario("1.21.9", folder) {
            val names = listOf("Alice", "Bob")
            names.forEach { join(it) }
            advanceTo(24)
            val alice = checkNotNull(javaClass.getResource("/formatting/1.21.9-head.hex")).readText().trim().drop(2)
            for (name in names) {
                val headers = packets(name).filter { it.id == 0x78 }.map { it.payload }
                assertEquals(3, headers.size)
                assertContains(headers.first().decodeToString(), name)
                if (name == "Alice") assertContains(headers.first().toHexString(), alice)
                assertContains(headers[1].decodeToString(), "minecraft:item/diamond")
                assertFalse(name in headers[1].decodeToString())
                assertEquals(headers.first().toHexString(), headers.last().toHexString())
            }
        }
    }

    @Test
    fun `live inline graphics update one Sidebar row without changing its score or other viewers`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("icons.yml").writeText(
            """
            icons:
              token: {sprite: "item/%{papi:hud_rank}", fallback: "Unavailable"}
            """.trimIndent(),
        )
        folder.resolve("scoreboard.yml").writeText(
            """
            updateIntervalMilliseconds: 1000
            rows:
              - {text: '<gold>A<icon:token>B</gold>', showScore: true}
              - {text: '<head:%{player}>%{player}', showScore: true}
            """.trimIndent(),
        )
        val ranks = (1..8).associate { "Viewer$it" to "diamond" }
        scenario("1.21.11", folder, integrations = IntegrationResponses(ranks = ranks)) {
            ranks.keys.forEach { join(it) }
            advanceTo(5)
            // Protocol 774 team and score packets. Only replacing the row label is necessary.
            fun updates(name: String) = packets(name).filter { it.id == 0x6b || it.id == 0x6c }
            val initial = ranks.keys.associateWith(::updates)
            for ((name, packets) in initial) {
                val rows = packets.filter { it.id == 0x6b }.map { it.payload.decodeToString() }
                assertEquals(1, rows.count { "minecraft:item/diamond" in it && "minecraft:items" in it })
                assertEquals(1, rows.count { "player" in it && name in it })
            }
            val requests = placeholderRequests
            fun rank(value: String) = IntegrationResponses(ranks = ranks + ("Viewer1" to value))
            at(9, rank("bad><head:Mallory"))
            advanceTo(25)
            val unavailable = updates("Viewer1").drop(initial.getValue("Viewer1").size).single()
            assertEquals(0x6b, unavailable.id)
            assertContains(unavailable.payload.decodeToString(), "Unavailable")
            assertFalse("Mallory" in unavailable.payload.decodeToString())
            assertContains(hudWarning.orEmpty(), "icons.token")
            at(29, rank("emerald"))
            advanceTo(65)
            val changes = updates("Viewer1").drop(initial.getValue("Viewer1").size)
            assertEquals(listOf(0x6b, 0x6b), changes.map { it.id })
            assertContains(changes.last().payload.decodeToString(), "minecraft:item/emerald")
            for (name in ranks.keys - "Viewer1") assertEquals(initial.getValue(name), updates(name))
            assertEquals(3 * ranks.size, placeholderRequests - requests)
        }
    }

    @Test
    fun `a Welcome on an older client reads the recipient's sprite name without exposing injected tags`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true\ntextFormat: minimessage")
        folder.resolve("welcome-title.yml").writeText(
            """
            title: 'A<sprite:items:item/%{papi:hud_rank}>B'
            subtitle: '<sprite:%{papi:hud_rank}>!'
            delayMilliseconds: 0
            """.trimIndent(),
        )
        val ranks = IntegrationResponses(
            ranks = mapOf(
                "Alice" to "diamond",
                "Bob" to "experience_bottle",
                "Eve" to "bad><red>Oops",
            ),
        )
        scenario("1.21.5", folder, integrations = ranks) {
            for (name in ranks.ranks.keys) join(name, returning = true)
            advanceTo(5)
            assertEquals("ADiamondB", client("Alice").title)
            assertEquals("AExperience bottleB", client("Bob").title)
            assertEquals("AB", client("Eve").title)
            assertEquals("!", client("Eve").subtitle)
        }
    }

    @Test
    fun `account refresh reads each provider once per viewer even with repeated and distinct pipelines`(@TempDir folder: File) {
        AccountExample.install(folder)
        val names = (1..16).map { "Player$it" }
        val responses = IntegrationResponses(
            balances = names.associateWith { 1234.565 },
            ranks = names.associateWith { "senior_builder" },
        )
        fun measure(header: String, footer: String): Pair<Int, Int> {
            folder.resolve("player-list.yml").writeText("textFormat: legacy\nheader: '$header'\nfooter: '$footer'")
            var cost = 0 to 0
            scenario("1.20.4", folder, integrations = responses) {
                for (name in names) join(name)
                advanceTo(5)
                val balances = balanceRequests
                val ranks = placeholderRequests
                fun updates() = names.sumOf { decoded(it).filterIsInstance<PlayerListPacket.HeaderFooter>().size }
                val delivered = updates()
                at(9, responses.copy(balances = responses.balances!! + ("Player1" to 7.0)))
                advanceTo(105)
                assertEquals(1, updates() - delivered)
                cost = (balanceRequests - balances) to (placeholderRequests - ranks)
            }
            return cost
        }
        val baseline = measure("%{balance}", "%{papi:hud_rank}")
        assertEquals(80 to 80, baseline)
        val repeated = measure("%{account} %{account}", "%{account}")
        val distinct = measure("%{account} %{money|compact} %{rank|upper}", "%{balance|round:1} %{papi:hud_rank|lower}")
        assertEquals(listOf(baseline, baseline), listOf(repeated, distinct))
    }

    @Test
    fun `account example delivers styled rank and funds alongside plain and rounded progress`(@TempDir folder: File) {
        AccountExample.install(folder)
        scenario("1.20.4", folder, integrations = AccountExample.initial) {
            join("Alice")
            join("Bob")
            at(0, AccountExample.alice)
            advanceTo(25)
            fun list(name: String) = client(name).apply { playerListOpen = true }.playerList!!
            AccountExample.check(list("Alice"), list("Bob"))
            integrations(IntegrationResponses())
            advanceTo(60)
            assertEquals("§aGuest · N/A", list("Alice").header)
            assertEquals("Health 78.75 / 78.8%", list("Alice").footer)
        }
    }

    @Test
    fun `a later join cannot reuse a simulated identity while its player is online`() {
        scenario("1.20.4") {
            join("Bob")
            // Alice's deterministic offline UUID.
            at(2, EnvironmentInput.Player("Bob", uuid = "10920508-d5d8-3eed-93d2-92f193afe7d7"))
            val failure = assertFailsWith<IllegalArgumentException> { join("Alice") }
            assertContains(failure.message.orEmpty(), "UUID")
            command("tm msg Bob %{uuid}")
            advanceTo(5)
            assertEquals("10920508-d5d8-3eed-93d2-92f193afe7d7", client("Bob").title)
        }
    }

    @Test
    fun `location and biome reads are shared across displays only when referenced`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        fun reads(text: String, expectedBiomes: Int): List<Int> {
            folder.resolve("scoreboard.yml").writeText("title: '$text'\nrows: ['%{locale}']")
            folder.resolve("player-list.yml").writeText("header: '$text'\nfooter: '%{locale}'")
            val reads = mutableListOf<Int>()
            scenario("1.20.4", folder) {
                val alice = join("Alice") as SimulatedPlayer
                val bob = join("Bob") as SimulatedPlayer
                val server = alice.server as SimulatedServer
                advanceTo(5)
                fun updates() = decoded("Bob").filter { it is SidebarPacket || it is PlayerListPacket.HeaderFooter }
                val packetsBefore = updates()
                val start = listOf(alice.locationReads, bob.locationReads, server.biomeReads)
                alice.setLocation(Location(alice.world, -1.5, 65.0, 7.0))
                advanceTo(45)
                reads += alice.locationReads - start[0]
                reads += bob.locationReads - start[1]
                assertEquals(expectedBiomes, server.biomeReads - start[2])
                assertEquals(packetsBefore, updates())
            }
            return reads
        }
        val baseline = reads("Here", 0)
        val active = baseline.map { it + 2 }
        assertEquals(active, reads("%{coordinates} %{direction} %{x} %{yaw} %{dimension}", 0))
        assertEquals(active, reads("%{coordinates} %{biome}", 4))
    }

    @Test
    fun `location distinguishes dimension from world name across teleports`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("player-list.yml").writeText("header: '%{world} %{dimension} %{builtin:dimension:upper} %{coordinates}'")
        for (version in listOf("1.8", "1.20.4")) {
            scenario(version, folder) {
                val alice = join("Alice", world = "haven")
                val caves = join("Bob", world = "caves").world
                caves.environment = Environment.NETHER
                val islands = join("Eve", world = "islands").world
                islands.environment = Environment.THE_END
                fun check(tick: Long, expected: String) {
                    advanceTo(tick)
                    val header = client("Alice").apply { playerListOpen = true }.playerList!!.header
                    assertEquals(expected, header, version)
                }
                alice.setLocation(Location(alice.world, 4.0, 68.5, 2.0))
                check(5, "haven Overworld OVERWORLD 4, 68, 2")
                check(alice.teleport(Location(caves, -0.5, 37.0, 0.0)))
                check(25, "caves Nether NETHER -1, 37, 0")
                check(alice.teleport(Location(islands, 12.0, 51.0, 1.0)))
                check(45, "islands The End THE END 12, 51, 1")
            }
        }
    }

    @Test
    fun `location resolves the biome at player height or reports a legacy column lookup`() {
        for (version in listOf("1.8", "1.14.4", "1.15.2", "1.20.4")) {
            scenario(version) {
                val alice = join("Alice")
                val column = version == "1.8" || version == "1.14.4"
                val forest = if (version == "1.8") {
                    val biome = spigot(version).loadClass("org.bukkit.block.Biome").getField("ROOFED_FOREST").get(null) as Enum<*>
                    BiomeMock(biome.name, biome.ordinal, NamespacedKey.minecraft("dark_forest"))
                } else {
                    Biome.DARK_FOREST
                }
                alice.world.setBiome(-1, 0, -4, forest)
                alice.world.setBiome(-1, 70, -4, Biome.BIRCH_FOREST)
                fun checkBiome(height: Double, tick: Long, expected: String) {
                    alice.setLocation(Location(alice.world, -0.2, height, -3.1))
                    command("tm msg Alice %{biome} %{builtin:biome:lower}")
                    advanceTo(tick)
                    assertEquals(expected, client("Alice").title, version)
                }
                val base = if (version == "1.8") "Roofed Forest roofed forest" else "Dark Forest dark forest"
                checkBiome(0.0, 2, base)
                checkBiome(70.8, 4, if (column) base else "Birch Forest birch forest")
                assertEquals(column, "%{biome}" in hudWarning.orEmpty(), version)
            }
        }
    }

    @Test
    fun `location follows rotation through compass boundaries without normalizing the displayed yaw`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("player-list.yml").writeText("header: '%{yaw} %{pitch:1} %{direction} %{builtin:direction:upper}'")
        scenario("1.20.4", folder) {
            val alice = join("Alice")
            val rotations = listOf(
                -450f to "East", -135f to "Northeast", -45f to "Southeast", -22.5f to "South",
                22.49f to "South", 22.5f to "Southwest", 67.5f to "West", 135f to "Northwest", 540f to "North",
            )
            for ((index, rotation) in rotations.withIndex()) {
                val (yaw, direction) = rotation
                alice.setLocation(
                    alice.location.apply {
                        this.yaw = yaw
                        pitch = -12.56f
                    },
                )
                advanceTo(5L + index * 20)
                val header = client("Alice").apply { playerListOpen = true }.playerList!!.header
                assertEquals("${yaw.toString().removeSuffix(".0")} -12.6 $direction ${direction.uppercase()}", header)
            }
        }
    }

    @Test
    fun `location floors block coordinates but uses precise positions for numeric operations`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("player-list.yml").writeText(
            """
            header: '%{x} %{y} %{z} / %{coordinates}'
            footer: '%{builtin:x:1} %{y|fixed:3} %{z|multiply:10000}'
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            val alice = join("Alice")
            val bob = join("Bob")
            alice.setLocation(Location(alice.world, -0.2, 64.125, -2.0001))
            bob.setLocation(Location(bob.world, 1.75, -1.5, 0.0))
            fun check(name: String, blocks: String, precise: String) {
                val list = client(name).apply { playerListOpen = true }.playerList!!
                assertEquals(blocks, list.header)
                assertEquals(precise, list.footer)
            }
            advanceTo(5)
            check("Alice", "-1 64 -3 / -1, 64, -3", "-0.2 64.125 -20001")
            check("Bob", "1 -2 0 / 1, -2, 0", "1.8 -1.500 0")
            alice.setLocation(alice.location.subtract(1.0, 0.0, 0.0))
            advanceTo(25)
            check("Alice", "-2 64 -3 / -2, 64, -3", "-1.2 64.125 -20001")
        }
    }

    @Test
    fun `identity reuses UUID and reads only displayed player state once per refresh`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        // The server reads UUIDs during ordinary ticks too. Measure that baseline with a literal.
        fun uuidReads(label: String): List<Int> {
            folder.resolve("scoreboard.yml").writeText("title: '%{locale}'\nrows: ['$label']")
            folder.resolve("player-list.yml").writeText("header: '$label %{locale}'\nfooter: Identity")
            val reads = mutableListOf<Int>()
            scenario("1.20.4", folder) {
                val alice = join("Alice") as SimulatedPlayer
                val bob = join("Bob") as SimulatedPlayer
                val players = listOf(alice, bob)
                fun updates() = decoded("Bob").filter { it is SidebarPacket || it is PlayerListPacket.HeaderFooter }
                advanceTo(5)
                val initial = players.map { Triple(it.uuidReads, it.localeReads, it.sprintReads) }
                val delivered = updates()
                alice.setLocale(Locale.GERMANY)
                advanceTo(45)
                players.zip(initial).forEach { (player, start) ->
                    val (uuid, locale, sprint) = start
                    reads += player.uuidReads - uuid
                    assertEquals(locale + 2, player.localeReads)
                    assertEquals(sprint, player.sprintReads)
                }
                assertEquals(delivered, updates())
                assertEquals("de_de", client("Alice").sidebar!!.title)
            }
            return reads
        }
        assertEquals(uuidReads("Player"), uuidReads("%{uuid}"))
    }

    @Test
    fun `identity uses actual swimming state and reports when it is unavailable`() {
        for (version in listOf("1.8", "1.12.2", "1.13", "1.17.1", "1.20.4")) {
            scenario(version) {
                val alice = join("Alice")
                alice.isInWater = true
                val supported = version !in listOf("1.8", "1.12.2")
                command("tm msg Alice %{is-swimming} %{builtin:is-swimming|default:Unknown}")
                advanceTo(2)
                assertEquals(if (supported) "false false" else "unavailable Unknown", client("Alice").title)
                assertEquals(!supported, "%{is-swimming}" in hudWarning.orEmpty())
                alice.isSwimming = true
                command("tm msg Alice %{is-swimming}")
                advanceTo(4)
                assertEquals(if (supported) "true" else "unavailable", client("Alice").title)
            }
        }
    }

    @Test
    fun `identity follows each player's movement and operator status`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("player-list.yml").writeText(
            """
            header: '%{is-flying} %{is-sneaking} %{is-sprinting} %{is-op}'
            """.trimIndent(),
        )
        for (version in listOf("1.8", "1.20.4")) {
            scenario(version, folder) {
                val alice = join("Alice")
                val bob = join("Bob")
                alice.allowFlight = true
                bob.isSprinting = true
                bob.isOp = true
                fun checkFlags(tick: Long, expected: String) {
                    advanceTo(tick)
                    fun header(name: String) = client(name).apply { playerListOpen = true }.playerList!!.header
                    assertEquals(expected, header("Alice"))
                    assertEquals("false false true true", header("Bob"))
                }
                checkFlags(5, "false false false false")
                alice.isFlying = true
                checkFlags(25, "true false false false")
                alice.isFlying = false
                alice.isSneaking = true
                alice.isOp = true
                checkFlags(45, "false true false true")
                alice.isSneaking = false
                alice.isSprinting = true
                alice.isOp = false
                checkFlags(65, "false false true false")
            }
        }
    }

    @Test
    fun `identity shows each UUID and follows locale changes on Spigot and Bukkit`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("player-list.yml").writeText("header: '%{uuid} %{locale}'")
        for (version in listOf("1.8", "1.11.2", "1.12.2", "1.20.4")) {
            scenario(version, folder) {
                val alice = join("Alice")
                val bob = join("Bob")
                alice.setLocale(Locale.US)
                bob.setLocale(Locale.GERMANY)
                fun header(name: String) = client(name).apply { playerListOpen = true }.playerList!!.header
                advanceTo(5)
                assertEquals("${alice.uniqueId} en_us", header("Alice"))
                assertEquals("${bob.uniqueId} de_de", header("Bob"))
                alice.setLocale(Locale.UK)
                advanceTo(25)
                assertEquals("${alice.uniqueId} en_gb", header("Alice"))
                assertEquals("${bob.uniqueId} de_de", header("Bob"))
                assertEquals(version in listOf("1.8", "1.11.2"), "Spigot" in hudWarning.orEmpty())
            }
        }
    }

    @Test
    fun `identity follows game mode changes independently of the Player list`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText(
            """
            title: '%{gamemode}'
            rows: ['%{gamemode:lower}', '%{builtin:gamemode:upper}', '%{gamemode:title}']
            """.trimIndent(),
        )
        for (version in listOf("1.8", "1.20.4")) {
            scenario(version, folder) {
                val alice = join("Alice")
                val bob = join("Bob")
                alice.gameMode = GameMode.SURVIVAL
                bob.gameMode = GameMode.CREATIVE
                advanceTo(5)
                assertEquals("Survival", client("Alice").sidebar!!.title)
                assertEquals(listOf("creative", "CREATIVE", "Creative"), client("Bob").sidebar!!.rows.map { it.text })
                alice.gameMode = GameMode.SPECTATOR
                advanceTo(25)
                assertEquals("Spectator", client("Alice").sidebar!!.title)
                assertEquals("Creative", client("Bob").sidebar!!.title)
            }
        }
    }

    @Test
    fun `named formats default to US separators and reload across displays`(@TempDir folder: File) {
        val files = mapOf(
            "advanced.yml" to "usingConfig: true\ntextFormat: minimessage",
            "placeholder.yml" to "formats: {currency: {pattern: '#,##0.00', prefix: '$'}}",
            "player-list.yml" to "header: '%{balance|format:currency}'\nfooter: '%{balance}'",
            "scoreboard.yml" to "title: Funds\nrows: ['%{balance|format:currency}']",
        )
        files.forEach { (name, body) -> folder.resolve(name).writeText(body) }
        val responses = IntegrationResponses(balances = mapOf("Alice" to 1234.5))
        val host = Locale.getDefault(Locale.Category.FORMAT)
        try {
            Locale.setDefault(Locale.Category.FORMAT, Locale.GERMANY)
            scenario("1.20.4", folder, integrations = responses) {
                join("Alice")
                fun checkDisplays(tick: Long, expected: String) {
                    advanceTo(tick)
                    val state = client("Alice").apply { playerListOpen = true }
                    assertEquals(expected, state.playerList!!.header)
                    assertEquals("1,234.5", state.playerList!!.footer)
                    assertEquals(expected, state.sidebar!!.rows.single().text)
                }
                checkDisplays(5, "$1,234.50")
                reload(files + ("placeholder.yml" to "formats: {currency: {pattern: '0', suffix: ' coins'}}"))
                checkDisplays(10, "1235 coins")
            }
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, host)
        }
    }

    @Test
    fun `named formats share a locale and use raw balance alongside the Vault display`(@TempDir folder: File) {
        folder.resolve("placeholder.yml").writeText(
            """
            locale: de-DE
            numberFormat:
              format: "0.0"
            formats:
              currency:
                pattern: "#,##0.00"
                prefix: "$"
              statistics:
                pattern: "#,##0.##"
              percentage:
                pattern: "0.##"
                suffix: "%"
            """.trimIndent(),
        )
        val responses = IntegrationResponses(balances = mapOf("Alice" to 1234.565))
        scenario("1.20.4", folder, integrations = responses) {
            join("Alice")
            updatePlayer("Alice", health = 15.75)
            command(
                "tm msg Alice %{balance} %{balance|format:currency}<nl>" +
                    "%{money|format:statistics} %{health-percentage|format:percentage}",
            )
            advanceTo(2)
            assertEquals("1234,6 $1.234,57", client("Alice").title)
            assertEquals("1.234,57 78,75%", client("Alice").subtitle)
            command("tm msg Alice %{balance|round:1|format:currency|number} %{balance|round:1|format:statistics|number}")
            advanceTo(4)
            assertEquals("1,234.60 1,234.6", client("Alice").title)
        }
    }

    @Test
    fun `visible defaults cover missing and empty styled values and allow later edits`(@TempDir folder: File) {
        folder.resolve("placeholder.yml").writeText("aliases: {empty: '', styles: '§c§l', flag: 'false'}")
        scenario("1.20.4", folder) {
            join("Alice")
            command(
                "tm msg Alice %{empty|default:Guest|upper} %{styles|default:Visitor} %{balance|default:None|lower}" +
                    "<nl>%{flag|default:Unknown} %{ping|default:Unknown}",
            )
            advanceTo(2)
            assertEquals("GUEST Visitor none", client("Alice").title)
            assertEquals("false 0", client("Alice").subtitle)
        }
    }

    @Test
    fun `survival shows each player's hunger saturation and exhaustion independently`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("player-list.yml").writeText(
            """
            header: '%{food} %{food-percentage}% %{saturation} %{exhaustion} %{builtin:exhaustion:3}'
            """.trimIndent(),
        )
        for (version in listOf("1.8", "1.20.4")) {
            scenario(version, folder) {
                val alice = join("Alice")
                val bob = join("Bob")
                bob.foodLevel = 16
                bob.saturation = 3.5f
                bob.exhaustion = 1.125f
                fun header(name: String) = client(name).apply { playerListOpen = true }.playerList!!.header
                fun checkHunger(tick: Long, expected: String) {
                    advanceTo(tick)
                    assertEquals(expected, header("Alice"))
                    assertEquals("16 80% 3.5 1.13 1.125", header("Bob"))
                }
                alice.foodLevel = 8
                alice.saturation = 0f
                alice.exhaustion = 0f
                checkHunger(5, "8 40% 0 0 0")
                alice.foodLevel = 20
                alice.saturation = 7.25f
                checkHunger(25, "20 100% 7.25 0 0")
                alice.exhaustion = 2.5f
                checkHunger(45, "20 100% 7.25 2.5 2.5")
            }
        }
    }

    @Test
    fun `survival follows each player's air supply through submersion and replenishment`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("player-list.yml").writeText(
            """
            header: '%{air}/%{max-air} %{air-percentage}% %{air-seconds}s'
            """.trimIndent(),
        )
        for (version in listOf("1.8", "1.20.4")) {
            scenario(version, folder) {
                val alice = join("Alice")
                val bob = join("Bob")
                bob.maximumAir = 600
                bob.remainingAir = 241
                fun header(name: String) = client(name).apply { playerListOpen = true }.playerList!!.header
                fun checkAir(tick: Long, remaining: Int, expected: String) {
                    alice.remainingAir = remaining
                    advanceTo(tick)
                    assertEquals(expected, header("Alice"))
                    assertEquals("241/600 40.17% 12.05s", header("Bob"))
                }
                alice.maximumAir = 300
                checkAir(5, 240, "240/300 80% 12s")
                checkAir(25, 1, "1/300 0.33% 0.05s")
                checkAir(45, -8, "0/300 0% 0s")
                checkAir(65, 300, "300/300 100% 15s")
                alice.maximumAir = 400
                checkAir(85, 300, "300/400 75% 15s")
            }
        }
    }

    @Test
    fun `survival keeps percentages bounded when maximum air is invalid or exceeded`() {
        for (version in listOf("1.8", "1.20.4")) {
            scenario(version) {
                val alice = join("Alice")
                alice.remainingAir = 30
                fun checkPercentage(tick: Long, maximum: Int, expected: String) {
                    alice.maximumAir = maximum
                    command("tm msg Alice %{air} %{air-seconds} %{builtin:air-percentage}")
                    advanceTo(tick)
                    assertEquals(expected, client("Alice").title)
                }
                checkPercentage(2, 0, "30 1.5 0")
                checkPercentage(4, -1, "30 1.5 0")
                checkPercentage(6, 20, "30 1.5 100")
            }
        }
    }

    @Test
    fun `rapid air changes share one reading per refresh and send only visible changes`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("title: Air\nrows: ['%{air-percentage:0}%']")
        folder.resolve("player-list.yml").writeText("header: '%{builtin:air-percentage:0}'\nfooter: ''")
        // Header and empty footer, encoded as JSON strings on 1.8.8 and anonymous NBT strings on 1.20.4.
        for ((version, reference) in listOf(
            "1.8.8" to listOf("47052231303022022222", "470422383022022222", "470422323022022222"),
            "1.20.4" to listOf("6a080003313030080000", "6a0800023830080000", "6a0800023230080000"),
        )) {
            scenario(version, folder) {
                val alice = join("Alice") as SimulatedPlayer
                val bob = join("Bob") as SimulatedPlayer
                val players = listOf(alice, bob)
                fun unused() = players.map {
                    listOf(
                        it.foodReads, it.healthReads, it.maximumHealthReads, it.absorptionReads,
                        it.levelCostReads, it.progressReads, it.totalExperienceReads, it.localeReads, it.sprintReads,
                    )
                }
                fun headers(name: String) = packets(name).filter { it.id == if (version == "1.8.8") 0x47 else 0x6a }
                    .map { it.id.toString(16) + it.payload.toHexString() }
                fun sidebar(name: String) = decoded(name).filterIsInstance<SidebarPacket>()
                advanceTo(5)
                val baseline = unused()
                val air = players.map { it.airReads to it.maximumAirReads }
                val idle = sidebar("Bob")
                val initial = sidebar("Alice").size
                // 239 and 240 ticks both display as 80%. The third refresh drops to 20%.
                for (tick in 6L..65L) {
                    alice.remainingAir = (if (tick <= 45) 240 else 60) - (tick % 2).toInt()
                    advanceTo(tick)
                }
                assertEquals(baseline, unused())
                for ((player, start) in players.zip(air)) {
                    assertEquals(start.first + 3, player.airReads)
                    assertEquals(start.second + 3, player.maximumAirReads)
                }
                assertEquals(reference, headers("Alice"))
                assertEquals(reference.take(1), headers("Bob"))
                assertEquals(idle, sidebar("Bob"))
                assertEquals(2, sidebar("Alice").size - initial)
                assertEquals("20%", client("Alice").sidebar!!.rows.single().text)
            }
        }
    }

    @Test
    fun `survival reads only displayed inputs once per player per refresh`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("title: Survival\nrows: ['%{food} food', '%{air} ticks']")
        folder.resolve("player-list.yml").writeText("header: '%{food-percentage}% %{air-seconds}s'\nfooter: Survival")
        scenario("1.20.4", folder) {
            val alice = join("Alice") as SimulatedPlayer
            val bob = join("Bob") as SimulatedPlayer
            fun reads() = listOf(alice, bob).map { listOf(it.foodReads, it.airReads, it.maximumAirReads) }
            fun updates() = decoded("Bob").filter { it is SidebarPacket || it is PlayerListPacket.HeaderFooter }
            advanceTo(5)
            val initial = reads()
            val delivered = updates()
            alice.foodLevel = 16
            alice.remainingAir = 240
            advanceTo(45)
            assertEquals(initial.map { (food, air, maximum) -> listOf(food + 2, air + 2, maximum) }, reads())
            assertEquals(delivered, updates())
            assertEquals(listOf("16 food", "240 ticks"), client("Alice").sidebar!!.rows.map { it.text })
            assertEquals("80% 12s", client("Alice").apply { playerListOpen = true }.playerList!!.header)
        }
    }

    @Test
    fun `XP shares one reading across displays and skips unchanged packets and unused inputs`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("title: XP\nrows: ['%{xp}/%{xp-required}', '%{xp-remaining} left']")
        folder.resolve("player-list.yml").writeText("header: '%{builtin:xp} %{xp-percentage}%'\nfooter: XP")
        scenario("1.20.4", folder) {
            val alice = join("Alice") as SimulatedPlayer
            val bob = join("Bob") as SimulatedPlayer
            fun reads() = listOf(alice, bob).map { listOf(it.progressReads, it.levelCostReads, it.totalExperienceReads) }
            advanceTo(5)
            val initial = reads()
            fun updates() = decoded("Bob").filter { it is SidebarPacket || it is PlayerListPacket.HeaderFooter }
            val delivered = updates()
            alice.level = 30
            alice.exp = 0.25f
            advanceTo(45)
            assertEquals(initial.map { (progress, cost, total) -> listOf(progress + 2, cost + 2, total) }, reads())
            assertEquals(delivered, updates())
            assertEquals(listOf("28/112", "84 left"), client("Alice").sidebar!!.rows.map { it.text })
            assertEquals("28 25%", client("Alice").apply { playerListOpen = true }.playerList!!.header)
            reload(
                mapOf(
                    "advanced.yml" to "usingConfig: true",
                    "scoreboard.yml" to "title: Stats\nrows: ['%{name}']",
                ),
            )
            advanceTo(50)
            val unused = reads()
            advanceTo(110)
            assertEquals(unused, reads())
        }
    }

    @Test
    fun `a direct level change keeps the accumulated XP counter independent`() {
        for (version in listOf("1.8", "1.20.4")) {
            scenario(version) {
                val alice = join("Alice")
                alice.totalExperience = 12345
                alice.level = 16
                alice.exp = 0.5f
                val show = "tm msg Alice %{level} %{xp}/%{xp-required} %{total-xp} %{builtin:total-xp|number}"
                command(show)
                advanceTo(2)
                assertEquals("16 21/42 12345 12,345", client("Alice").title)
                alice.level = 30
                command(show)
                advanceTo(4)
                assertEquals("30 56/112 12345 12,345", client("Alice").title)
            }
        }
    }

    @Test
    fun `XP follows each player through point gains level boundaries and a reset`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("player-list.yml").writeText(
            """
            header: '%{level} %{xp}/%{xp-required} %{xp-remaining} left %{xp-percentage}%'
            updateIntervalMilliseconds: 50
            """.trimIndent(),
        )
        for (version in listOf("1.8", "1.20.4")) {
            scenario(version, folder) {
                val alice = join("Alice")
                val bob = join("Bob")
                bob.level = 15
                bob.exp = 36f / 37
                fun header(name: String) = client(name).apply { playerListOpen = true }.playerList!!.header
                fun checkProgress(tick: Long, level: Int, progress: Float, expected: String) {
                    alice.level = level
                    alice.exp = progress
                    advanceTo(tick)
                    assertEquals(expected, header("Alice"))
                    assertEquals("15 36/37 1 left 97.3%", header("Bob"))
                }
                checkProgress(5, 30, 31f / 112, "30 31/112 81 left 27.68%")
                checkProgress(25, 30, 111f / 112, "30 111/112 1 left 99.11%")
                checkProgress(45, 31, 0f, "31 0/121 121 left 0%")
                checkProgress(65, 31, 1f / 121, "31 1/121 120 left 0.83%")
                checkProgress(85, 0, 0f, "0 0/7 7 left 0%")
            }
        }
    }

    @Test
    fun `XP distinguishes points earned and remaining from the full level cost`() {
        for (version in listOf("1.8", "1.20.4")) {
            scenario(version) {
                val alice = join("Alice")
                alice.level = 30
                alice.exp = 0.25f
                command("tm msg Alice Lv%{level} %{xp}/%{xp-required} %{xp-remaining} left %{xp-percentage}%")
                advanceTo(2)
                assertEquals("Lv30 28/112 84 left 25%", client("Alice").title)
            }
        }
    }

    @Test
    fun `health shorthand and the qualified provider round the same raw points`() {
        val trace = scenario("1.20.4") {
            join("Alice")
            updatePlayer("Alice", health = 15.75)
            command("tm msg Alice %{health:1} %{builtin:health|round:1} %{health}")
            advanceTo(2)
            assertEquals("15.8 15.8 15.75", client("Alice").title)
        }
        assertEquals(1, trace.operations.count { it.kind == HudOperation.Kind.PLAYER_SNAPSHOT })
    }

    @Test
    fun `numeric rounding handles negative ties and keeps requested fixed decimals`() {
        val responses = IntegrationResponses(balances = mapOf("Alice" to -15.75))
        scenario("1.20.4", integrations = responses) {
            join("Alice")
            command(
                "tm msg Alice %{balance|round:1} %{balance|floor} %{balance|ceil}<nl>" +
                    "%{balance|fixed:3} %{balance|fixed:0} %{balance|fixed:12}",
            )
            advanceTo(2)
            assertEquals("-15.8 -16 -15", client("Alice").title)
            assertEquals("-15.750 -16 -15.750000000000", client("Alice").subtitle)
        }
    }

    @Test
    fun `numeric padding counts only integer digits and percent appends a literal sign`() {
        val responses = IntegrationResponses(balances = mapOf("Alice" to -123456.75))
        scenario("1.20.4", integrations = responses) {
            join("Alice")
            updatePlayer("Alice", health = 15.75)
            command(
                "tm msg Alice %{health|pad:5} %{balance|pad:5} %{balance|fixed:3|pad:7}<nl>" +
                    "%{health-percentage} %{health-percentage|round:1|percent} %{health-percentage|fixed:3|percent}",
            )
            advanceTo(2)
            assertEquals("00015.75 -123456.75 -0123456.750", client("Alice").title)
            assertEquals("78.75 78.8% 78.750%", client("Alice").subtitle)
        }
    }

    @Test
    fun `numeric grouping and compact amounts use English separators on a German host`() {
        val responses = IntegrationResponses(balances = mapOf("Alice" to 1230000.0, "Bob" to -1234.565))
        val locale = Locale.getDefault(Locale.Category.FORMAT)
        try {
            Locale.setDefault(Locale.Category.FORMAT, Locale.GERMANY)
            scenario("1.20.4", integrations = responses) {
                for (player in listOf("Alice", "Bob")) {
                    join(player)
                    command("tm msg $player %{balance|number} %{balance|compact}<nl>%{balance|fixed:4|number}")
                }
                advanceTo(2)
                assertEquals("1,230,000 1.23M", client("Alice").title)
                assertEquals("-1,234.57 -1.23K", client("Bob").title)
                assertEquals("-1,234.5650", client("Bob").subtitle)
            }
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, locale)
        }
    }

    @Test
    fun `numeric arithmetic works left to right with raw inputs until an explicit rounding step`() {
        val responses = IntegrationResponses(balances = mapOf("Alice" to 1234.565))
        scenario("1.20.4", integrations = responses) {
            join("Alice")
            updatePlayer("Alice", health = 15.75)
            command(
                "tm msg Alice %{balance|subtract:0.065|multiply:1000|add:67|number} " +
                    "%{health|divide:20|multiply:100|percent} %{tps:1|divide:3}<nl>" +
                    "%{online|divide:3|fixed:12} %{health|round:1|multiply:5} %{tps:1}",
            )
            advanceTo(2)
            assertEquals("1,234,567 78.75% 6.67", client("Alice").title)
            assertEquals("0.333333333333 79 §a20.0", client("Alice").subtitle)
        }
    }

    @Test
    fun `numeric bounds include both endpoints and preserve intermediate values`() {
        scenario("1.20.4") {
            join("Alice")
            updatePlayer("Alice", health = 15.75)
            command(
                "tm msg Alice %{health|multiply:2|clamp:0:100|round:1} %{health|min:10} %{health|max:25}<nl>" +
                    "%{health|clamp:20:30} %{health|clamp:1:10} %{health|clamp:-1.5:-1.5}",
            )
            advanceTo(2)
            assertEquals("31.5 10 25", client("Alice").title)
            assertEquals("20 10 -1.5", client("Alice").subtitle)
        }
    }

    @Test
    fun `numeric errors in a command use the explicit default or restore the original display`() {
        scenario("1.20.4") {
            join("Alice")
            command(
                "tm msg Alice %{tps:1|add:2|divide:0} %{online|divide:0|default:N/A}<nl>" +
                    "%{online|clamp:5:1|default:Invalid} %{online|add:1}",
            )
            advanceTo(2)
            assertEquals("§a20.0 N/A", client("Alice").title)
            assertEquals("Invalid 2", client("Alice").subtitle)
        }
    }

    @Test
    fun `plain text does not expand exponent notation from player names`() {
        scenario("1.20.4") {
            join("1e12")
            command("tm msg 1e12 %{name|round:0|default:N/A}")
            advanceTo(2)
            assertEquals("N/A", client("1e12").title)
        }
    }

    @Test
    fun `a busy Player list refreshes separate pipelines from each changed raw balance`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("placeholder.yml").writeText("locale: de-DE\nformats: {price: {pattern: '#,##0.000', suffix: ' EUR'}}")
        folder.resolve("player-list.yml").writeText(
            """
            header: '%{balance} %{balance|round:1} %{balance|round:2|number} %{balance|format:price}'
            footer: '%{balance|round:12} %{balance|multiply:-2|divide:100|fixed:3|percent} %{balance|compact}'
            updateIntervalMilliseconds: 50
            """.trimIndent(),
        )
        val names = (1..12).map { "Player$it" }
        val initial = IntegrationResponses(balances = names.associateWith { 0.0 })
        scenario("1.20.4", folder, integrations = initial) {
            for (name in names) join(name)
            advanceTo(5)
            integrations(IntegrationResponses(balances = names.associateWith { -1234.565 }))
            advanceTo(105)
            for (name in names) {
                val list = client(name).apply { playerListOpen = true }.playerList!!
                assertEquals("-1.234,57 -1234.6 -1,234.57 -1.234,565 EUR", list.header)
                assertEquals("-1234.565 24.691% -1.23K", list.footer)
            }
        }
    }

    @Test
    fun `a default also applies after a replacement empties the value`() {
        scenario("1.20.4") {
            join("Alice")
            command("tm msg Alice %{name|replace:Alice:|default:Guest} %{ping|default:Unknown}")
            advanceTo(2)
            assertEquals("Guest 0", client("Alice").title)
        }
    }

    @Test
    fun `invalid command syntax does not cancel other values`() {
        scenario("1.20.4") {
            join("Alice")
            command("tm msg Alice %{name|round:13} %{online|round:0}")
            advanceTo(2)
            assertEquals("Alice 1", client("Alice").title)
        }
    }

    @Test
    fun `legacy gradient text keeps literal pipes even when they resemble operations`() {
        scenario("1.20.4") {
            join("Alice")
            command("""tm msg Alice %{gradient:[#ff0000,#00ff00]A|B|upper}<nl>%{gradient:[#ff0000,#00ff00]A\|B}""")
            advanceTo(2)
            val client = client("Alice")
            assertEquals("A|B|upper", client.richTitle!!.runs().joinToString("") { it.text })
            assertEquals("A|B", client.richSubtitle!!.runs().joinToString("") { it.text })
        }
    }

    @Test
    fun `a pipeline retains literal separators and spaces between steps`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("placeholder.yml").writeText("aliases: {region: 'dark_forest', guest: ''}")
        folder.resolve("welcome-title.yml").writeText(
            """
            title: '%{region|replace:_: |upper}'
            subtitle: '%{guest|default:a\|b\:c\}d}'
            delayMilliseconds: 0
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            advanceTo(2)
            assertEquals("DARK FOREST", client("Alice").title)
            assertEquals("a|b:c}d", client("Alice").subtitle)
        }
    }

    @Test
    fun `a default allows an enabled title to use unavailable integrations`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("welcome-title.yml").writeText(
            """
            title: '%{balance|default:Unknown} %{group-name|default:Guest}'
            subtitle: '%{server|default:Local} %{bungeecord-online|default:Offline}'
            delayMilliseconds: 0
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            advanceTo(2)
            assertEquals("Unknown Guest", client("Alice").title)
            assertEquals("Local Offline", client("Alice").subtitle)
        }
    }

    @Test
    fun `a failed transformation preserves the original value or uses an explicit default`() {
        scenario("1.20.4") {
            val alice = join("Alice").apply { isOp = true }
            repeat(3) {
                command("tm msg Alice %{name|round:1} %{name|number|default:N/A}<nl>%{online|round:0}")
                advanceTo(environment().tick + 2)
                assertEquals("Alice N/A", client("Alice").title)
                assertEquals("1", client("Alice").subtitle)
            }
            command("tm diagnostics", alice)
            advanceTo(8)
            val reports = generateSequence { alice.nextMessage() }.joinToString()
            assertEquals(1, Regex("name.*?round").findAll(reports).count(), reports)
        }
    }

    @Test
    fun `a configured title groups a proxy server count after lookup`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingBungeeCord: true\ntextFormat: minimessage")
        folder.resolve("welcome-title.yml").writeText(
            """
            title: '%{online:lobby|number} / %{online:missing|number}'
            delayMilliseconds: 100
            """.trimIndent(),
        )
        scenario("1.20.4", folder, integrations = IntegrationResponses(lobbyCount = 1234)) {
            join("Alice", returning = true)
            advanceTo(5)
            assertEquals("1,234 / unavailable", client("Alice").title)
        }
    }

    @Test
    fun `round uses the raw balance and TPS window alongside their original displays`() {
        val responses = IntegrationResponses(balances = mapOf("Alice" to 1234.565))
        scenario("1.20.4", integrations = responses) {
            join("Alice")
            command("tm msg Alice %{balance|round:2} %{money|round:3}<nl>%{tps:1|round:2} %{tps:1}")
            advanceTo(2)
            assertEquals("1234.57 1234.565", client("Alice").title)
            assertEquals("20 §a20.0", client("Alice").subtitle)
        }
    }

    @Test
    fun `precision applies to raw points and decimal percentage ties round up`() {
        scenario("1.20.4") {
            val alice = join("Alice")
            alice.health = 4.1
            command("tm msg Alice %{health:1} %{builtin:health|round:1} %{health-percentage:0}%")
            advanceTo(2)
            assertEquals("4.1 4.1 21%", client("Alice").title)
            alice.health = 15.375
            command("tm msg Alice %{hearts} %{builtin:hearts|round:4} %{health-percentage:3}%")
            advanceTo(4)
            assertEquals("7.69 7.6875 76.875%", client("Alice").title)
        }
    }

    @Test
    fun `only referenced health inputs are read once per player per refresh`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText(
            "title: Stats\nrows: ['%{health}/%{max-health}', '%{hearts}/%{max-hearts}', '%{health-percentage}%']",
        )
        folder.resolve("player-list.yml").writeText("header: '%{builtin:health} %{max-hearts}'")
        scenario("1.20.4", folder) {
            val players = listOf(join("Alice"), join("Bob")).filterIsInstance<SimulatedPlayer>()
            assertEquals(2, players.size)
            fun counts() = players.map { listOf(it.healthReads, it.maximumHealthReads, it.absorptionReads) }
            advanceTo(5)
            val initial = counts()
            advanceTo(45)
            assertEquals(initial.map { (points, max, extra) -> listOf(points + 2, max + 2, extra) }, counts())
            reload(
                mapOf(
                    "advanced.yml" to "usingConfig: true",
                    "scoreboard.yml" to "title: Stats\nrows: ['%{name}']",
                ),
            )
            advanceTo(50)
            val unused = counts()
            advanceTo(110)
            assertEquals(unused, counts())
        }
    }

    @Test
    fun `servers without Bukkit absorption report and use their living entity getter`() {
        for (version in listOf("1.8", "1.8.3", "1.8.8", "1.9", "1.9.4", "1.10.2", "1.11.2", "1.12.2", "1.13", "1.13.2")) {
            scenario(version) {
                val alice = join("Alice")
                alice.absorptionAmount = 4.5
                command("tm msg Alice %{health} +%{absorption}")
                advanceTo(2)
                assertEquals("20 +4.5", client("Alice").title)
                assertContains(hudWarning.orEmpty(), "absorption")
                alice.absorptionAmount = 1.25
                command("tm msg Alice %{builtin:absorption}")
                advanceTo(4)
                assertEquals("1.25", client("Alice").title)
            }
        }
    }

    @Test
    fun `absorption is independent of points and hearts on Bukkit`() {
        for (version in listOf("1.14.4", "1.20.4")) {
            scenario(version) {
                val alice = join("Alice")
                alice.absorptionAmount = 3.75
                val show = "tm msg Alice %{health} %{hearts} %{health-percentage}% +%{absorption}"
                command(show)
                advanceTo(2)
                assertEquals("20 10 100% +3.75", client("Alice").title)
                alice.absorptionAmount = 0.0
                command(show)
                advanceTo(4)
                assertEquals("20 10 100% +0", client("Alice").title)
                assertEquals(null, hudWarning)
            }
        }
    }

    @Test
    fun `health percentage uses effective maximum without scaling and stays bounded`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: false")
        scenario("1.20.4", folder) {
            val alice = join("Alice")
            val max = alice.getAttribute(Attribute.MAX_HEALTH)!!
            val bonus = AttributeModifier(NamespacedKey.minecraft("bonus"), 12.0, AttributeModifier.Operation.ADD_NUMBER)
            max.addModifier(bonus)
            alice.healthScale = 10.0
            alice.health = 24.5
            fun checkPercentage(tick: Long, expected: String) {
                command("tm msg Alice %{health}/%{max-health} %{health-percentage}%")
                advanceTo(tick)
                assertEquals(expected, client("Alice").title)
            }
            checkPercentage(2, "24.5/32 76.56%")
            max.removeModifier(bonus)
            checkPercentage(4, "24.5/20 100%")
            max.baseValue = 0.0
            checkPercentage(6, "24.5/0 0%")
        }
    }

    @Test
    fun `points and hearts follow each player through damage and healing`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText(
            "title: Stats\nrows: ['%{health}/%{max-health}', '%{hearts}/%{max-hearts}']",
        )
        scenario("1.20.4", folder) {
            val alice = join("Alice")
            alice.maxHealth = 32.5
            alice.health = 24.75
            join("Bob")
            fun lines(name: String) = client(name).sidebar!!.rows.map { it.text }
            advanceTo(5)
            assertEquals(listOf("24.75/32.5", "12.38/16.25"), lines("Alice"))
            assertEquals(listOf("20/20", "10/10"), lines("Bob"))
            alice.health = 5.25
            advanceTo(30)
            assertEquals(listOf("5.25/32.5", "2.63/16.25"), lines("Alice"))
            alice.health = 32.5
            advanceTo(55)
            assertEquals(listOf("32.5/32.5", "16.25/16.25"), lines("Alice"))
            assertEquals(listOf("20/20", "10/10"), lines("Bob"))
        }
    }

    @Test
    fun `a failed reload preserves both the alias and the live built-in`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: false")
        folder.resolve("placeholder.yml").writeText("aliases: {Health: Vitality}")
        scenario("1.20.4", folder) {
            join("Alice")
            val failure = assertFailsWith<ConfigurationException> {
                reload(
                    mapOf(
                        "placeholder.yml" to "aliases: {Health: Changed, NaMe: Hero}",
                        "advanced.yml" to "usingConfig: false",
                    ),
                )
            }
            assertContains(failure.message.orEmpty(), "NaMe")
            val unknown = assertFailsWith<ConfigurationException> {
                reload(
                    mapOf(
                        "placeholder.yml" to "aliases: {Health: Changed}",
                        "player-list.yml" to "header: '%{builtin:heath}'",
                        "advanced.yml" to "usingConfig: true",
                    ),
                )
            }
            assertContains(unknown.message.orEmpty(), "builtin:heath")
            updatePlayer("Alice", health = 11.5)
            command("tm msg Alice %{health} %{builtin:health}")
            advanceTo(2)
            assertEquals("Vitality 11.5", client("Alice").title)
        }
    }

    @Test
    fun `health without a collision refreshes a Sidebar only when the text changes`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true\ntextFormat: minimessage")
        folder.resolve("scoreboard.yml").writeText("title: Stats\nrows: ['%{HEALTH} / %{builtin:health}']")
        for (version in listOf("1.8.8", "1.20.4")) {
            scenario(version, folder) {
                join("Alice")
                advanceTo(5)
                assertEquals("20 / 20", client("Alice").sidebar!!.rows.single().text)
                val initial = decoded("Alice").filterIsInstance<SidebarPacket>()
                advanceTo(45)
                assertEquals(initial, decoded("Alice").filterIsInstance<SidebarPacket>())
                updatePlayer("Alice", health = 15.375)
                advanceTo(70)
                assertEquals("15.38 / 15.38", client("Alice").sidebar!!.rows.single().text)
            }
        }
    }

    @Test
    fun `computed aliases share refreshed requests and respect the display default`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("placeholder.yml").writeText("aliases: {rank: '%{papi:hud_rank|title}', label: '%{rank}'}")
        folder.resolve("player-list.yml").writeText(
            """
            header: '%{label|default:Guest}'
            footer: '%{rank|upper|default:N/A}'
            """.trimIndent(),
        )
        val initial = IntegrationResponses(ranks = mapOf("Bob" to "guide"))
        scenario("1.20.4", folder, integrations = initial) {
            join("Alice")
            join("Bob")
            advanceTo(5)
            fun list(name: String) = client(name).apply { playerListOpen = true }.playerList!!
            assertEquals("Guest", list("Alice").header)
            assertEquals("N/A", list("Alice").footer)
            val before = placeholderRequests
            val bob = decoded("Bob").filterIsInstance<PlayerListPacket.HeaderFooter>()
            at(9, initial.copy(ranks = initial.ranks + ("Alice" to "builder")))
            advanceTo(45)
            assertEquals(4, placeholderRequests - before)
            assertEquals(bob, decoded("Bob").filterIsInstance<PlayerListPacket.HeaderFooter>())
            assertEquals("Builder", list("Alice").header)
            assertEquals("BUILDER", list("Alice").footer)
            assertEquals(null, hudWarning)
        }
    }

    @Test
    fun `computed aliases keep the underlying number through nested arithmetic`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: false")
        folder.resolve("placeholder.yml").writeText(
            """
            aliases:
              funds: '%{balance}'
              share: '%{funds|divide:2}'
            """.trimIndent(),
        )
        scenario("1.20.4", folder, integrations = IntegrationResponses(balances = mapOf("Alice" to 1234.567))) {
            join("Alice")
            command("tm msg Alice %{share|fixed:4} %{funds|fixed:3}")
            advanceTo(2)
            assertEquals("617.2835 1234.567", client("Alice").title)
        }
    }

    @Test
    fun `computed aliases survive rejected cycles and keep external text literal after repair`(@TempDir folder: File) {
        fun files(rank: String) = mapOf(
            "advanced.yml" to "usingConfig: true",
            "placeholder.yml" to "aliases: {badge: '[%{rank}]', rank: '$rank'}",
            "player-list.yml" to "header: '%{badge|trim} %hud_balance%'",
        )
        val external = "%hud_balance% %{name} <red>G</red>|upper"
        val responses = IntegrationResponses(mapOf("Alice" to 10.0), mapOf("Alice" to external))
        files("%{name}").forEach { (name, value) -> folder.resolve(name).writeText(value) }
        scenario("1.20.4", folder, integrations = responses) {
            join("Alice")
            advanceTo(5)
            fun header() = client("Alice").apply { playerListOpen = true }.playerList!!.header
            assertEquals("[Alice] 10.0", header())
            val failure = assertFailsWith<ConfigurationException> { reload(files("%{badge}")) }
            assertContains(failure.message.orEmpty(), "badge -> rank -> badge")
            advanceTo(25)
            assertEquals("[Alice] 10.0", header())
            reload(files("%{papi:hud_rank|trim}"))
            advanceTo(50)
            assertEquals("[$external] 10.0", header())
        }
    }

    @Test
    fun `computed aliases share expressions across recipients while keeping each player's values`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("placeholder.yml").writeText(
            """
            aliases:
              status: '%{Health} %{reading} %{unit}'
              HeAlTh: Vitality
              reading: '%{builtin:health|fixed:2}'
              unit: points
              badge: '%{papi:hud_rank|replace:_: |title}'
            """.trimIndent(),
        )
        folder.resolve("player-list.yml").writeText("header: '%{status}'\nfooter: '%{badge|upper}'")
        val responses = IntegrationResponses(ranks = mapOf("Alice" to "guide", "Bob" to "senior_builder"))
        scenario("1.20.4", folder, integrations = responses) {
            join("Alice")
            join("Bob")
            updatePlayer("Alice", health = 8.5)
            advanceTo(5)
            fun list(name: String) = client(name).apply { playerListOpen = true }.playerList!!
            assertEquals("Vitality 8.50 points", list("Alice").header)
            assertEquals("GUIDE", list("Alice").footer)
            assertEquals("Vitality 20.00 points", list("Bob").header)
            assertEquals("SENIOR BUILDER", list("Bob").footer)
        }
    }

    @Test
    fun `a mixed case alias wins while explicit health follows each recipient`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("advanced.yml").writeText("usingConfig: false\nusingBungeeCord: true")
            folder.resolve("placeholder.yml").writeText("aliases:\n  HeAlTh: Vitality\n  unit: points")
            scenario("1.20.4", folder, integrations = IntegrationResponses(lobbyCount = 37)) {
                join("Alice")
                join("Bob")
                updatePlayer("Alice", health = 8.5)
                for (player in listOf("Alice", "Bob")) {
                    command("tm msg $player %{HEALTH} %{BuIlTiN:hEaLtH} %{Unit}<nl>%{online:lobby}")
                }
                advanceTo(2)
                assertEquals("Vitality 8.5 points", client("Alice").title)
                assertEquals("Vitality 20 points", client("Bob").title)
                assertEquals("37", client("Alice").subtitle)
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `a response change affects subsequent messages and repeats byte for byte`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("advanced.yml").writeText("usingConfig: false\nusingBungeeCord: true")
            val initial = IntegrationResponses(mapOf("Alice" to 10.0), mapOf("Alice" to "Guest"), 21)
            fun run() = scenario("1.20.4", folder, integrations = initial) {
                join("Alice")
                val line = "tm msg Alice %hud_rank% %{balance}<nl>%{online:lobby}"
                command(line)
                advanceTo(2)
                assertEquals("Guest 10", client("Alice").title)
                assertEquals("21", client("Alice").subtitle)
                at(199, IntegrationResponses(mapOf("Alice" to 20.0), mapOf("Alice" to "Guide"), 14))
                advanceTo(201)
                command(line)
                advanceTo(203)
                assertEquals("Guide 20", client("Alice").title)
                assertEquals("14", client("Alice").subtitle)
            }
            run().assertMatches(run())
            scenario("1.20.4", folder) {
                join("Alice")
                command("tm msg Alice %hud_rank% %{balance}<nl>%{online:lobby}")
                advanceTo(1)
                assertEquals("%hud_rank% no-econ", client("Alice").title)
                assertEquals("unavailable", client("Alice").subtitle)
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `BungeeCord distinguishes a delayed zero from an unanswered request`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: false\nusingBungeeCord: true")
        scenario("1.20.4", folder, integrations = IntegrationResponses(lobbyCount = null)) {
            join("Alice")
            val message = "tm msg Alice %{online} %{online:lobby|default:?} %{bungeecord-online|default:?}<nl>%{server|default:Unknown}"
            command(message)
            advanceTo(2)
            assertEquals("1 ? ?", client("Alice").title)
            assertEquals("Unknown", client("Alice").subtitle)
            assertContains(commandWithFeedback("tm diagnostics", null).message.orEmpty(), "BungeeCord=waiting")

            at(9, IntegrationResponses(lobbyCount = 0))
            command(message)
            advanceTo(10)
            assertEquals("1 0 0", client("Alice").title)
            assertEquals("lobby", client("Alice").subtitle)
            assertContains(commandWithFeedback("tm diagnostics", null).message.orEmpty(), "BungeeCord=active (online=0)")
        }
    }

    @Test
    fun `BungeeCord needs a count reply even for the current server`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: false\nusingBungeeCord: true")
        scenario("1.20.4", folder) {
            val alice = join("Alice")
            val proxy = simulation.integrations
            proxy.reply(alice, "GetServer", 0)
            proxy.reply(alice, "GetServers", 0)
            proxy.reply(alice, "PlayerCount", -1)
            val message = "tm msg Alice %{online:lobby|default:?} %{bungeecord-online|default:?} %{server}"
            command(message)
            advanceTo(2)
            assertEquals("? ? lobby", client("Alice").title)
            assertContains(commandWithFeedback("tm diagnostics", null).message.orEmpty(), "BungeeCord=partial")
            proxy.reply(alice, "PlayerCount", 3)
            proxy.reply(alice, "PlayerCount", 99)
            command(message)
            advanceTo(4)
            assertEquals("3 3 lobby", client("Alice").title)
            assertEquals(3, proxyRequests)
        }
    }

    @Test
    fun `BungeeCord polls once per server and discards results across reloads and connections`(@TempDir folder: File) {
        fun settings(enabled: Boolean) = "usingConfig: false\nusingBungeeCord: $enabled"
        folder.resolve("advanced.yml").writeText(settings(false))
        scenario("1.20.4", folder, integrations = IntegrationResponses(lobbyCount = 37)) {
            fun checkMessage(expected: String) {
                command("tm msg Alice %{online} %{online:lobby|default:?} %{bungeecord-online|default:?} %{server|default:?}")
                advanceTo(environment().tick + 2)
                assertEquals(expected, client("Alice").title)
            }
            join("Alice")
            join("Bob")
            checkMessage("2 2 ? ?")
            assertEquals(0, proxyRequests)
            reload(mapOf("advanced.yml" to settings(true)))
            checkMessage("2 37 37 lobby")
            assertEquals(3, proxyRequests)
            integrations(IntegrationResponses(lobbyCount = null))
            reload(mapOf("advanced.yml" to settings(false)))
            checkMessage("2 2 ? ?")
            reload(mapOf("advanced.yml" to settings(true)))
            simulation.integrations.reply(player("Alice"), "PlayerCount", 37)
            checkMessage("2 ? ? ?")
            assertEquals(5, proxyRequests)
            integrations(IntegrationResponses(lobbyCount = 4))
            checkMessage("2 4 4 lobby")
            disconnect("Bob")
            disconnect("Alice")
            advanceTo(500)
            val idleTasks = pendingPluginTasks()
            assertEquals(6, proxyRequests)
            assertContains(commandWithFeedback("tm diagnostics", null).message.orEmpty(), "BungeeCord=idle")
            integrations(IntegrationResponses(lobbyCount = null))
            join("Alice")
            checkMessage("1 ? ? ?")
            assertEquals(8, proxyRequests)
            assertEquals(idleTasks + 1, pendingPluginTasks())
        }
    }

    @Test
    fun `BungeeCord expires counts after a missed poll and rejects late replies`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: false\nusingBungeeCord: true")
        scenario("1.20.4", folder, integrations = IntegrationResponses(lobbyCount = 12)) {
            val alice = join("Alice")
            val message = "tm msg Alice %{online:lobby|default:?} %{bungeecord-online|default:?} %{server|default:?}"
            integrations(IntegrationResponses(lobbyCount = null))
            advanceTo(201)
            command(message)
            advanceTo(203)
            assertEquals("12 12 lobby", client("Alice").title)
            assertEquals(5, proxyRequests)
            advanceTo(401)
            command(message)
            advanceTo(403)
            assertEquals("? ? ?", client("Alice").title)
            assertEquals(7, proxyRequests)
            assertContains(commandWithFeedback("tm diagnostics", null).message.orEmpty(), "BungeeCord=stale")
            disconnect("Alice")
            join("Alice")
            val replacement = player("Alice")
            simulation.integrations.reply(replacement, "GetServer", 0)
            simulation.integrations.reply(replacement, "GetServers", 0)
            simulation.integrations.reply(alice, "PlayerCount", 88)
            simulation.integrations.reply(replacement, "PlayerCount", 0)
            command(message)
            advanceTo(406)
            assertEquals("0 0 lobby", client("Alice").title)
        }
    }

    @Test
    fun `BungeeCord supplies a network count without inventing counts for missing servers`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("advanced.yml").writeText("usingConfig: false\nusingBungeeCord: true")
            scenario("1.20.4", folder, integrations = IntegrationResponses(lobbyCount = 37)) {
                join("Alice")
                join("Bob")
                advanceTo(2)
                for (name in listOf("Alice", "Bob")) {
                    command("tm msg $name %{online:lobby} %{online:missing|default:?} %{online:lobby,missing|default:?}<nl>%{bungeecord-online}")
                }
                advanceTo(3)
                for (name in listOf("Alice", "Bob")) {
                    assertEquals(TitlePacket.Title("37 ? ?"), decoded(name).filterIsInstance<TitlePacket.Title>().single())
                    assertEquals("37 ? ?", client(name).title)
                    assertEquals("37", client(name).subtitle)
                }
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `PlaceholderAPI transforms each recipient's balance and rank`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("player-list.yml").writeText(
            """
            header: '%{papi:hud_balance|compact} / %{papi:hud_balance|round:2}'
            footer: '%hud_rank% / %{papi:hud_rank|replace:_: |title}'
            """.trimIndent(),
        )
        val responses = IntegrationResponses(
            balances = mapOf("Alice" to 1230000.0, "Bob" to 12.345),
            ranks = mapOf("Alice" to "guide", "Bob" to "senior_builder"),
        )
        scenario("1.20.4", folder, integrations = responses) {
            join("Alice")
            join("Bob")
            advanceTo(5)
            fun list(name: String) = client(name).apply { playerListOpen = true }.playerList!!
            assertEquals("1.23M / 1230000", list("Alice").header)
            assertEquals("guide / Guide", list("Alice").footer)
            assertEquals("12.35 / 12.35", list("Bob").header)
            assertEquals("senior_builder / Senior Builder", list("Bob").footer)
        }
    }

    @Test
    fun `PlaceholderAPI uses defaults for absent integrations or unresolved requests`() {
        val installed = IntegrationResponses(ranks = mapOf("Bob" to "guide"))
        for (providers in listOf(IntegrationResponses(), installed)) {
            scenario("1.20.4", integrations = providers) {
                join("Alice")
                command("tm msg Alice %{papi:hud_rank|upper|default:N/A} %{papi:missing_rank|default:N/A}<nl>%hud_rank% %{name}")
                advanceTo(2)
                assertEquals("N/A N/A", client("Alice").title)
                assertEquals("%hud_rank% Alice", client("Alice").subtitle)
                assertEquals(null, hudWarning)
            }
        }
    }

    @Test
    fun `PlaceholderAPI results remain data even alongside ordinary requests`(@TempDir folder: File) {
        val rank = "&c%hud_balance% %{name} <red>G</red>|upper"
        val responses = IntegrationResponses(mapOf("Alice" to 10.0), mapOf("Alice" to rank))
        folder.resolve("player-list.yml").writeText(
            """
            header: '%{papi:hud_rank|trim} %hud_balance%'
            footer: '%hud_rank% %{papi:hud_balance|fixed:2}'
            """.trimIndent(),
        )
        for (format in listOf("legacy", "minimessage", "mixed")) {
            folder.resolve("advanced.yml").writeText("usingConfig: true\ntextFormat: $format")
            scenario("1.20.4", folder, integrations = responses) {
                join("Alice")
                advanceTo(5)
                val list = client("Alice").apply { playerListOpen = true }.playerList!!
                assertEquals("$rank 10.0", list.header, format)
                assertEquals("$rank 10.00", list.footer, format)
            }
        }
    }

    @Test
    fun `legacy alias requests resolve before authored transformations without evaluating the result`(@TempDir folder: File) {
        val rank = "&aAce|lower %hud_balance% %{name} <red>"
        val responses = IntegrationResponses(mapOf("Alice" to 10.0), mapOf("Alice" to rank))
        folder.resolve("placeholder.yml").writeText(
            """
            aliases:
              rank: '%hud_rank%'
              badge: '[%hud_rank%] %{name}'
              missing: '%hud_missing%'
            """.trimIndent(),
        )
        folder.resolve("player-list.yml").writeText("header: '%{badge}'\nfooter: '%{rank|replace:&a:ok|upper} %{missing|default:Guest}'")
        for (format in listOf("legacy", "minimessage", "mixed")) {
            folder.resolve("advanced.yml").writeText("usingConfig: true\ntextFormat: $format")
            scenario("1.20.4", folder, integrations = responses) {
                join("Alice")
                advanceTo(5)
                val list = client("Alice").apply { playerListOpen = true }.playerList!!
                assertEquals("[$rank] Alice", list.header, format)
                assertEquals("OKACE|LOWER %HUD_BALANCE% %{NAME} <RED> Guest", list.footer, format)
                assertEquals(2, placeholderRequests, format)
            }
        }
    }

    @Test
    fun `a value cannot complete a request across expression boundaries`() {
        val responses = IntegrationResponses(ranks = mapOf("Alice" to "Guide"))
        scenario("1.20.4", integrations = responses) {
            val alice = join("Alice")
            updatePlayer("Alice", displayName = "rank")
            api.playerLists.show(alice, "%hud_%{nick}%", "%hud_%{stripped-nick}%")
            advanceTo(5)
            val list = client("Alice").apply { playerListOpen = true }.playerList!!
            assertEquals("%hud_rank%", list.header)
            assertEquals("%hud_rank%", list.footer)
            assertEquals(0, placeholderRequests)
        }
    }

    @Test
    fun `transient API messages keep a provider value literal even beside a colour delimiter`() {
        val rank = "ace &c %hud_balance% %{name} \uFDD0\uFDD1"
        val responses = IntegrationResponses(mapOf("Alice" to 10.0), mapOf("Alice" to rank))
        scenario("1.20.4", integrations = responses) {
            api.titles.show(join("Alice"), "&%hud_rank%", "%{papi:hud_rank|trim}")
            advanceTo(2)
            assertEquals("&$rank", client("Alice").title)
            assertEquals(rank, client("Alice").subtitle)
        }
    }

    @Test
    fun `PlaceholderAPI recovers original data and limits diagnostics by request and step`() {
        val responses = IntegrationResponses(ranks = mapOf("Alice" to "guide"))
        scenario("1.20.4", integrations = responses) {
            join("Alice")
            repeat(3) {
                command("tm msg Alice %{papi:hud_rank|upper|round:2} %{papi:hud_rank|round:2|default:N/A}<nl>%{papi:hud_missing} %{name}")
                advanceTo(environment().tick + 2)
                assertEquals("guide N/A", client("Alice").title)
                assertEquals("%hud_missing% Alice", client("Alice").subtitle)
            }
            val warnings = hudWarning.orEmpty()
            assertEquals(1, Regex("papi:hud_rank.*?round").findAll(warnings).count(), warnings)
            assertEquals(1, Regex("papi:hud_missing.*?lookup").findAll(warnings).count(), warnings)
        }
    }

    @Test
    fun `PlaceholderAPI literal percent signs occupy one visible character in gradients`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true\ntextFormat: minimessage")
        folder.resolve("player-list.yml").writeText("header: '<gradient:red:blue>%{papi:hud_rank}</gradient>'")
        scenario("1.20.4", folder, integrations = IntegrationResponses(ranks = mapOf("Alice" to "A%"))) {
            join("Alice")
            advanceTo(5)
            assertEquals("§cA§9%", client("Alice").apply { playerListOpen = true }.playerList!!.header)
        }
    }

    @Test
    fun `PlaceholderAPI shares each explicit lookup for the refresh and updates changed values`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true\ntextFormat: legacy")
        folder.resolve("player-list.yml").writeText(
            """
            header: '%{papi:hud_rank|upper} / %{papi:hud_rank|title}'
            footer: '%{papi:hud_rank|lower}'
            """.trimIndent(),
        )
        val initial = IntegrationResponses(ranks = mapOf("Alice" to "guide", "Bob" to "builder"))
        scenario("1.20.4", folder, integrations = initial) {
            join("Alice")
            join("Bob")
            advanceTo(5)
            val before = placeholderRequests
            val bob = decoded("Bob").filterIsInstance<PlayerListPacket.HeaderFooter>()
            at(9, initial.copy(ranks = initial.ranks + ("Alice" to "admin")))
            advanceTo(45)
            assertEquals(4, placeholderRequests - before)
            assertEquals(bob, decoded("Bob").filterIsInstance<PlayerListPacket.HeaderFooter>())
            val list = client("Alice").apply { playerListOpen = true }.playerList!!
            assertEquals("ADMIN / Admin", list.header)
            assertEquals("admin", list.footer)
        }
    }

    @Test
    fun `PlaceholderAPI access leaves a preexisting papi alias available`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: false")
        folder.resolve("placeholder.yml").writeText("aliases: {PaPi: Welcome}")
        scenario("1.20.4", folder, integrations = IntegrationResponses(ranks = mapOf("Alice" to "guide"))) {
            join("Alice")
            command("tm msg Alice %{papi} %{PAPI|upper} %{papi:hud_rank|title}")
            advanceTo(2)
            assertEquals("Welcome WELCOME Guide", client("Alice").title)
        }
    }

    @Test
    fun `PlaceholderAPI expands a rank for its owner and preserves unresolved requests`() {
        val responses = IntegrationResponses(ranks = mapOf("Alice" to "Guide", "Bob" to "Builder"))
        scenario("1.8.8", integrations = responses) {
            for ((player, rank) in listOf("Alice" to "Guide", "Bob" to "Builder", "Cal" to "%hud_rank%")) {
                join(player)
                command("tm msg $player %hud_rank%<nl>%hud_missing%")
                advanceTo(environment().tick + 1)
                assertEquals(TitlePacket.Title(rank), decoded(player).filterIsInstance<TitlePacket.Title>().single())
                assertEquals(rank, client(player).title)
                assertEquals("%hud_missing%", client(player).subtitle)
            }
        }
        scenario("1.8.8") {
            join("Alice")
            command("tm msg Alice %hud_rank%<nl>%{balance}")
            advanceTo(1)
            assertEquals("%hud_rank%", client("Alice").title)
            assertEquals("no-econ", client("Alice").subtitle)
        }
    }

    @Test
    fun `Vault balances use the plugin number format for each recipient`() {
        val responses = IntegrationResponses(balances = mapOf("Alice" to 1234.5, "Bob" to 75.0))
        scenario("1.20.4", integrations = responses) {
            join("Alice")
            join("Bob")
            command("tm msg Alice %{balance}")
            command("tm msg Bob %{balance}")
            advanceTo(2)
            assertEquals(TitlePacket.Title("1,234.5"), decoded("Alice").filterIsInstance<TitlePacket.Title>().last())
            assertEquals("1,234.5", client("Alice").title)
            assertEquals(TitlePacket.Title("75"), decoded("Bob").filterIsInstance<TitlePacket.Title>().last())
            assertEquals("75", client("Bob").title)
        }
    }
}
