package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.TitlePacket
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class NamedGradientTest {
    @Test
    fun `named gradients color supplementary characters once and clamp by code point on later frames`() {
        val gradients = """
            gradients:
              fade:
                colorSpace: OKLCH
                precision: 4
                colors: ["#000000", "#ffffff"]
        """.trimIndent()
        withViewerFiles(mapOf("gradients.yml" to gradients)) { folder ->
            scenario("1.20.4", dataDirectory = folder) {
                val alice = join("Alice")
                api.setPlayerListHeaderAndFooter(
                    alice,
                    "\${gradient:[0;200;0][fade]A🚀B}",
                    "\${cgradient:[0;200;0][fade]A🚀B}",
                )
                val black = "§0"
                val gray = "§x§6§3§6§3§6§3"
                val white = "§f"
                fun checkFrame(tick: Long, expected: String) {
                    advanceTo(tick)
                    val hud = client("Alice").apply { playerListOpen = true }
                    assertEquals(expected, hud.playerList?.header, "gradient at tick $tick")
                    assertEquals(expected, hud.playerList?.footer, "cgradient at tick $tick")
                }
                checkFrame(2, "${black}A$gray🚀${white}B")
                checkFrame(6, "${gray}A$white🚀${gray}B")
                checkFrame(14, "${gray}A$black🚀${gray}B")
            }
        }
    }

    @Test
    fun `a named gradient can blend hexadecimal stops in OKLCH`() {
        val gradients = """
            gradients:
              ember:
                colorSpace: oKlCh
                precision: 2
                colors: ["#ff0000", "#0000ff"]
        """.trimIndent()
        withViewerFiles(mapOf("gradients.yml" to gradients)) { folder ->
            scenario("1.20.4", dataDirectory = folder) {
                join("Alice")
                command("tm title msg Alice \${gradient:[0;500;0][ember]Go}")
                advanceTo(2)
                // Color.js with chroma reduced to the sRGB boundary gives #b200b8 at 50%.
                val expected = "§x§f§f§0§0§0§0G§x§b§2§0§0§b§8o"
                assertEquals(expected, decoded("Alice").filterIsInstance<TitlePacket.Title>().single().text)
                assertEquals(expected, client("Alice").title)
            }
        }
    }

    @Test
    fun `OKLCH Long mirrors mixed stops at the configured speed and clamps to the text length`() {
        val gradients = """
            gradients:
              aurora:
                colorSpace: oklch long
                precision: 4
                colors: ["#ff6a90", "oklch(80% .3 160)"]
        """.trimIndent()
        withViewerFiles(mapOf("gradients.yml" to gradients)) { folder ->
            scenario("1.20.4", dataDirectory = folder) {
                val alice = join("Alice")
                api.setPlayerListHeaderAndFooter(alice, "\${cycle:[0;200;0]aurora}Go", "\${gradient:[0;200;0][aurora]Go}")
                api.setSidebar(alice, "\${cgradient:[0;200;0][aurora]Welcome}", listOf("row"))

                // Color.js reference samples after reducing chroma at fixed lightness and hue.
                val pink = "§x§f§f§6§a§9§0"
                val violet = "§x§d§9§7§d§f§f"
                val blue = "§x§8§8§b§0§f§f"
                val cyan = "§x§0§0§c§d§e§9"
                val mint = "§x§0§0§e§0§9§4"
                fun checkFrame(tick: Long, first: String, second: String) {
                    advanceTo(tick)
                    val hud = client("Alice").apply { playerListOpen = true }
                    assertEquals("${first}Go", hud.playerList?.header, "cycle at tick $tick")
                    assertEquals("${first}G${second}o", hud.playerList?.footer, "gradient at tick $tick")
                }
                checkFrame(2, pink, blue)
                assertEquals("${pink}W${violet}e${blue}l${cyan}c${mint}o${cyan}m${blue}e", client("Alice").sidebar?.title)
                checkFrame(6, blue, mint)
                assertEquals("${violet}W${blue}e${cyan}l${mint}c${cyan}o${blue}m${violet}e", client("Alice").sidebar?.title)
                checkFrame(10, mint, blue)
                checkFrame(14, blue, pink)
                checkFrame(18, pink, blue)
            }
        }
    }

    @Test
    fun `the default aurora frame advances at the first 50 ms handoff`() {
        for (version in listOf("1.8.8", "1.20.4")) {
            scenario(version) {
                val alice = join("Alice")
                api.setPlayerListHeaderAndFooter(alice, "\${cgradient:[aurora]Welcome}", "")
                advanceTo(1)
                val expected = if (version == "1.8.8") {
                    "§dW§9e§3lco§9m§de"
                } else {
                    "§x§d§9§7§d§f§fW§x§8§8§b§0§f§fe§x§0§0§c§d§e§9l§x§0§0§e§0§9§4c" +
                        "§x§0§0§c§d§e§9o§x§8§8§b§0§f§fm§x§d§9§7§d§f§fe"
                }
                assertEquals(expected, client("Alice").apply { playerListOpen = true }.playerList?.header, version)
            }
        }
    }

    @Test
    fun `the bundled aurora animation uses the nearest legacy colors before Minecraft 1_16`() {
        val clamped = "§x§f§f§6§a§9§0W§x§d§9§7§d§f§fe§x§8§8§b§0§f§fl§x§0§0§c§d§e§9c" +
            "§x§0§0§e§0§9§4o§x§0§0§c§d§e§9m§x§8§8§b§0§f§fe"
        val gradient = "§x§f§f§6§a§9§0W§x§f§f§6§a§9§9e§x§f§e§6§a§a§3l§x§f§d§6§a§a§cc" +
            "§x§f§b§6§a§b§6o§x§f§9§6§b§b§fm§x§f§7§6§c§c§9e"
        for (version in listOf("1.8.8", "1.15.2", "1.16.1", "1.20.4")) {
            scenario(version) {
                val alice = join("Alice")
                // Hold the first color through the Bukkit handoff at 50 ms.
                api.setPlayerListHeaderAndFooter(alice, "\${cgradient:[0;200;0][aurora]Welcome}", "\${gradient:[0;200;0][aurora]Welcome}")
                api.setSidebar(alice, "\${cycle:[0;200;0]aurora}Welcome", listOf("row"))
                advanceTo(1)
                val legacy = version == "1.8.8" || version == "1.15.2"
                val hud = client("Alice").apply { playerListOpen = true }
                assertEquals(if (legacy) "§cW§de§9l§3com§9e" else clamped, hud.playerList?.header, version)
                assertEquals(if (legacy) "§cWelc§dome" else gradient, hud.playerList?.footer, version)
                assertEquals(if (legacy) "§cWelcome" else "§x§f§f§6§a§9§0Welcome", hud.sidebar?.title, version)
                if (legacy) assertContains(assertNotNull(hudWarning), "#ff6a90") else assertNull(hudWarning)
            }
        }
    }
}
