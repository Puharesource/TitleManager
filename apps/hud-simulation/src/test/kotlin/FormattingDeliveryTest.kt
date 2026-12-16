package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.*
import dev.tarkan.titlemanager.time.Timing
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.*

class FormattingDeliveryTest {
    @Test
    fun `empty inline options and malformed gradients with empty bodies preserve only the text`() {
        scenario("1.20.4") {
            val alice = join("Alice")
            val conflict = "oklch,#000000,#ffffff,oklch long"
            api.sendActionbar(alice, "&a%{gradient:[]Go}%{gradient:[oklch(bad)]}%{gradient:[$conflict]}&r!")
            advanceTo(2)
            assertEquals("§aGo§r!", client("Alice").actionbar)
            val warning = assertNotNull(hudWarning)
            assertContains(warning, "Invalid gradient placeholder ''")
            assertContains(warning, "oklch(bad)")
            assertContains(warning, conflict)
        }
    }

    @Test
    fun `Spigot 1_16 does not count gradient codes against the team limit`() {
        for (version in listOf("1.16.1", "1.16.3", "1.16.5")) scenario(version) {
            val letters = "ABCDEFGHIJKLMNO"
            val gradient = "%{gradient:[#fe5555,#ffaa00,bold]$letters}"
            api.setSidebar(join("Alice"), "Gradient", listOf(gradient))
            advanceTo(2)
            val sidebar = assertNotNull(client("Alice").sidebar)
            val text = sidebar.rows.single().text
            val run = Regex("§x(?:§[0-9a-f]){6}§l")
            assertEquals(letters, run.replace(text, ""))
            assertEquals(letters.length, run.findAll(text).count())
            assertNull(hudWarning)
        }
    }

    @Test
    fun `a malformed color leaves the current style intact and warns once per distinct error across updates`() {
        scenario("1.20.4") {
            val alice = join("Alice")
            val broken = "&a&lA%{color:oklch(bad)}B%{colour:#xyz}C%{c:oklch(bad)}D&r!"
            api.showTitle(alice, broken, broken, Timing.createStatic(2500u))
            api.sendActionbar(alice, broken)
            api.setPlayerListHeaderAndFooter(alice, broken, broken)
            api.setSidebar(alice, broken, listOf(broken))
            advanceTo(2)
            val expected = "§a§lABCD§r!"
            val hud = client("Alice").apply { playerListOpen = true }
            assertEquals(expected, hud.title)
            assertEquals(expected, hud.subtitle)
            assertEquals(expected, hud.actionbar)
            assertEquals(expected, hud.playerList?.header)
            assertEquals(expected, hud.playerList?.footer)
            assertEquals(Sidebar(expected, listOf(SidebarRow(expected, 0))), hud.sidebar)
            api.sendActionbar(alice, "%{color:oklch(bad)}Next")
            advanceTo(4)
            assertEquals("Next", client("Alice").actionbar)
            val warnings = assertNotNull(hudWarning)
            for (value in listOf("oklch(bad)", "#xyz")) {
                assertEquals(1, Regex(Regex.escape(value)).findAll(warnings).count())
            }
        }
    }

    @Test
    fun `a malformed inline gradient keeps its body and style and later updates still arrive`() {
        scenario("1.20.4") {
            val alice = join("Alice")
            val broken = "[#ffffff,oklch(bad),bold]"
            api.sendActionbar(alice, "&a%{gradient:${broken}[One]}&r!")
            advanceTo(2)
            assertEquals("§a[One]§r!", client("Alice").actionbar)
            api.sendActionbar(alice, "%{gradient:${broken}Two}%{gradient:[#bad,magic]!}")
            advanceTo(4)
            assertEquals("Two!", client("Alice").actionbar)
            api.showTitle(
                alice,
                "%{gradient:[oklch(70% 100% 35),bold,#000000]Go}&r!",
                "%{gradient:[oklch(70% 100% 35),bold,oklch(0 0 0)]Go}&r!",
                Timing.createStatic(2500u)
            )
            advanceTo(6)
            val expected = "§x§f§f§6§7§4§1§lG§x§7§f§3§3§2§0§lo§r!"
            assertEquals(expected, decoded("Alice").filterIsInstance<TitlePacket.Title>().single().text)
            assertEquals(expected, client("Alice").subtitle)
            val warning = assertNotNull(hudWarning)
            assertEquals(1, Regex("oklch\\(bad\\)").findAll(warning).count())
            assertContains(warning, "#bad")
        }
    }

    @Test
    fun `conflicting inline selectors preserve surrounding styles and warn once across updates`() {
        scenario("1.20.4") {
            val alice = join("Alice")
            val conflict = "#ff0000,oklch,bold,#000000,OKLCH Long"
            api.sendActionbar(alice, "&a%{gradient:[$conflict]One}&r!")
            advanceTo(2)
            assertEquals("§aOne§r!", client("Alice").actionbar)
            val fullTurn = "%{gradient:[oklch(.7 .1 0),underline,oklch(.7 .1 0),oklch long]Fly}&r!"
            api.sendActionbar(alice, "%{gradient:[$conflict]Two} $fullTurn")
            advanceTo(4)
            assertEquals("Two §x§d§2§8§4§9§c§nF§x§4§b§b§3§a§1§nl§x§d§2§8§4§9§c§ny§r!", client("Alice").actionbar)
            val warning = assertNotNull(hudWarning)
            assertEquals(1, Regex(Regex.escape(conflict)).findAll(warning).count())
        }
    }

    @Test
    fun `many different bad colors keep recent diagnostics without displacing legacy fallback advice`() {
        scenario("1.15.2") {
            val errors = (1..80).joinToString("") { "%{color:bad-$it!}" }
            val alice = join("Alice")
            api.sendActionbar(alice, "%{color:#fe5555}%{color:first}Before")
            advanceTo(2)
            api.sendActionbar(alice, "${errors}Middle")
            advanceTo(4)
            api.sendActionbar(alice, "%{color:#fe5555}%{color:last}Visible")
            advanceTo(6)
            val warning = assertNotNull(hudWarning)
            assertContains(warning, "#fe5555")
            assertContains(warning, "last")
            assertFalse("first" in warning)
            assertEquals("§cVisible", client("Alice").actionbar)
        }
    }

    // Equivalent to #fe5555 in the existing Reference packets (Color.js).
    private val coral = "oklch(68.0619267% 0.2053221 24.403071deg)"
    private val rgb = "§aA§x§f§e§5§5§5§5§lB§rC"

    @Test
    fun `named colors RGB styles and resets match the server writers on either side of the boundary`() {
        for ((version, text) in mapOf("1.15.2" to "§aA§c§lB§rC", "1.16.1" to rgb, "1.20.4" to rgb)) {
            for (color in listOf("color:#fe5555", "color:$coral", "colour:$coral", "c:$coral")) scenario(version) {
                val styled = "&aA%{$color}&lB&rC"
                api.showTitle(join("Alice"), styled, styled, Timing.createStatic(2500u))
                advanceTo(2)
                val reference = checkNotNull(javaClass.getResource("/formatting/$version.hex")).readText().trim()
                val title = packets("Alice")[1]
                assertEquals(reference, title.id.toString(16) + title.payload.toHexString())
                assertEquals(TitlePacket.Title(text), decoded("Alice").filterIsInstance<TitlePacket.Title>().single())
                assertEquals(text, client("Alice").title)
                assertEquals(text, client("Alice").subtitle)
                if (version == "1.15.2") assertContains(assertNotNull(hudWarning), "#fe5555")
                else assertNull(hudWarning)
            }
        }
    }

    @Test
    fun `named gradients blend mixed and all OKLCH stops in their configured HSL space`() {
        // sRGB red and green in OKLCH. Existing HSL midpoints are yellow and blue.
        val gradients = """
            gradients:
              mixed:
                colorSpace: HSL
                precision: 2
                colors: ["oklch(.62795536 .2576833 29.23388)", "#00ff00"]
              full:
                colorSpace: HSL Long
                precision: 2
                colors: ["oklch(.62795536 .2576833 29.23388)", "oklch(.86643962 .2948272 142.49535)"]
        """.trimIndent()
        withViewerFiles(mapOf("gradients.yml" to gradients)) { folder ->
            scenario("1.20.4", dataDirectory = folder) {
                join("Alice")
                command("tm title msg Alice \${gradient:[0;500;0][mixed]Go}<nl>\${gradient:[0;500;0][full]Go}")
                advanceTo(2)
                assertEquals("§x§f§f§0§0§0§0G§x§f§f§f§f§0§0o", client("Alice").title)
                assertEquals("§x§f§f§0§0§0§0G§x§0§0§0§0§f§fo", client("Alice").subtitle)
            }
        }
    }

    @Test
    fun `a bold gradient reaches every surface with the closest available colors`() {
        assertBoldGradientDelivery("%{gradient:[#fe5555,#ffaa00,bold]Go}&r!")
    }

    @Test
    fun `inline OKLCH endpoints match the reference colors across every HUD surface`() {
        assertBoldGradientDelivery("%{gradient:[oklch(68.06% .2053 24.4),oklch,bold,#fe7f2a]Go}&r!")
    }

    private fun assertBoldGradientDelivery(gradient: String) {
        val supported = "§x§f§e§5§5§5§5§lG§x§f§e§7§f§2§a§lo§r!"
        val approximated = "§c§lG§6§lo§r!"
        val modern = titleTargets.filter { it.release.protocol >= 735 }.associate { it.version to supported }
        for ((version, text) in modern + mapOf("1.15.2" to approximated, "1.8.8" to approximated)) {
            scenario(version) {
                val alice = join("Alice")
                api.showTitle(alice, gradient, gradient, Timing.createStatic(2500u))
                api.sendActionbar(alice, gradient)
                api.setPlayerListHeaderAndFooter(alice, gradient, gradient)
                api.setSidebar(alice, gradient, listOf(gradient))
                advanceTo(2)
                val packets = decoded("Alice")
                assertEquals(text, packets.filterIsInstance<TitlePacket.Title>().single().text)
                assertEquals(text, packets.filterIsInstance<TitlePacket.Subtitle>().single().text)
                // Spigot's Bungee component conversion makes the default white explicit.
                if (version in setOf("1.15.2", "1.16.1", "1.16.3", "1.16.5")) {
                    val capture = if (version == "1.16.3") "1.16.1" else version
                    val reference = checkNotNull(javaClass.getResource("/formatting/$capture-bar.hex")).readText().trim()
                    val packet = packets("Alice")[packets.indexOfFirst { it is ActionbarPacket }]
                    assertEquals(reference, packet.id.toString(16).padStart(2, '0') + packet.payload.toHexString())
                }
                val bar = if (version in setOf("1.15.2", "1.16.1", "1.16.3", "1.16.5", "1.17.1")) text.replace("§r!", "§f!") else text
                assertEquals(bar, packets.filterIsInstance<ActionbarPacket>().single().text)
                assertEquals(PlayerListPacket.HeaderFooter(text, text), packets.filterIsInstance<PlayerListPacket.HeaderFooter>().single())
                assertEquals(text, packets.filterIsInstance<SidebarPacket.Objective>().last().title)
                assertEquals(text, packets.filterIsInstance<SidebarPacket.Team>().last().prefix)
                val client = client("Alice").apply { playerListOpen = true }
                assertEquals(text, client.title)
                assertEquals(text, client.subtitle)
                assertEquals(bar, client.actionbar)
                assertEquals(text, client.playerList?.header)
                assertEquals(text, client.playerList?.footer)
                assertEquals(Sidebar(text, listOf(SidebarRow(text, 0))), client.sidebar)
            }
        }
    }

    @Test
    fun `the viewer explains a legacy gradient fallback once across repeated frames`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("animations/pulse.txt").apply {
                parentFile.mkdirs()
                writeText("[0;2;0]%{color:#fe5555}One\n[0;2;0]%{color:#fe7f2a}Two")
            }
            val viewer = ViewerSession("\${pulse}", folder)
            fun switch(version: String) = viewer.submit(buildJsonObject {
                put("action", "version")
                put("version", version)
            })
            val old = switch("1.8.8")
            val warning = old["warning"].toString()
            assertContains(warning, "1.8.8")
            assertEquals(1, Regex("RGB").findAll(warning).count())
            assertContains(warning, "#fe5555")
            assertContains(warning, "red")
            assertNull(switch("1.20.4")["warning"])
            val reloaded = viewer.submit(buildJsonObject { put("action", "reload") })
            assertNull(reloaded["warning"])
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `diagnostics retain the first RGB substitution after a second color`() {
        scenario("1.8.8") {
            val alice = join("Alice").apply { isOp = true }
            api.sendActionbar(alice, "%{color:#fe5555}One")
            advanceTo(2)
            api.sendActionbar(alice, "%{color:#fe7f2a}Two")
            advanceTo(4)
            command("tm diagnostics", alice)
            advanceTo(6)
            val warning = generateSequence { alice.nextMessage() }.single { "RGB" in it }
            assertContains(warning, "#fe5555")
            assertContains(warning, "red")
        }
    }

    @Test
    fun `a sidebar heading never ends in a partial RGB escape`() {
        scenario("1.20.4") {
            val prefix = "A".repeat(123)
            api.setSidebar(join("Alice"), prefix + "%{color:#fe5555}Next", listOf("row"))
            advanceTo(2)
            assertEquals(prefix, client("Alice").sidebar?.title)
        }
    }

    @Test
    fun `a sixteenth visible row has no representation and is rejected before delivery`() {
        scenario("1.8.8") {
            val alice = join("Alice")
            val failure = assertFailsWith<IllegalArgumentException> {
                api.setSidebar(alice, "Too many rows", List(16) { "Row $it" })
            }
            assertContains(failure.message.orEmpty(), "at most 15")
            assertContains(failure.message.orEmpty(), "16")
            advanceTo(100)
            assertTrue(packets("Alice").isEmpty())
            assertNull(client("Alice").sidebar)
        }
    }

    @Test
    fun `Spigot splits before an RGB escape and restores a previous RGB color and bold on continuation`() {
        scenario("1.16.1") {
            val color = "%{color:#fe5555}"
            val code = "§x§f§e§5§5§5§5"
            val first = "&a" + "A".repeat(64) + color + "B".repeat(50)
            val second = color + "&l" + "C".repeat(64) + "tail"
            api.setSidebar(join("Alice"), "Split", listOf(first, second))
            advanceTo(2)
            val updates = decoded("Alice").filterIsInstance<SidebarPacket.Team>().filter { it.mode == 2 }
            val split = updates.last { it.name == "§1" }
            assertEquals("§a" + "A".repeat(64), split.prefix)
            assertEquals(code + "B".repeat(50), split.suffix)
            assertEquals(code + "§ltail", updates.last { it.name == "§2" }.suffix)
            assertEquals(split.prefix + split.suffix, client("Alice").sidebar!!.rows.last().text)
        }
    }
}
