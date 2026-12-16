package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.*
import dev.tarkan.titlemanager.time.Timing
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.*

class FormattingDeliveryTest {
    private val styled = "&aA%{color:#fe5555}&lB&rC"
    private val rgb = "§aA§x§f§e§5§5§5§5§lB§rC"

    @Test
    fun `Paper retains named and RGB colors and resets in the same title`() {
        scenario("1.20.4") {
            api.showTitle(join("Alice"), styled, styled, Timing.createStatic(2500u))
            advanceTo(2)
            val reference = checkNotNull(javaClass.getResource("/formatting/1.20.4.hex")).readText().trim()
            val title = packets("Alice").single { it.id == 0x63 }
            assertEquals(reference, "63" + title.payload.toHexString())
            assertEquals(TitlePacket.Title(rgb), decoded("Alice").filterIsInstance<TitlePacket.Title>().single())
            assertEquals(rgb, client("Alice").title)
            assertEquals(rgb, client("Alice").subtitle)
        }
    }

    @Test
    fun `a bold gradient reaches every surface with the closest available colors`() {
        val gradient = "%{gradient:[#fe5555,#ffaa00,bold]Go}&r!"
        val supported = "§x§f§e§5§5§5§5§lG§x§f§e§7§f§2§a§lo§r!"
        val approximated = "§c§lG§6§lo§r!"
        val modern = titleTargets.filter { it.release.protocol >= 755 }.associate { it.version to supported }
        for ((version, text) in modern + ("1.8.8" to approximated)) {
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
                // Spigot Bungee maps reset to an explicit white run on the actionbar.
                val bar = if (version == "1.17.1") text.replace("§r!", "§f!") else text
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
}
