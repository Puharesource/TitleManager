package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.HudText
import dev.tarkan.titlemanager.bukkit.api.sidebar
import dev.tarkan.titlemanager.bukkit.configuration.convertTextOffline
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.hud.ActionbarPacket
import dev.tarkan.titlemanager.hud.PlayerListPacket
import dev.tarkan.titlemanager.hud.Sidebar
import dev.tarkan.titlemanager.hud.SidebarPacket
import dev.tarkan.titlemanager.hud.SidebarRow
import dev.tarkan.titlemanager.hud.TitlePacket
import dev.tarkan.titlemanager.minecraft.formatting.MinecraftText
import dev.tarkan.titlemanager.text.InlineObject
import dev.tarkan.titlemanager.text.RichStyle
import dev.tarkan.titlemanager.text.RichText
import dev.tarkan.titlemanager.text.TextShadow
import dev.tarkan.titlemanager.text.richText
import dev.tarkan.titlemanager.text.toMinecraft
import dev.tarkan.titlemanager.time.Timing
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.`object`.ObjectContents
import org.bukkit.event.player.PlayerResourcePackStatusEvent
import org.bukkit.event.player.PlayerResourcePackStatusEvent.Status
import org.junit.jupiter.api.io.TempDir
import org.koin.core.context.GlobalContext
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FormattingDeliveryTest {
    @Test
    fun `one portable Title keeps its icon until each target selects a representation`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: false")
        folder.resolve("icons.yml").writeText("icons: {coin: {sprite: item/emerald, fallback: Coin}}")
        val message = MinecraftText.parse("<gold><icon:coin><b>10</b></gold>")
        for (version in listOf("1.20.4", "1.21.11")) {
            scenario(version, folder) {
                api.showTitle(join("Alice"), message.toMinecraft())
                advanceTo(3)
                val runs = assertNotNull(client("Alice").richTitle).runs()
                if (version == "1.20.4") {
                    assertEquals("Coin", runs.first().text)
                    assertContains(assertNotNull(hudWarning), "fallback text")
                } else {
                    val sprite = runs.first().inlineObject as InlineObject.Sprite
                    assertEquals("minecraft:item/emerald", sprite.source)
                }
                assertEquals("10", runs.last().text)
                assertEquals(true, runs.last().style.bold)
                assertTrue(runs.all { it.style.color == "gold" })
                advanceTo(40)
                assertEquals(1, decoded("Alice").filterIsInstance<TitlePacket.Title>().size)
            }
        }
        assertEquals(InlineObject.NamedIcon("coin"), message.runs().first().element)
    }

    @Test
    fun `animated Sidebar rules preserve RGB decorations fonts and explicit nested resets`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true\ntextFormat: minimessage")
        folder.resolve("scoreboard.yml").writeText("title: '\${rule}'\nrows: ['\${rule}']")
        folder.resolve("animations").mkdirs()
        folder.resolve("animations/rule.txt").writeText(
            """
            [4]<#ac6131><st>-----</st></#ac6131>
            [4]<font:hud:rule><bold>A<!bold>B</!bold>C</bold></font>
            """.trimIndent(),
        )
        for (version in listOf("1.20.4", "1.21.4")) {
            scenario(version, folder) {
                join("Alice")
                for (tick in listOf(3L, 7L, 11L)) {
                    advanceTo(tick)
                    val board = assertNotNull(client("Alice").sidebar)
                    val title = assertNotNull(board.richTitle).runs()
                    assertEquals(title, board.rows.single().richText?.runs())
                    if (tick == 7L) {
                        assertEquals("ABC", title.joinToString("") { it.text })
                        assertEquals(listOf(true, false, true), title.map { it.style.bold })
                        assertTrue(title.all { it.style.font == "hud:rule" })
                    } else {
                        val rule = title.single()
                        assertEquals("-----", rule.text)
                        assertEquals("#ac6131", rule.style.color?.lowercase())
                        assertEquals(true, rule.style.strikethrough)
                        assertNull(rule.style.font)
                    }
                }
            }
        }
    }

    @Test
    fun `unsupported Player list shadows send one effective pair per session`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true\ntextFormat: minimessage")
        folder.resolve("player-list.yml").writeText("header: '\${shade}'\nfooter: Lobby\nupdateIntervalMilliseconds: 50")
        folder.resolve("animations").mkdirs()
        folder.resolve("animations/shade.txt").writeText("[1]<shadow:#123456>Home</shadow>\n[1]<shadow:#654321>Home</shadow>")
        scenario("1.20.4", folder) {
            val alice = join("Alice")
            advanceTo(6)
            fun sends() = decoded("Alice").filterIsInstance<PlayerListPacket.HeaderFooter>()
            assertEquals(1, sends().size)
            api.setPlayerListHeaderAndFooter(alice, "Home", "Lobby")
            advanceTo(9)
            assertEquals(2, sends().size)
        }
    }

    @Test
    fun `API icons resolve like configured icons for each recipient without expanding adjacent literals`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: false\ntextFormat: minimessage")
        folder.resolve("icons.yml").writeText(
            """
            icons:
              badge: {head: "%{player}", fallback: "%{player}"}
              ruby: {sprite: "hud:item/ruby", atlas: items, fallback: Ruby}
              hidden: {head: "%{player}", fallback: ""}
            """.trimIndent(),
        )
        val built = richText(
            "%{player}",
            shadow = TextShadow.disabled(),
            children = listOf(
                HudText.icon("badge"),
                HudText.head("%{player}", hat = false),
                HudText.sprite("hud:item/ruby", "items", "Ruby"),
                HudText.head("%{player}", hat = false, fallback = ""),
                richText("!"),
            ),
        )
        scenario("1.21.5", folder) {
            for (name in listOf("Alice", "Bob")) {
                val player = join(name)
                api.showTitle(player, built)
                api.setSidebar(
                    player,
                    sidebar {
                        row(built)
                        row("<!shadow><icon:badge><head:%{player}:false><icon:ruby><icon:hidden>!</!shadow>")
                    },
                )
            }
            advanceTo(4)
            for (name in listOf("Alice", "Bob")) {
                val rows = assertNotNull(client(name).sidebar).rows
                val expected = "$name${name}Ruby!"
                assertEquals(expected, rows.last().text)
                for (text in listOf(client(name).richTitle, rows.first().richText)) {
                    val runs = assertNotNull(text).runs()
                    assertEquals("%{player}$expected", runs.joinToString("") { it.text })
                    assertTrue(runs.all { it.style.shadow == TextShadow.disabled() })
                }
            }
        }
    }

    @Test
    fun `truncating an animated icon alias keeps whole objects and graphemes`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: false\ntextFormat: minimessage")
        folder.resolve("placeholder.yml").writeText(
            """
            aliases:
              badge: '<gold><sprite:item/diamond>é<!shadow><head:%{player}:false></!shadow>👩🏽‍🚀!</gold>'
              stone: '<sprite:block/stone>'
            """.trimIndent(),
        )
        scenario("1.21.11", folder) {
            val context = GlobalContext.get().get<PlayerContextManager>().getContext(join("Alice"))
            val units = listOf("<sprite:item/diamond>", "é", "<!shadow><head:Alice:false></!shadow>", "👩🏽‍🚀", "!")
            for (count in 0..units.size) {
                val expected = HudText.parse("<gold>" + units.take(count).joinToString("") + "</gold>")
                val frame = context.renderChatFrame("\${text_delete:%{badge|truncate:$count}}")
                assertEquals(expected.runs(), frame.runs(), "count $count")
            }
            assertEquals(
                InlineObject.Sprite("block/stone"),
                context.renderChatFrame("%{stone|truncate:1|default:Missing}").runs().single().inlineObject,
            )
            assertEquals(
                HudText.sprite("item/diamond").runs(),
                context.renderChatFrame("%{badge|strip|truncate:1}").runs(),
            )
        }
    }

    @Test
    fun `animated Sidebar icons keep recipient alternatives while scrolling`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("icons.yml").writeText(
            """
            icons:
              badge: {head: "%{player}", fallback: "%{papi:hud_rank}"}
            """.trimIndent(),
        )
        folder.resolve("scoreboard.yml").writeText(
            """
            rows:
              - '${'$'}{marquee:[0;10;0][1]<icon:badge><sprite:block/stone>}'
            """.trimIndent(),
        )
        val ranks = (1..8).associate { "Player$it" to "Rank $it" }
        scenario("1.21.5", folder, integrations = IntegrationResponses(ranks = ranks)) {
            val requests = placeholderRequests
            ranks.keys.forEach { join(it) }
            for (tick in listOf(4L, 14L, 24L, 34L)) {
                advanceTo(tick)
                for ((name, rank) in ranks) {
                    assertEquals(if (tick % 20 == 4L) rank else "Stone", client(name).sidebar?.rows?.single()?.text)
                }
            }
            assertTrue(placeholderRequests - requests <= 2 * ranks.size)
        }
    }

    @Test
    fun `animated Player list treats styled icons as one character before choosing alternatives`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        val content = "<!shadow><sprite:item/diamond><green><head:%{player}:false></green>👩🏽‍🚀</!shadow>"
        folder.resolve("player-list.yml").writeText(
            """
            header: '<gold>${'$'}{text_write:$content}!</gold>'
            footer: '<gold>${'$'}{marquee:[0;20;0][1]$content}</gold>'
            updateIntervalMilliseconds: 50
            """.trimIndent(),
        )
        scenario("1.21.5", folder) {
            join("Alice")
            val diamond = richText("Diamond", color = "gold", shadow = TextShadow.disabled())
            val head = richText("Alice", color = "green", shadow = TextShadow.disabled())
            val astronaut = richText("👩🏽‍🚀", color = "gold", shadow = TextShadow.disabled())
            fun check(tick: Long, header: List<RichText>, footer: RichText) {
                advanceTo(tick)
                val list = assertNotNull(client("Alice").apply { playerListOpen = true }.playerList)
                assertEquals(header + richText("!", color = "gold"), list.richHeader?.runs(), "header at tick $tick")
                assertEquals(listOf(footer), list.richFooter?.runs(), "footer at tick $tick")
            }
            check(4, emptyList(), diamond)
            check(24, listOf(diamond), head)
            check(44, listOf(diamond, head), astronaut)
            check(64, listOf(diamond, head, astronaut), diamond)
        }
    }

    @Test
    fun `older Sidebar uses inline graphics alternatives even after a font pack fails`(@TempDir folder: File) {
        val pack = UUID.randomUUID()
        folder.resolve("advanced.yml").writeText(
            """
            textFormat: minimessage
            fontFallbacks:
              hud:coins: {packId: $pack, text: Coin}
            """.trimIndent(),
        )
        folder.resolve("icons.yml").writeText(
            """
            icons:
              coin: {sprite: "hud:item/coin", fallback: "\uE001"}
              portrait: {head: "%{player}", fallback: ""}
            """.trimIndent(),
        )
        folder.resolve("scoreboard.yml").writeText(
            """
            rows:
              - {text: '<gold><!shadow>A<bold><font:hud:coins><icon:coin></font></bold>B</!shadow></gold>', value: '<sprite:item/diamond>'}
              - {text: '<icon:portrait>%{player}', value: 'Below'}
            """.trimIndent(),
        )
        scenario("1.21.5", folder) {
            val alice = join("Alice")
            advanceTo(5)
            fun checkRows(label: String, font: String) {
                val rows = assertNotNull(client("Alice").sidebar).rows
                assertEquals(listOf("Diamond", "Below"), rows.map { it.value })
                assertEquals("Alice", rows.last().text)
                val style = RichStyle("gold", shadow = TextShadow.disabled())
                assertEquals(
                    listOf(
                        RichText("A", style),
                        RichText(label, style.copy(font = font, bold = true)),
                        RichText("B", style),
                    ),
                    rows.first().richText?.runs(),
                )
            }
            checkRows("\uE001", "hud:coins")
            alice.server.pluginManager.callEvent(PlayerResourcePackStatusEvent(alice, pack, Status.FAILED_DOWNLOAD))
            advanceTo(30)
            checkRows("Coin", "minecraft:default")
            assertContains(assertNotNull(hudWarning), "Sidebar row")
            assertContains(assertNotNull(hudWarning), "Sidebar value")
        }
    }

    @Test
    fun `native inline graphics reach every component display with their shadow`(@TempDir folder: File) {
        val span = "<shadow:#1267AB95><head:%{player}:false></shadow>"
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("welcome-title.yml").writeText("title: '$span'\nsubtitle: '$span'\ndelayMilliseconds: 0")
        folder.resolve("welcome-actionbar.yml").writeText("title: '$span'\ndelayMilliseconds: 0")
        folder.resolve("player-list.yml").writeText("header: '$span'\nfooter: '$span'")
        folder.resolve("scoreboard.yml").writeText("title: '$span'\nrows: [{text: '$span', value: '$span'}]")
        folder.resolve("boss-bars.yml").writeText("enabled: true\nbars: {roles: {text: '$span'}}")
        folder.resolve("announcer.yml").writeText(
            """
            enabled: true
            schedules:
              greet: {initialDelay: 2t, interval: 1m, messages: [{chat: ['$span']}]}
            """.trimIndent(),
        )
        scenario("1.21.9", folder) {
            val alice = join("Alice", returning = true)
            advanceTo(5)
            // Protocol 773. Match the component inside packets with generated team and bar identifiers.
            val head = Regex(checkNotNull(javaClass.getResource("/formatting/1.21.9-head.hex")).readText().trim().drop(2))
            val expected = mapOf(0x70 to 1, 0x6e to 1, 0x55 to 1, 0x78 to 2, 0x68 to 1, 0x6b to 1, 0x6c to 1, 0x09 to 1)
            for ((id, count) in expected) {
                val packets = packets("Alice").filter { it.id == id }.map { it.payload.toHexString() }
                assertEquals(count, packets.sumOf { head.findAll(it).count() }, "0x${id.toString(16)} $packets")
            }
            val chat = assertNotNull(alice.nextComponentMessage()).compact()
            assertEquals(0x951267AB.toInt(), chat.shadowColor()?.value())
            assertEquals(
                Component.`object`(ObjectContents.playerHead().name("Alice").hat(false).build()),
                chat.shadowColor(null),
            )
            assertNull(hudWarning)
        }
    }

    @Test
    fun `native inline graphics match independent Title packets across the item atlas change`(@TempDir folder: File) {
        folder.resolve("icons.yml").writeText(
            """
            icons:
              ruby: {sprite: "hud:item/ruby", atlas: "hud:art", fallback: Ruby}
            """.trimIndent(),
        )
        val parsed = HudText.parse(
            """A<sprite:item/diamond><sprite:"hud:art":"hud:item/ruby"><head:Alice:false>""" +
                "<head:12345678-1234-1234-1234-123456789abc><head:entity/player/wide/steve>",
        )
        val built = richText(
            "A",
            children = listOf(
                HudText.sprite("item/diamond"),
                HudText.icon("ruby"),
                HudText.head("%{player}", hat = false),
                HudText.head(UUID.fromString("12345678-1234-1234-1234-123456789abc")),
                HudText.head("entity/player/wide/steve"),
            ),
        )
        for (version in listOf("1.21.11", "1.21.9")) {
            val reference = checkNotNull(javaClass.getResource("/formatting/$version-objects.hex")).readText().trim()
            for (title in listOf(parsed, built)) {
                scenario(version, folder) {
                    api.showTitle(join("Alice"), title)
                    advanceTo(2)
                    val packet = packets("Alice").single { it.id == 0x70 }
                    assertEquals(reference, packet.id.toString(16) + packet.payload.toHexString())
                    assertContains(assertNotNull(hudWarning), "Cannot verify hud:item/ruby")
                }
            }
        }
    }

    @Test
    fun `a styled Sidebar score drops just the shadow on older servers`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("scoreboard.yml").writeText(
            """
            rows: [{text: Wins, showScore: true, scoreStyle: '<gold><!shadow>'}]
            """.trimIndent(),
        )
        for (version in listOf("1.21.3", "1.21.4")) {
            scenario(version, folder) {
                join("Alice")
                advanceTo(5)
                val row = assertNotNull(client("Alice").sidebar).rows.single()
                assertEquals("§60", row.value)
                val style = assertNotNull(row.richValue).runs().single().style
                if (version == "1.21.3") {
                    assertNull(style.shadow)
                    assertContains(assertNotNull(hudWarning), "Sidebar score")
                } else {
                    assertEquals(0, style.shadow?.argb)
                    assertNull(hudWarning)
                }
            }
        }
    }

    @Test
    fun `one shadowed span reaches each HUD surface once with other styling intact across the boundary`(@TempDir folder: File) {
        val span = "<gold><bold><shadow:#1267AB95>Go</shadow></bold></gold>"
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("welcome-title.yml").writeText("title: '$span'\nsubtitle: '$span'\ndelayMilliseconds: 0")
        folder.resolve("welcome-actionbar.yml").writeText("title: '$span'\ndelayMilliseconds: 0")
        folder.resolve("player-list.yml").writeText("header: '$span'\nfooter: '$span'")
        folder.resolve("scoreboard.yml").writeText("title: '$span'\nrows: [{text: '$span', value: '$span'}]")
        folder.resolve("boss-bars.yml").writeText("enabled: true\nbars: {roles: {text: '$span'}}")
        folder.resolve("announcer.yml").writeText(
            """
            enabled: true
            schedules:
              greet: {initialDelay: 2t, interval: 1m, messages: [{chat: ['$span']}]}
            """.trimIndent(),
        )
        for (version in listOf("1.21.3", "1.21.4", "1.21.5", "26.3")) {
            scenario(version, folder) {
                val alice = join("Alice", returning = true)
                advanceTo(5)
                val client = client("Alice").apply { playerListOpen = true }
                val list = assertNotNull(client.playerList)
                val board = assertNotNull(client.sidebar)
                val row = board.rows.single()
                val shadow = if (version == "1.21.3") null else 0x951267AB.toInt()
                for ((field, value) in mapOf(
                    "Title" to client.richTitle, "subtitle" to client.richSubtitle,
                    "Actionbar" to client.richActionbar, "Boss bar" to client.bossBars.single().richText,
                    "Player list header" to list.richHeader, "Player list footer" to list.richFooter,
                    "Sidebar heading" to board.richTitle, "Sidebar row" to row.richText, "Sidebar value" to row.richValue,
                )) {
                    val run = assertNotNull(value, field).runs().single()
                    assertEquals("Go", run.text, field)
                    assertEquals("gold", run.style.color, field)
                    assertEquals(true, run.style.bold, field)
                    assertEquals(shadow, run.style.shadow?.argb, "$version $field")
                    if (shadow == null) assertContains(assertNotNull(hudWarning), field)
                }
                assertEquals(shadow, assertNotNull(alice.nextComponentMessage()).shadowColor()?.value())
                val messages = decoded("Alice")
                assertEquals(1, messages.filterIsInstance<TitlePacket.Title>().size)
                assertEquals(1, messages.filterIsInstance<TitlePacket.Subtitle>().size)
                assertEquals(1, messages.filterIsInstance<ActionbarPacket>().size)
                assertEquals(1, messages.filterIsInstance<PlayerListPacket.HeaderFooter>().size)
                if (shadow == null) {
                    assertTrue(packets("Alice").none { "shadow_color" in it.payload.decodeToString() })
                } else {
                    assertNull(hudWarning)
                }
            }
        }
    }

    @Test
    fun `a shadow alone selects component transport and preserves omitted custom and disabled ARGB`() {
        scenario("1.21.4") {
            val text = HudText.parse("A<shadow:#1267AB95>B</shadow><!shadow>C</!shadow>")
            api.showTitle(join("Alice"), text)
            advanceTo(2)
            val title = packets("Alice").single { it.id == 0x6c }
            // Protocol 769, independent PrismarineJS reference in REFERENCES.md.
            val reference = checkNotNull(javaClass.getResource("/formatting/1.21.4-shadow.hex")).readText().trim()
            assertEquals(reference, title.id.toString(16) + title.payload.toHexString())
            assertEquals("ABC", client("Alice").title)
            assertNull(hudWarning)
        }
    }

    @Test
    fun `older Title routes omit only the shadow and diagnose it once`() {
        for ((version, adapter) in listOf("1.21.3" to "bukkit-api", "1.20.4" to "nms-v1_20_R3")) {
            scenario(version, adapter = adapter) {
                val title = HudText.parse("<gold><font:minecraft:uniform>A<shadow:#1267AB95>B<!shadow>C</!shadow></shadow></font></gold>")
                for (name in listOf("Alice", "Bob")) api.showTitle(join(name), title)
                advanceTo(2)
                val titles = decoded("Alice").filterIsInstance<TitlePacket.Title>()
                assertEquals("§6ABC", titles.single().text)
                assertTrue(client("Alice").richTitle!!.runs().all { it.style.font == "minecraft:uniform" })
                assertTrue(packets("Alice").none { "shadow_color" in it.payload.decodeToString() })
                val warning = assertNotNull(hudWarning)
                assertContains(warning, version)
                assertContains(warning, "Title")
                assertEquals(1, Regex("shadow").findAll(warning).count())
            }
        }
    }

    @Test
    fun `named icon placeholders refresh even when the display has no other variables`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("icons.yml").writeText("icons: {status: {sprite: item/clock, fallback: '%{ping} ms'}}")
        folder.resolve("player-list.yml").writeText("header: '<icon:status>'\nfooter: 'Online'")
        folder.resolve("boss-bars.yml").writeText("enabled: true\nbars: {live: {type: persistent, text: '<icon:status>'}}")
        scenario("1.20.4", folder) {
            join("Alice")
            updatePlayer("Alice", ping = 33)
            advanceTo(5)
            fun header() = client("Alice").apply { playerListOpen = true }.playerList?.header
            assertEquals("33 ms", header())
            updatePlayer("Alice", ping = 70)
            advanceTo(10)
            assertEquals("70 ms", header())
            assertEquals("70 ms", client("Alice").bossBars.single().text)
        }
    }

    @Test
    fun `named icons default to readable labels and diagnose custom art with no alternative`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("icons.yml").writeText(
            """
            icons:
              bottle: {sprite: item/experience_bottle}
              portrait: {head: "%{uuid}"}
              ruby: {sprite: "hud:item/ruby"}
            """.trimIndent(),
        )
        folder.resolve("welcome-title.yml").writeText(
            """
            title: '<icon:portrait> <icon:bottle><icon:ruby>!'
            delayMilliseconds: 0
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            advanceTo(3)
            assertEquals("Alice Experience bottle!", client("Alice").title)
            assertContains(assertNotNull(hudWarning), "No readable alternative")
        }
    }

    @Test
    fun `named icon sources use recipient data and failed substitutions fall back without injecting markup`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: false\ntextFormat: mixed")
        folder.resolve("icons.yml").writeText(
            """
            icons:
              portrait: {head: "%{papi:hud_rank}", fallback: "%{player}"}
              ruby: {sprite: "myserver:item/%{papi:hud_rank}", atlas: items, fallback: "%{papi:hud_rank}"}
              missing: {sprite: "item/%{none}", fallback: "?"}
            """.trimIndent(),
        )
        val unsafe = "foo><head:Other>"
        val ranks = IntegrationResponses(ranks = mapOf("Alice" to "ruby", "Eve" to unsafe))
        scenario("1.21.11", folder, integrations = ranks) {
            val people = ranks.ranks.keys.associateWith { GlobalContext.get().get<PlayerContextManager>().getContext(join(it)) }
            val requests = placeholderRequests
            repeat(8) {
                for ((name, context) in people) {
                    val runs = context.renderChatFrame("<gold>A<icon:portrait><icon:ruby><icon:missing>B</gold>").runs()
                    assertTrue(runs.all { it.style.color == "gold" })
                    if (name == "Alice") {
                        assertEquals(
                            listOf(
                                InlineObject.PlayerHead("ruby", fallback = "Alice"),
                                InlineObject.Sprite("myserver:item/ruby", "items", "ruby"),
                            ),
                            runs.mapNotNull { it.inlineObject },
                        )
                        assertEquals("A?B", runs.joinToString("") { it.text })
                    } else {
                        assertTrue(runs.none { it.inlineObject != null })
                        assertEquals("AEve$unsafe?B", runs.joinToString("") { it.text })
                    }
                }
            }
            assertEquals(people.size, placeholderRequests - requests)
            assertContains(assertNotNull(hudWarning), "icons.missing")
            assertContains(assertNotNull(hudWarning), "icons.portrait")
        }
    }

    @Test
    fun `named icons share definitions and distinguish an empty alternative from an omitted one`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("icons.yml").writeText(
            """
            icons:
              currency: {sprite: item/emerald, fallback: "$"}
              level: {sprite: item/experience_bottle, fallback: "XP"}
              player: {head: "%{player}", fallback: "%{player}"}
              ruby: {sprite: "myserver:item/ruby", atlas: items, fallback: Ruby}
              portrait: {head: "%{player}", fallback: ""}
              account: {head: "%{player}"}
            """.trimIndent(),
        )
        folder.resolve("welcome-title.yml").writeText(
            """
            title: '<gold><icon:portrait>%{player} <icon:currency>10</gold>!'
            subtitle: '<icon:player> <icon:account> <icon:currency><icon:level> <icon:ruby>'
            delayMilliseconds: 0
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            val people = listOf("Alice", "Bob")
            for (name in people) join(name, returning = true)
            advanceTo(3)
            for (name in people) {
                assertEquals("§6$name $10§r!", client(name).title)
                assertEquals("$name $name \$XP Ruby", client(name).subtitle)
            }
        }
    }

    @Test
    fun `head substitutions accept identities and texture keys but never introduce tags or arguments`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: false\ntextFormat: minimessage")
        val sources = mapOf(
            "Alice" to "12345678-1234-1234-1234-123456789abc",
            "Bob" to "hud:skins/ruby",
            "Eve" to "Eve:false><click:run_command:/bad><head:Mallory",
            "Alex" to "",
            "Sam" to "Bob:false",
        )
        scenario("1.21.11", folder, integrations = IntegrationResponses(ranks = sources)) {
            val people = sources.keys.associateWith { GlobalContext.get().get<PlayerContextManager>().getContext(join(it)) }
            val requests = placeholderRequests
            repeat(8) {
                for ((name, context) in people) {
                    val runs = context.renderChatFrame("<gold>A<head:%{player}><head:%{papi:hud_rank}:false>B</gold>").runs()
                    assertEquals("AB", runs.joinToString("") { it.text })
                    assertTrue(runs.all { it.style.color == "gold" })
                    val expected = buildList {
                        add(InlineObject.PlayerHead(name))
                        if (name == "Alice" || name == "Bob") add(InlineObject.PlayerHead(sources.getValue(name), false))
                    }
                    assertEquals(expected, runs.mapNotNull { it.inlineObject }, name)
                }
            }
            assertEquals(people.size, placeholderRequests - requests)
            assertContains(assertNotNull(hudWarning), "Invalid head identifier")
            assertContains(assertNotNull(hudWarning), "Head placeholder unavailable")
        }
    }

    @Test
    fun `missing head fragments suppress the whole portrait and diagnose the provider`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: false\ntextFormat: minimessage")
        scenario("1.21.11", folder) {
            val context = GlobalContext.get().get<PlayerContextManager>().getContext(join("Alice"))
            val runs = context.renderChatFrame("A<head:entity/player/wide/%{missing-provider}>B").runs()
            assertEquals("AB", runs.joinToString("") { it.text })
            assertTrue(runs.none { it.inlineObject != null })
            assertContains(assertNotNull(hudWarning), "Head placeholder unavailable")
        }
    }

    @Test
    fun `sprite keys resolve once per viewer and missing or unsafe substitutions hide only the object`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: false\ntextFormat: minimessage")
        val ranks = IntegrationResponses(
            ranks = mapOf(
                "Alice" to "item/diamond",
                "Bob" to "hud:item/ruby",
                "Eve" to "items:item/diamond><click:run_command:/bad><head:Mallory",
                "Alex" to "",
            ),
        )
        scenario("1.21.11", folder, integrations = ranks) {
            val people = ranks.ranks.keys.associateWith { GlobalContext.get().get<PlayerContextManager>().getContext(join(it)) }
            val source = "<gold>A<sprite:%{papi:hud_rank}><sprite:item/%{missing-provider}>" +
                "<sprite:%{papi:hud_rank}/badge><sprite:items:item/%{player|lower}>B</gold>"
            val requests = placeholderRequests
            repeat(8) {
                for ((name, context) in people) {
                    val runs = context.renderChatFrame(source).runs()
                    assertEquals("AB", runs.joinToString("") { it.text }, name)
                    assertTrue(runs.all { it.style.color == "gold" })
                    val expected = buildList {
                        if (name == "Alice" || name == "Bob") {
                            add(InlineObject.Sprite(ranks.ranks.getValue(name)))
                            add(InlineObject.Sprite(ranks.ranks.getValue(name) + "/badge"))
                        }
                        add(InlineObject.Sprite("item/" + name.lowercase(), "items"))
                    }
                    assertEquals(expected, runs.mapNotNull { it.inlineObject }, name)
                }
            }
            assertEquals(people.size, placeholderRequests - requests)
            assertContains(assertNotNull(hudWarning), "unavailable")
            assertContains(assertNotNull(hudWarning), "Invalid sprite")
        }
    }

    @Test
    fun `converted colour reset matches captured Hello packets`(@TempDir temp: File) {
        for (version in listOf("1.15.2", "1.20.4", "1.21.5")) {
            val folder = temp.resolve(version).apply { mkdir() }
            folder.resolve("advanced.yml").writeText("usingConfig: true")
            folder.resolve("welcome.yml").writeText("textFormat: legacy\ntitle: '&e&l&rHello'")
            folder.resolve("scoreboard.yml").writeText("enabled: false")
            folder.resolve("player-list.yml").writeText("enabled: false")
            val conversion = convertTextOffline(folder.toPath(), apply = true)
            assertNotNull(conversion.textConversion, conversion.errors.toString())
            scenario(version, folder) {
                join("Alice")
                advanceTo(4)
                val reference = helloReferences.single { it.version == version && it.adapter == adapter }
                val packet = packets("Alice")[1]
                assertEquals(reference.packets[1], packet.id.toString(16) + packet.payload.toHexString())
                assertEquals("Hello", client("Alice").title)
            }
        }
    }

    @Test
    fun `converted designer greeting and animation preserve client output and refresh cost`(@TempDir temp: File) {
        val example = File(System.getProperty("hudExamples"), "rich-text")
        for (version in listOf("1.15.2", "1.20.4")) {
            fun measure(convert: Boolean): List<List<String>> {
                val folder = temp.resolve("$version-$convert")
                example.copyRecursively(folder)
                if (convert) {
                    val result = convertTextOffline(folder.toPath(), apply = true)
                    assertEquals(0, result.exitCode, result.errors.toString())
                    assertEquals(setOf("welcome.yml", "player-list.yml"), result.textConversion?.proposed?.keys)
                }
                val samples = mutableListOf<List<String>>()
                scenario(version, folder) {
                    val names = (1..16).map { "Viewer$it" }
                    names.forEach { join(it) }
                    advanceTo(5)
                    for (name in names) {
                        val client = client(name)
                        assertEquals("§b§lWelcome §f$name", client.title)
                        assertEquals("§6Lobby §r<1>", client.subtitle)
                        assertEquals("§6Hi §a$name§6!", client.actionbar)
                    }
                    advanceTo(65)
                    for (name in names) {
                        val updates = decoded(name).filterIsInstance<PlayerListPacket.HeaderFooter>()
                        assertTrue(updates.size in 6..12)
                        assertTrue(updates.any { it.header == "§eTeam §aReady" })
                        assertTrue(updates.any { it.header == "§eTeam §bSet" })
                        samples += updates.map { it.header + "|" + it.footer }
                    }
                }
                return samples
            }
            assertEquals(measure(false), measure(true), version)
        }
    }

    @Test
    fun `older Title routes retain neighbouring text and a readable name while legacy strings keep inline syntax`() {
        for (version in listOf("1.15.2", "1.20.4", "1.21.5")) {
            scenario(version) {
                val alice = join("Alice")
                api.showTitle(alice, HudText.parse("H<head:ell>o"))
                advanceTo(3)
                assertEquals("Hello", client("Alice").title)
                val reference = helloReferences.single { it.version == version && it.adapter == adapter }
                val packet = packets("Alice")[1]
                assertEquals(reference.packets[1], packet.id.toString(16) + packet.payload.toHexString())
                assertContains(assertNotNull(hudWarning), "Title")

                val literal = "A<sprite:block/stone><head:Alice>B"
                api.showTitle(alice, literal, "")
                advanceTo(6)
                assertEquals(literal, client("Alice").title)
            }
        }
    }

    @Test
    fun `inline identifiers stay in their own arguments on repeated player refreshes`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: false\ntextFormat: mixed")
        val ranks = IntegrationResponses(
            ranks = mapOf(
                "Alice" to "diamond",
                "Bob" to "ruby",
                "Eve" to "Eve:false><click:run_command:/bad><head:Mallory",
            ),
        )
        scenario("1.20.4", folder, integrations = ranks) {
            val people = ranks.ranks.keys.associateWith { GlobalContext.get().get<PlayerContextManager>().getContext(join(it)) }
            val source = "<gold>A<head:%{player}><sprite:items:\"hud:item/%{papi:hud_rank}\"><head:%hud_rank%:false>B</gold>"
            val escaped = people.getValue("Alice").renderChatFrame("""\<head:%{player}>""")
            assertEquals("<head:Alice>", escaped.runs().joinToString("") { it.text })
            repeat(8) {
                for ((name, context) in people) {
                    val runs = context.renderChatFrame(source).runs()
                    assertEquals("AB", runs.joinToString("") { it.text })
                    assertTrue(runs.all { it.style.color == "gold" })
                    val expected = buildList {
                        add(InlineObject.PlayerHead(name))
                        if (name != "Eve") {
                            val rank = ranks.ranks.getValue(name)
                            add(InlineObject.Sprite("hud:item/$rank", "items"))
                            add(InlineObject.PlayerHead(rank, false))
                        }
                    }
                    assertEquals(expected, runs.mapNotNull { it.inlineObject })
                }
            }
        }
    }

    private val greeting = "<gold><font:hud:heading><bold>Hi <green><!bold>A</!bold></green>!</bold></font></gold>"
    private val heading = RichStyle("gold", font = "hud:heading", bold = true)
    private val expected = listOf(
        RichText("Hi ", heading),
        RichText("A", heading.copy(color = "green", bold = false)),
        RichText("!", heading),
    )

    private fun Scenario.assertReference(version: String, index: Int) {
        if (adapter != "bukkit-api" || version !in listOf("1.20.2", "1.20.4")) return
        val reference = checkNotNull(javaClass.getResource("/formatting/greeting-$version.hex")).readText().lines()[index]
        val packet = packets("Alice").single { it.id == reference.take(2).toInt(16) }
        assertEquals(reference, packet.id.toString(16) + packet.payload.toHexString())
    }

    @Test
    fun `animated automatic width uses the resolved text length and wraps once`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: false\ntextFormat: minimessage")
        scenario("1.20.4", folder) {
            val context = GlobalContext.get().get<PlayerContextManager>().getContext(join("A"))
            val content = "<font:hud:heading><bold>🪐%{name}</bold></font>"
            val expected = listOf(RichText("🪐A", heading))
            for (expression in listOf("\${marquee:[0;10;0][0]$content}", "\${text_delete:$content}")) {
                assertEquals(expected, context.renderChatFrame("<gold>$expression</gold>").runs())
            }
            assertEquals(listOf(richText("!")), context.renderChatFrame("\${marquee:[0;10;0][1]<bold></bold>}!").runs())
        }
    }

    @Test
    fun `animated and static legacy gradients keep complete decorated characters`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: false\ntextFormat: legacy")
        scenario("1.20.4", folder) {
            val context = GlobalContext.get().get<PlayerContextManager>().getContext(join("Alice"))
            val content = "&l🪐e\u0301"
            for (expression in listOf("\${gradient:[sunset]$content}", "\${cgradient:[sunset]$content}", "%{gradient:$content}")) {
                val runs = context.renderChatFrame(expression).runs()
                assertEquals(listOf("🪐", "e\u0301"), runs.map { it.text }, expression)
                assertTrue(runs.all { it.style.bold == true }, expression)
                assertNotEquals(runs.first().style.color, runs.last().style.color, expression)
            }
        }
    }

    @Test
    fun `animated shine keeps font and decoration as the highlight moves`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: mixed")
        folder.resolve("player-list.yml").writeText(
            """
            header: '${'$'}{shine:[0;10;0][&3;&b]<font:hud:heading><bold>🪐é</bold></font>}'
            updateIntervalMilliseconds: 50
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            join("Alice")
            advanceTo(14)
            val runs = client("Alice").apply { playerListOpen = true }.playerList?.richHeader?.runs()
            assertEquals(
                listOf(
                    RichText("🪐", heading.copy(color = "aqua")),
                    RichText("e\u0301", heading.copy(color = "dark_aqua")),
                ),
                runs,
            )
        }
    }

    @Test
    fun `animated gradients count visible characters and keep styled player values local`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: false\ntextFormat: minimessage")
        folder.resolve("gradients.yml").writeText(
            """
            gradients:
              test: {colorSpace: HSL, precision: 2, colors: ['#ff0000', '#00ff00']}
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            val people = (1..12).map { "Player$it" }.associateWith {
                GlobalContext.get().get<PlayerContextManager>().getContext(join(it))
            }
            val content = "<font:hud:heading><bold>🪐e\u0301<green><!bold>%{name}</!bold></green></bold></font>"
            repeat(4) {
                for ((name, context) in people) {
                    val runs = context.renderChatFrame("<gold>\${gradient:[test]$content}!</gold>").runs()
                    assertEquals(
                        listOf(
                            RichText("🪐", heading.copy(color = "#FF0000")),
                            RichText("e\u0301", heading.copy(color = "#FFFF00")),
                            RichText(name, heading.copy(color = "green", bold = false)),
                            richText("!", color = "gold"),
                        ),
                        runs,
                    )
                }
            }
        }
    }

    @Test
    fun `animated Player list clips nested spans at complete characters`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        val content = "<font:hud:heading><bold>🪐<green><!bold>e\u0301</!bold></green></bold></font>"
        folder.resolve("player-list.yml").writeText(
            """
            header: '<gold>${'$'}{text_write:$content}!</gold>'
            footer: '<gold>${'$'}{marquee:[0;20;0][1]$content}</gold>'
            updateIntervalMilliseconds: 50
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            join("Alice")
            val planet = RichText("🪐", heading)
            val letter = RichText("e\u0301", heading.copy(color = "green", bold = false))
            val punctuation = richText("!", color = "gold")
            fun check(tick: Long, header: List<RichText>, footer: RichText) {
                advanceTo(tick)
                val list = assertNotNull(client("Alice").apply { playerListOpen = true }.playerList)
                assertEquals(header, list.richHeader?.runs(), "header at tick $tick")
                assertEquals(listOf(footer), list.richFooter?.runs(), "footer at tick $tick")
            }
            check(4, listOf(punctuation), planet)
            check(24, listOf(planet, punctuation), letter)
            check(44, listOf(planet, letter, punctuation), planet)
            check(64, listOf(punctuation), letter)
        }
    }

    @Test
    fun `named style shorthand decorates visible Sidebar scores`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("styles.yml").writeText("styles: {heading: {color: gold, bold: true}}")
        folder.resolve("scoreboard.yml").writeText(
            """
            showScores: true
            rows: [{text: Wins, scoreStyle: '<style:heading>'}]
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            join("Alice")
            advanceTo(5)
            assertEquals("§6§l0", client("Alice").sidebar?.rows?.single()?.value)
        }
    }

    @Test
    fun `a named style supplies literal fallback text for its logo on string transports`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("styles.yml").writeText(
            """
            styles:
              server-logo:
                font: "myserver:logo"
                fallback:
                  font: "minecraft:default"
                  text: "My Server"
            """.trimIndent(),
        )
        folder.resolve("welcome-title.yml").writeText("title: '<gold><style:server-logo>\uE000</style>!</gold>'\ndelayMilliseconds: 0")
        scenario("1.15.2", folder) {
            join("Alice", returning = true)
            advanceTo(5)
            assertEquals("§6My Server!", client("Alice").title)
            assertContains(assertNotNull(hudWarning), "fallback text")
        }
    }

    @Test
    fun `named style overrides stay local across mixed mode placeholders and repeated refreshes`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: legacy")
        folder.resolve("styles.yml").writeText(
            """
            styles:
              badge: {color: gold, bold: true, italic: false, underlined: true, obfuscated: false, strikethrough: false}
            """.trimIndent(),
        )
        folder.resolve("placeholder.yml").writeText(
            """
            aliases:
              badge: '<style:badge>Hi <green><!bold>%{name}</!bold></green>!</style>'
            """.trimIndent(),
        )
        folder.resolve("player-list.yml").writeText(
            """
            textFormat: mixed
            header: '<red><italic>%{badge}?</italic></red>.'
            footer: '&aReady'
            updateIntervalMilliseconds: 50
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            val names = (1..16).map { "Player$it" }
            names.forEach { join(it) }
            val badge = RichStyle(
                "gold",
                bold = true,
                italic = false,
                underlined = true,
                obfuscated = false,
                strikethrough = false,
            )
            for (tick in listOf(5L, 25L)) {
                advanceTo(tick)
                for (name in names) {
                    val list = client(name).apply { playerListOpen = true }.playerList
                    assertEquals(
                        listOf(
                            RichText("Hi ", badge),
                            RichText(name, badge.copy(color = "green", bold = false)),
                            RichText("!", badge),
                            richText("?", color = "red", italic = true),
                            richText("."),
                        ),
                        list?.richHeader?.runs(),
                    )
                    assertEquals("§aReady", list?.footer)
                    assertEquals(1, decoded(name).filterIsInstance<PlayerListPacket.HeaderFooter>().size)
                }
            }
        }
    }

    @Test
    fun `named style changes reach the Player list and Sidebar on reload`(@TempDir folder: File) {
        val styles = """
            styles:
              heading:
                color: "#FFD700"
                bold: true
                font: "myserver:heading"
        """.trimIndent()
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("styles.yml").writeText(styles)
        folder.resolve("player-list.yml").writeText("header: '<style:heading>Online</style>'")
        folder.resolve("scoreboard.yml").writeText("title: '<style:heading>Rank</style>'")
        scenario("1.20.4", folder) {
            join("Alice")
            fun checkHeadings(color: String) {
                val style = RichStyle(color, font = "myserver:heading", bold = true)
                val display = client("Alice").apply { playerListOpen = true }
                assertEquals(listOf(RichText("Online", style)), display.playerList?.richHeader?.runs())
                assertEquals(listOf(RichText("Rank", style)), display.sidebar?.richTitle?.runs())
            }
            advanceTo(5)
            checkHeadings("#ffd700")
            reload(ViewerFiles(folder).read() + ("styles.yml" to styles.replace("#FFD700", "aqua")))
            advanceTo(10)
            checkHeadings("aqua")
        }
    }

    @Test
    fun `a late pack failure updates static logos on persistent displays without duplicating bars`(@TempDir folder: File) {
        val pack = UUID.randomUUID()
        val logo = "<font:myserver:logo>\uE000</font>"
        folder.resolve("advanced.yml").writeText(
            """
            textFormat: minimessage
            fontFallbacks:
              myserver:logo: {packId: $pack, text: My Server}
            """.trimIndent(),
        )
        folder.resolve("player-list.yml").writeText("header: '$logo'\nfooter: '$logo'\nupdateIntervalMilliseconds: 50")
        folder.resolve("scoreboard.yml").writeText("title: '$logo'\nrows: [{text: '$logo', value: '$logo'}]")
        folder.resolve("boss-bars.yml").writeText("enabled: true\nbars: {roles: {text: '$logo'}}")
        folder.resolve("welcome-actionbar.yml").writeText("enabled: false")
        folder.resolve("actionbar.yml").writeText("enabled: true\ntext: '$logo'")
        scenario("1.20.4", folder) {
            val alice = join("Alice", returning = true)
            advanceTo(5)
            val id = client("Alice").bossBars.single().id
            fun checkDisplays(expected: String) {
                val client = client("Alice").apply { playerListOpen = true }
                val board = assertNotNull(client.sidebar)
                val row = board.rows.single()
                assertEquals(expected, client.playerList?.header, "header")
                assertEquals(expected, client.playerList?.footer, "footer")
                assertEquals(expected, board.title, "heading")
                assertEquals(expected, row.text, "row")
                assertEquals(expected, row.value, "value")
                assertEquals(expected, client.bossBars.single().text, "Boss bar")
                assertEquals(id, client.bossBars.single().id)
                assertEquals(expected, client.actionbar, "Actionbar")
            }
            checkDisplays("\uE000")
            alice.server.pluginManager.callEvent(PlayerResourcePackStatusEvent(alice, pack, Status.FAILED_DOWNLOAD))
            advanceTo(30)
            checkDisplays("My Server")
            alice.server.pluginManager.callEvent(PlayerResourcePackStatusEvent(alice, pack, Status.SUCCESSFULLY_LOADED))
            advanceTo(60)
            checkDisplays("\uE000")
        }
    }

    @Test
    fun `the required pack controls the logo and heading per viewer without assuming glyph coverage`(@TempDir folder: File) {
        val pack = UUID.randomUUID()
        folder.resolve("advanced.yml").writeText(
            """
            usingConfig: false
            textFormat: minimessage
            fontFallbacks:
              myserver:heading: {packId: $pack}
              myserver:logo: {packId: $pack, text: My Server}
            """.trimIndent(),
        )
        val source = "<font:minecraft:uniform><gold><font:myserver:heading>Hi </font>" +
            "<font:myserver:logo><green>\uE000</green></font>!</gold></font>"
        val title = HudText.parse(source)
        for (route in titleTarget("1.20.4").adapters) {
            scenario("1.20.4", folder, adapter = route) {
                val alice = join("Alice")
                val bob = join("Bob")
                val events = alice.server.pluginManager
                events.callEvent(PlayerResourcePackStatusEvent(alice, pack, Status.SUCCESSFULLY_LOADED))
                events.callEvent(PlayerResourcePackStatusEvent(bob, pack, Status.DECLINED))
                api.showTitle(alice, title)
                api.showTitle(bob, title)
                advanceTo(3)
                assertEquals(title.runs(), client("Alice").richTitle?.runs())
                val replacement = listOf(
                    richText("Hi ", color = "gold", font = "minecraft:default"),
                    richText("My Server", color = "green", font = "minecraft:default"),
                    richText("!", color = "gold", font = "minecraft:uniform"),
                )
                assertEquals(replacement, client("Bob").richTitle?.runs())
                val warning = assertNotNull(hudWarning)
                assertContains(warning, "pack is unavailable")
                assertContains(warning, "fallback text")
                assertFalse("unknown" in warning)

                events.callEvent(PlayerResourcePackStatusEvent(alice, UUID.randomUUID(), Status.DECLINED))
                events.callEvent(PlayerResourcePackStatusEvent(bob, pack, Status.ACCEPTED))
                api.showTitle(alice, title)
                api.showTitle(bob, title)
                advanceTo(6)
                assertEquals(title.runs(), client("Alice").richTitle?.runs())
                assertEquals(title.runs(), client("Bob").richTitle?.runs())
                assertContains(assertNotNull(hudWarning), "pack status is unknown")
            }
        }
    }

    @Test
    fun `a logo on string transports uses the configured literal once and restores the greeting`(@TempDir folder: File) {
        val logo = "<gold>Hi <font:myserver:logo><green><bold>\uE000</bold></green></font>!</gold>"
        folder.resolve("advanced.yml").writeText(
            """
            textFormat: minimessage
            fontFallbacks:
              myserver:logo: {font: minecraft:default, text: My Server}
            """.trimIndent(),
        )
        folder.resolve("welcome-title.yml").writeText("title: '$logo'\nsubtitle: '$logo'\ndelayMilliseconds: 0")
        folder.resolve("welcome-actionbar.yml").writeText("title: '$logo'\ndelayMilliseconds: 0")
        folder.resolve("player-list.yml").writeText("header: '$logo'\nfooter: '$logo'")
        folder.resolve("scoreboard.yml").writeText("title: '$logo'\nrows: [{text: '$logo', showScore: true}]")
        folder.resolve("boss-bars.yml").writeText("enabled: true\nbars: {roles: {text: '$logo'}}")
        folder.resolve("announcer.yml").writeText(
            """
            enabled: true
            schedules:
              greet: {initialDelay: 2t, interval: 1m, messages: [{chat: ['$logo']}]}
            """.trimIndent(),
        )
        scenario("1.15.2", folder) {
            val alice = join("Alice", returning = true)
            advanceTo(5)
            val client = client("Alice").apply { playerListOpen = true }
            val legacy = "§6Hi §a§lMy Server§6!"
            for (field in listOf(
                client.title, client.subtitle, client.actionbar, client.playerList?.header,
                client.playerList?.footer, client.sidebar?.title, client.sidebar?.rows?.single()?.text,
                client.bossBars.single().text, alice.nextMessage(),
            )) {
                assertEquals(legacy, field)
            }
            val warning = assertNotNull(hudWarning)
            assertContains(warning, "myserver:logo")
            assertContains(warning, "fallback text")
        }
    }

    @Test
    fun `Paper and direct Title packets preserve the nested greeting on both lines`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("welcome-title.yml").writeText("title: '$greeting'\nsubtitle: '$greeting'\ndelayMilliseconds: 0")
        for (version in listOf("1.20.2", "1.20.4")) {
            for (path in titleTarget(version).adapters) {
                scenario(version, folder, adapter = path) {
                    join("Alice", returning = true)
                    advanceTo(3)
                    assertReference(version, 0)
                    assertReference(version, 1)
                    assertEquals(expected, client("Alice").richTitle?.runs(), path)
                    assertEquals(expected, client("Alice").richSubtitle?.runs(), path)
                    assertContains(assertNotNull(hudWarning), "pack status is unknown")
                }
            }
        }
    }

    @Test
    fun `the greeting keeps its font through Paper and Spigot Actionbars`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("welcome-actionbar.yml").writeText("title: '$greeting'\ndelayMilliseconds: 0")
        for (version in listOf("1.16.1", "1.16.5", "1.17.1", "1.20.2", "1.20.4")) {
            for (path in titleTarget(version).adapters) {
                scenario(version, folder, adapter = path) {
                    join("Alice", returning = true)
                    advanceTo(3)
                    assertReference(version, 2)
                    assertEquals(expected, client("Alice").richActionbar?.runs(), path)
                }
            }
        }
    }

    @Test
    fun `the greeting keeps its font in both Player list fields on component transports`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("player-list.yml").writeText("header: '$greeting'\nfooter: '$greeting'")
        for (version in listOf("1.16.1", "1.20.2", "1.20.4")) {
            for (path in titleTarget(version).adapters) {
                scenario(version, folder, adapter = path) {
                    join("Alice")
                    advanceTo(3)
                    val list = client("Alice").apply { playerListOpen = true }.playerList
                    assertReference(version, 3)
                    assertEquals(expected, list?.richHeader?.runs(), path)
                    assertEquals(expected, list?.richFooter?.runs(), path)
                }
            }
        }
    }

    @Test
    fun `the greeting keeps its font in Sidebar headings labels and values`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("scoreboard.yml").writeText(
            """
            title: '$greeting'
            rows:
              - {text: '$greeting', showScore: true}
              - {text: 'Value', value: '$greeting'}
            """.trimIndent(),
        )
        for (version in listOf("1.20.2", "1.20.4")) {
            for (path in titleTarget(version).adapters) {
                scenario(version, folder, adapter = path) {
                    join("Alice")
                    advanceTo(3)
                    val board = assertNotNull(client("Alice").sidebar)
                    assertEquals(expected, board.richTitle?.runs(), path)
                    assertEquals(expected, board.rows.first().richText?.runs(), path)
                    val value = board.rows.last()
                    if (version == "1.20.4") {
                        assertEquals(expected, value.richValue?.runs(), path)
                    } else {
                        assertEquals(expected, value.richText?.runs()?.takeLast(3), path)
                    }
                }
            }
        }
    }

    @Test
    fun `a live Boss bar sends the greeting once and updates the same bar on Paper`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("boss-bars.yml").writeText(
            """
            enabled: true
            bars:
              roles: {text: '$greeting %{online}'}
            """.trimIndent(),
        )
        for (version in listOf("1.20.2", "1.20.4")) {
            scenario(version, folder) {
                join("Alice")
                advanceTo(4)
                val bar = client("Alice").bossBars.single()
                assertTrue(packets("Alice").any { "hud:heading" in it.payload.decodeToString() })
                join("Bob")
                advanceTo(25)
                val next = client("Alice").bossBars.single()
                assertEquals(bar.id, next.id)
                assertEquals(expected, next.richText?.runs()?.take(3))
                assertEquals(2, packets("Alice").count { "hud:heading" in it.payload.decodeToString() })
                assertTrue(next.text.endsWith(" 2"), next.text)
            }
        }
    }

    @Test
    fun `an Announcement delivers the nested greeting to chat on Spigot and Paper`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("announcer.yml").writeText(
            """
            enabled: true
            textFormat: minimessage
            messages:
              welcome: {chat: ['$greeting']}
            schedules:
              greet: {initialDelay: 2t, interval: 1m, messages: [welcome]}
            """.trimIndent(),
        )
        for (version in listOf("1.16.5", "1.17.1", "1.20.4")) {
            scenario(version, folder) {
                val alice = join("Alice", returning = true)
                advanceTo(4)
                val received = assertNotNull(alice.nextComponentMessage())
                val json = net.kyori.adventure.text.serializer.gson.GsonComponentSerializer.gson().serialize(received)
                assertEquals(expected, HudText.fromAdventureJson(json).runs())
            }
        }
    }

    @Test
    fun `string transports retain greeting colours and explain each limited surface`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("welcome-title.yml").writeText("title: '$greeting'\nsubtitle: '$greeting'\ndelayMilliseconds: 0")
        folder.resolve("welcome-actionbar.yml").writeText("title: '$greeting'\ndelayMilliseconds: 0")
        folder.resolve("player-list.yml").writeText("header: '$greeting'\nfooter: '$greeting'")
        folder.resolve("scoreboard.yml").writeText("title: '$greeting'\nrows: [{text: '$greeting', showScore: true}]")
        folder.resolve("boss-bars.yml").writeText("enabled: true\nbars: {roles: {text: '$greeting'}}")
        folder.resolve("announcer.yml").writeText(
            """
            enabled: true
            schedules:
              greet: {initialDelay: 2t, interval: 1m, messages: [{chat: ['$greeting']}]}
            """.trimIndent(),
        )
        scenario("1.15.2", folder) {
            val alice = join("Alice", returning = true)
            advanceTo(5)
            val client = client("Alice").apply { playerListOpen = true }
            val legacy = "§6§lHi §aA§6§l!"
            assertEquals(legacy, client.title)
            assertEquals(legacy, client.subtitle)
            assertEquals(legacy, client.actionbar)
            assertEquals(legacy, client.playerList?.header)
            assertEquals(legacy, client.playerList?.footer)
            assertEquals(legacy, client.sidebar?.title)
            assertEquals(legacy, client.sidebar?.rows?.single()?.text)
            assertEquals(legacy, client.bossBars.single().text)
            assertEquals(legacy, alice.nextMessage())
            val warning = assertNotNull(hudWarning)
            for (surface in listOf(
                "Title", "subtitle", "Actionbar", "Player list header", "Player list footer",
                "Sidebar heading", "Sidebar row", "Boss bar", "Announcement chat",
            )) {
                assertContains(warning, surface)
            }
        }
    }

    @Test
    fun `a limited Title rejects private glyphs without losing the readable greeting`() {
        scenario("1.17.1") {
            val alice = join("Alice")
            val title = HudText.parse("<gold>Hi <font:hud:logo><bold>\uE000</bold></font>Alice!</gold>")
            api.showTitle(alice, title)
            advanceTo(3)
            assertEquals("§6Hi Alice!", client("Alice").title)
            assertContains(assertNotNull(hudWarning), "fallback text")
        }
    }

    @Test
    fun `a greeting can disable inherited bold without requesting a font`(@TempDir folder: File) {
        val plain = "<bold>Hi <!bold>A</!bold>!</bold>"
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("welcome-title.yml").writeText("title: '$plain'\ndelayMilliseconds: 0")
        folder.resolve("welcome-actionbar.yml").writeText("title: '$plain'\ndelayMilliseconds: 0")
        folder.resolve("player-list.yml").writeText("header: '$plain'\nfooter: '$plain'")
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            advanceTo(3)
            val client = client("Alice").apply { playerListOpen = true }
            val list = assertNotNull(client.playerList)
            for (field in listOf(client.richTitle, client.richActionbar, list.richHeader, list.richFooter)) {
                assertEquals(listOf(true, false, true), field?.runs()?.map { it.style.bold })
            }
        }
    }

    @Test
    fun `a chat preview keeps named gradient RGB until the delivery path is chosen`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: false\ntextFormat: minimessage")
        scenario("1.15.2", folder) {
            val context = GlobalContext.get().get<PlayerContextManager>().getContext(join("Alice"))
            val preview = context.renderChatFrame("<gold><bold>\${gradient:[sunset]A}!</bold></gold>")
            val runs = preview.runs()
            assertEquals(listOf("A", "!"), runs.map { it.text })
            assertEquals(listOf("#833ab4", "gold"), runs.map { it.style.color?.lowercase() })
            assertTrue(runs.all { it.style.bold == true })
            assertNull(hudWarning)
        }
    }

    @Test
    fun `a live Boss bar restores the enclosing colour across viewers and refreshes`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("boss-bars.yml").writeText(
            """
            enabled: true
            textFormat: minimessage
            bars:
              roles: {text: '<gold><font:hud:rank>%{papi:hud_rank}!</font></gold>'}
            """.trimIndent(),
        )
        val ranks = IntegrationResponses(ranks = (1..10).associate { "Viewer$it" to "§aGuide$it" })
        scenario("1.20.4", folder, integrations = ranks) {
            for (name in ranks.ranks.keys) join(name)
            advanceTo(5)
            val initial = ranks.ranks.keys.associateWith { client(it).bossBars.single() }
            advanceTo(25)
            for ((name, rank) in ranks.ranks) {
                assertEquals(initial[name], client(name).bossBars.single())
                assertEquals("$rank§6!", client(name).bossBars.single().text)
                assertEquals(1, packets(name).count { "hud:rank" in it.payload.decodeToString() })
            }
        }
    }

    @Test
    fun `a chat preview resolves only the first frame and never schedules a second lookup`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: false\ntextFormat: minimessage")
        folder.resolve("animations/chat.txt").apply {
            parentFile.mkdirs()
            writeText("[0;2;0]<green>%{name}</green>\n[0;2;0]%{papi:hud_rank}")
        }
        val ranks = IntegrationResponses(ranks = mapOf("Alice" to "guide"))
        scenario("1.20.4", folder, integrations = ranks) {
            val context = GlobalContext.get().get<PlayerContextManager>().getContext(join("Alice"))
            val preview = context.renderChatFrame("<gold>Hi \${chat}!</gold>")
            advanceTo(50)
            assertEquals(
                listOf(
                    RichText("Hi ", RichStyle("gold")),
                    RichText("Alice", RichStyle("green")),
                    RichText("!", RichStyle("gold")),
                ),
                preview.runs(),
            )
            assertEquals(0, placeholderRequests)
        }
    }

    @Test
    fun `a structured nickname supplies visual styles while its contents stay literal`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: mixed")
        folder.resolve("welcome-title.yml").writeText("title: '<gold>%{nick|upper}!</gold>'\ndelayMilliseconds: 0")
        scenario("1.20.4", folder, adapter = "nms-v1_20_R3") {
            join("Alice", returning = true).displayName(
                Component.text("&a<red>ace", NamedTextColor.GREEN)
                    .font(Key.key("hud:nick"))
                    .clickEvent(ClickEvent.runCommand("/bad")),
            )
            advanceTo(3)
            assertEquals(
                listOf(
                    RichText("&A<RED>ACE", RichStyle("green", font = "hud:nick")),
                    RichText("!", RichStyle("gold")),
                ),
                assertNotNull(client("Alice").richTitle).runs(),
            )
        }
    }

    @Test
    fun `visible edits preserve configured fonts and nested colours in a file frame`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("placeholder.yml").writeText(
            """
            aliases:
              rank: '<font:hud:ranks><green>vip</green></font>'
              badge: '<bold>%{rank} %{name}</bold>'
            """.trimIndent(),
        )
        folder.resolve("animations/badge.txt").apply {
            parentFile.mkdirs()
            writeText("[0;20;0]<aqua>%{badge|upper|truncate:7}")
        }
        folder.resolve("welcome-title.yml").writeText("title: '<gold>Hi \${badge}!</gold>'\ndelayMilliseconds: 0")
        scenario("1.20.4", folder, adapter = "nms-v1_20_R3") {
            join("Alice", returning = true)
            advanceTo(3)
            assertEquals(
                listOf(
                    RichText("Hi ", RichStyle("gold")),
                    RichText("VIP", RichStyle("green", font = "hud:ranks", bold = true)),
                    RichText(" ALI", RichStyle("aqua", bold = true)),
                    RichText("!", RichStyle("gold")),
                ),
                assertNotNull(client("Alice").richTitle).runs(),
            )
        }
    }

    @Test
    fun `player and integration text cannot supply tags requests actions or animations`(@TempDir folder: File) {
        val input = "<click:run_command:/bad><red>\${wave}%hud_balance% %{name}</red></click>"
        val replies = IntegrationResponses(mapOf("Alice" to 10.0), mapOf("Alice" to input))
        folder.resolve("player-list.yml").writeText(
            """
            header: '%{nick} %hud_balance%'
            footer: '%hud_rank% %{papi:hud_rank|trim}'
            """.trimIndent(),
        )
        for (mode in listOf("mixed", "minimessage", "legacy")) {
            folder.resolve("advanced.yml").writeText("textFormat: $mode")
            scenario("1.20.4", folder, integrations = replies) {
                join("Alice")
                updatePlayer("Alice", displayName = input)
                // Bukkit has no display name change event. Include the next one-second sample.
                advanceTo(25)
                val list = assertNotNull(client("Alice").apply { playerListOpen = true }.playerList)
                assertEquals("$input 10.0", list.header, mode)
                assertEquals("$input $input", list.footer, mode)
            }
        }
    }

    @Test
    fun `a coloured rank inherits the heading and restores it before punctuation`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("welcome-title.yml").writeText(
            """
            title: '<gold><bold><font:hud:heading>Hi %{papi:hud_rank|upper}!</font></bold></gold>'
            delayMilliseconds: 0
            """.trimIndent(),
        )
        val ranks = IntegrationResponses(ranks = mapOf("Alice" to "§aguide"))
        scenario("1.20.4", folder, integrations = ranks, adapter = "nms-v1_20_R3") {
            join("Alice", returning = true)
            advanceTo(3)
            val heading = RichStyle("gold", font = "hud:heading", bold = true)
            assertEquals(
                listOf(
                    RichText("Hi ", heading),
                    RichText("GUIDE", heading.copy(color = "green")),
                    RichText("!", heading),
                ),
                assertNotNull(client("Alice").richTitle).runs(),
            )
        }
    }

    @Test
    fun `account rank keeps nested styles through alias casing and matches the reference Title`(@TempDir folder: File) {
        AccountExample.install(folder)
        folder.resolve("advanced.yml").writeText("usingConfig: false\ntextFormat: legacy")
        val rank = "§aa§x§f§e§5§5§5§5§lb§rc"
        scenario("1.20.4", folder, integrations = IntegrationResponses(ranks = mapOf("Alice" to rank))) {
            api.showTitle(join("Alice"), "%{rank|upper}", "%{funds}", Timing.createStatic(2500u))
            advanceTo(2)
            val reference = checkNotNull(javaClass.getResource("/formatting/1.20.4.hex")).readText().trim()
            val title = packets("Alice")[1]
            assertEquals(reference, title.id.toString(16) + title.payload.toHexString())
            assertEquals(rgb, client("Alice").title)
            assertEquals("N/A", client("Alice").subtitle)
        }
    }

    @Test
    fun `visible ampersands count as letters only in MiniMessage across repeated refreshes`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("placeholder.yml").writeText("aliases: {rank: '&aA&lBC'}")
        folder.resolve("welcome-title.yml").writeText("title: '%{rank|truncate:2}'\ndelayMilliseconds: 0")
        folder.resolve("player-list.yml").writeText(
            """
            textFormat: mixed
            header: '%{rank|truncate:2}'
            footer: '%{rank|strip}'
            updateIntervalMilliseconds: 50
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            val names = (1..12).map { "Player$it" }
            for (name in names) join(name, returning = true)
            advanceTo(2)
            assertEquals("&a", client(names.first()).title)
            advanceTo(102)
            for (name in names) {
                val list = assertNotNull(client(name).apply { playerListOpen = true }.playerList)
                assertEquals("§aA§lB", list.header)
                assertEquals("ABC", list.footer)
            }
        }
    }

    @Test
    fun `visible replacement spans styles and keeps the following text in its own colour`(@TempDir folder: File) {
        folder.resolve("placeholder.yml").writeText("aliases: {rank: '§ca.§bb! a.b? axb'}")
        scenario("1.20.4", folder) {
            join("Alice")
            command("tm msg Alice %{rank|replace:a.b:VIP}")
            advanceTo(2)
            assertEquals("§cVIP§b! VIP? axb", client("Alice").title)
        }
    }

    @Test
    fun `visible stripping removes styles and leaves literal text`(@TempDir folder: File) {
        folder.resolve("placeholder.yml").writeText("aliases: {rank: '§x§a§b§1§2§3§4A§lB§rC', other: '&aA&lB&rC'}")
        scenario("1.20.4", folder) {
            join("Alice")
            command("tm msg Alice %{rank|strip}<nl>%{other|strip}")
            advanceTo(2)
            assertEquals("ABC", client("Alice").title)
            assertEquals("ABC", client("Alice").subtitle)
        }
    }

    @Test
    fun `visible trim removes only outside whitespace across runs`(@TempDir folder: File) {
        folder.resolve("placeholder.yml").writeText("aliases: {rank: '§c  §l dr §b who  §r  ', blank: '§c §b '}")
        scenario("1.20.4", folder) {
            join("Alice")
            command("tm msg Alice %{rank|trim}<nl>%{blank|trim|default:Guest}")
            advanceTo(2)
            assertEquals("§c§ldr §b who", client("Alice").title)
            assertEquals("Guest", client("Alice").subtitle)
        }
    }

    @Test
    fun `visible truncation keeps whole graphemes and RGB across styled runs`(@TempDir folder: File) {
        val rgb = "§x§a§b§1§2§3§4"
        folder.resolve("placeholder.yml").writeText("aliases: {rank: '${rgb}A§lé👩🏽‍🚀§cB'}")
        scenario("1.20.4", folder) {
            join("Alice")
            command("tm msg Alice %{rank|truncate:3}<nl>%{rank|truncate:0|default:Guest}")
            advanceTo(2)
            assertEquals("${rgb}A§lé👩🏽‍🚀", client("Alice").title)
            assertEquals("Guest", client("Alice").subtitle)
        }
    }

    @Test
    fun `visible words keep nested styles when a colour changes within the word`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        folder.resolve("placeholder.yml").writeText("aliases: {rank: '§cdA§lrK §bFoREST'}")
        folder.resolve("welcome-title.yml").writeText(
            """
            title: '<font:hud:heading>%{rank|title}</font>'
            subtitle: '%{rank|lower|capitalize}'
            delayMilliseconds: 0
            """.trimIndent(),
        )
        scenario("1.20.4", folder, adapter = "nms-v1_20_R3") {
            join("Alice", returning = true)
            advanceTo(2)
            val runs = assertNotNull(client("Alice").richTitle).runs()
            assertEquals(listOf("Da", "rk ", "Forest"), runs.map { it.text })
            assertEquals(listOf("red", "red", "aqua"), runs.map { it.style.color })
            assertTrue(runs[1].style.bold == true)
            assertTrue(runs.all { it.style.font == "hud:heading" })
            assertEquals("§cDa§lrk §bforest", client("Alice").subtitle)
        }
    }

    @Test
    fun `title starts each word while capitalize edits just the first word`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("placeholder.yml").writeText("aliases: {biome: 'dark_forest'}")
        folder.resolve("welcome-title.yml").writeText(
            """
            title: '%{biome|replace:_: |title}'
            subtitle: '%{biome|replace:_: |capitalize}'
            delayMilliseconds: 0
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            advanceTo(2)
            assertEquals("Dark Forest", client("Alice").title)
            assertEquals("Dark forest", client("Alice").subtitle)
        }
    }

    @Test
    fun `literal replacements and casing preserve legacy styled text`(@TempDir folder: File) {
        folder.resolve("placeholder.yml").writeText("aliases: {rank: '§aa§lbc'}")
        scenario("1.20.4", folder) {
            join("Alice")
            command("tm msg Alice %{rank|replace:a:z|upper}")
            advanceTo(2)
            assertEquals("§aZ§lBC", client("Alice").title)
        }
    }

    @Test
    fun `Java Kotlin MiniMessage and Adventure greetings display the same styled Title`() {
        val parsed = HudText.parse("<gold><font:hud:heading><bold>Welcome <green><!bold>Alice</!bold></green>!</bold></font></gold>")
        val built = richText(
            "Welcome ",
            color = "gold",
            font = "hud:heading",
            bold = true,
            children = listOf(richText("Alice", color = "green", bold = false), richText("!")),
        )
        val imported = HudText.fromAdventureJson(HudText.toAdventureJson(built))
        val heading = RichStyle("gold", font = "hud:heading", bold = true)
        val expected = listOf(
            RichText("Welcome ", heading),
            RichText("Alice", heading.copy(color = "green", bold = false)),
            RichText("!", heading),
        )
        scenario("1.20.4", adapter = "nms-v1_20_R3") {
            JavaTitleSender.send(api, join("Java"))
            api.showTitle(join("Kotlin"), built)
            api.showTitle(join("Adventure"), imported)
            api.showTitle(join("MiniMessage"), parsed)
            advanceTo(2)
            for (viewer in listOf("Java", "Kotlin", "Adventure", "MiniMessage")) {
                assertEquals(expected, assertNotNull(client(viewer).richTitle).runs(), viewer)
            }
        }
    }

    @Test
    fun `a legacy colour change inside a mixed span clears decorations without consuming its closing tag`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("advanced.yml").writeText("textFormat: mixed")
            folder.resolve("welcome-title.yml").writeText(
                """
                title: '<gold><bold>A&aB</bold>C</gold>!'
                delayMilliseconds: 0
                """.trimIndent(),
            )
            scenario("1.20.4", folder) {
                join("Alice", returning = true)
                advanceTo(2)
                assertEquals("§6§lA§aB§6C§r!", client("Alice").title)
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `fresh MiniMessage defaults render styled text and animations without showing formatting codes`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("advanced.yml").writeText("textFormat: minimessage")
            scenario("1.20.4", folder) {
                join("Alice")
                advanceTo(4)
                val alice = client("Alice").apply { playerListOpen = true }
                val list = assertNotNull(alice.playerList)
                assertContains(list.header, "§3My Server")
                assertContains(list.footer, "§7World time: §b")
                assertContains(list.footer, "§b-")
                assertTrue(alice.sidebar!!.rows.any { it.text == "§bAlice" })
                advanceTo(40)
                assertFalse(alice.playerList!!.footer.contains("&7"))
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `HUD authoring grants no interaction tags or markup privileges to replacement text`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("advanced.yml").writeText("textFormat: minimessage")
            folder.resolve("welcome-title.yml").writeText(
                """
                title: '<gold>%{nick} %hud_rank%</gold>'
                subtitle: '<click:run_command:/test>Test</click>'
                delayMilliseconds: 0
                """.trimIndent(),
            )
            val replies = IntegrationResponses(ranks = mapOf("Alice" to "<red>Rank"))
            scenario("1.20.4", folder, integrations = replies) {
                val alice = join("Alice", returning = true)
                updatePlayer("Alice", displayName = "<green>A")
                advanceTo(3)
                assertEquals("§6<green>A <red>Rank", client("Alice").title)
                assertEquals("<click:run_command:/test>Test</click>", client("Alice").subtitle)
                api.showTitle(alice, "&a<red>API", "")
                advanceTo(6)
                assertEquals("§a<red>API", client("Alice").title)
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `announcements split before reading animation frames and retain named gradients`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("advanced.yml").writeText("usingConfig: true")
            folder.resolve("announcer.yml").writeText(
                """
                textFormat: minimessage
                enabled: true
                announcements:
                  news:
                    interval: 1
                    titles: ['${'$'}{banner}<nl><rainbow>AB</rainbow>']
                    actionbar: ['${'$'}{gradient:[sunset]A}']
                """.trimIndent(),
            )
            folder.resolve("animations/banner.txt").apply {
                parentFile.mkdirs()
                writeText("[0;20;0]<#ABCDEF><strikethrough><obfuscated>%{name}</obfuscated></strikethrough></#ABCDEF>")
            }
            scenario("1.20.4", folder) {
                val viewers = List(8) { join("Player$it") }
                advanceTo(65)
                for (viewer in viewers) {
                    val state = client(viewer.name)
                    assertEquals("§x§a§b§c§d§e§f§k§m" + viewer.name, state.title)
                    assertEquals("§x§f§f§0§0§0§0A§x§0§0§f§f§f§fB", state.subtitle)
                    assertTrue(assertNotNull(state.actionbar).startsWith("§x"))
                    assertTrue(state.actionbar!!.endsWith("A"))
                }
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `a legacy HUD can opt into mixed authoring one feature at a time`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("advanced.yml").writeText("usingConfig: true")
            folder.resolve("welcome-title.yml").writeText("title: '&e<red>Hi'\ndelayMilliseconds: 0")
            folder.resolve("welcome-actionbar.yml").writeText(
                """
                textFormat: mixed
                title: '&a<bold>Hello</bold> &c%{name}<reset>!'
                delayMilliseconds: 0
                """.trimIndent(),
            )
            folder.resolve("player-list.yml").writeText(
                """
                textFormat: minimessage
                header: |-
                  <gold>First</gold>
                  <green>Second
                footer: '<gradient:red:blue>AB</gradient>'
                """.trimIndent(),
            )
            folder.resolve("scoreboard.yml").writeText(
                """
                textFormat: mixed
                title: '<underlined>Stats</underlined>'
                rows:
                  - { text: '<gray>World</gray>', value: '&b<italic>%{world}</italic>' }
                  - { text: 'Online', showScore: true, scoreStyle: '<gold><bold>' }
                """.trimIndent(),
            )
            scenario("1.20.4", folder, adapter = "nms-v1_20_R3") {
                join("Alice", returning = true)
                advanceTo(3)
                val alice = client("Alice").apply { playerListOpen = true }
                assertEquals("§e<red>Hi", alice.title)
                assertEquals("§a§lHello§a §cAlice§r!", alice.actionbar)
                assertEquals("§6First§r\n§aSecond", alice.playerList?.header)
                assertEquals("§cA§9B", alice.playerList?.footer)
                val sidebar = assertNotNull(alice.sidebar)
                assertEquals("§nStats", sidebar.title)
                assertEquals("§7World", sidebar.rows.first().text)
                assertEquals("§b§oworld", sidebar.rows.first().value)
                assertEquals("§6§l0", sidebar.rows.last().value)
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `MiniMessage welcome preserves nested formatting fonts and escapes on a direct Title`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("advanced.yml").writeText("textFormat: minimessage")
            folder.resolve("welcome-title.yml").writeText(
                """
                title: '<gold><bold><font:hud:heading>A<green><!bold>B</!bold></green>!</font></bold></gold>'
                subtitle: '<italic>Hi<reset> &b \<red>'
                delayMilliseconds: 0
                """.trimIndent(),
            )
            scenario("1.20.4", folder, adapter = "nms-v1_20_R3") {
                join("Alice", returning = true)
                advanceTo(2)
                val gold = RichStyle("gold", font = "hud:heading", bold = true)
                assertEquals(
                    listOf(
                        RichText("A", gold),
                        RichText("B", gold.copy(color = "green", bold = false)),
                        RichText("!", gold),
                    ),
                    assertNotNull(client("Alice").richTitle).runs(),
                )
                assertEquals("§oHi§r &b <red>", client("Alice").subtitle)
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `a nested greeting retains local styles and fonts through direct Title delivery and replay`() {
        val heading = RichStyle(color = "gold", font = "myserver:heading", bold = true, italic = true)
        val badge = RichText(
            "☆",
            RichStyle(
                color = "#12AB34",
                font = "minecraft:uniform",
                italic = false,
                strikethrough = true,
                obfuscated = true,
            ),
        )
        val name = RichText("Alice", RichStyle(color = "green", bold = false, underlined = true), listOf(badge))
        val greeting = RichText("Welcome ", heading, listOf(name, RichText("!")))
        for ((version, route) in mapOf("1.20.2" to "nms-v1_20_R2", "1.20.4" to "nms-v1_20_R3")) {
            scenario(version, adapter = route) {
                api.showTitle(join("Alice"), greeting, Timing.createStatic(2500u))
                advanceTo(2)
                val title = packets("Alice")[1]
                val reference = checkNotNull(javaClass.getResource("/formatting/$version-rich-title.hex")).readText().trim()
                assertEquals(reference, title.id.toString(16) + title.payload.toHexString())
                val received = assertNotNull(client("Alice").richTitle)
                assertEquals(greeting, received)
                assertEquals(
                    listOf(
                        RichText("Welcome ", heading),
                        RichText("Alice", RichStyle(color = "green", font = "myserver:heading", bold = false, italic = true, underlined = true)),
                        RichText(
                            "☆",
                            RichStyle(
                                color = "#12AB34",
                                font = "minecraft:uniform",
                                bold = false,
                                italic = false,
                                underlined = true,
                                strikethrough = true,
                                obfuscated = true,
                            ),
                        ),
                        RichText("!", heading),
                    ),
                    received.runs(),
                )
                val warning = assertNotNull(hudWarning)
                assertContains(warning, "myserver:heading")
                assertContains(warning, "pack status is unknown")
                assertFalse("minecraft:uniform" in warning)
            }
        }
    }

    @Test
    fun `repeated Titles on the Bukkit string path stay readable and report a lost font once`() {
        scenario("1.17.1") {
            val viewers = List(10) { join("Viewer$it") }
            val greeting = HudText.parse("<gold><font:hud:heading>Hi <green>%{player}</green>!</font></gold>")
            repeat(10) { frame ->
                for (viewer in viewers) api.showTitle(viewer, greeting)
                advanceTo(2L * (frame + 1))
            }
            for (viewer in viewers) assertEquals("§6Hi §a%{player}§6!", client(viewer.name).title)
            val warning = assertNotNull(hudWarning)
            assertContains(warning, "default font")
            assertEquals(1, Regex("hud:heading").findAll(warning).count())
        }
    }

    @Test
    fun `a structured RGB Title keeps readable colors on legacy clients`() {
        scenario("1.15.2") {
            val greeting = RichText(
                "Hi ",
                RichStyle("gold"),
                listOf(
                    RichText("Alice", RichStyle("#fe5555", bold = true)),
                    RichText("!"),
                ),
            )
            api.showTitle(join("Alice"), greeting)
            advanceTo(2)
            assertEquals("§6Hi §c§lAlice§6!", client("Alice").title)
            assertContains(assertNotNull(hudWarning), "#fe5555")
        }
    }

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
        for (version in listOf("1.16.1", "1.16.3", "1.16.5")) {
            scenario(version) {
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
            api.sendActionbar(alice, "&a%{gradient:$broken[One]}&r!")
            advanceTo(2)
            assertEquals("§a[One]§r!", client("Alice").actionbar)
            api.sendActionbar(alice, "%{gradient:${broken}Two}%{gradient:[#bad,magic]!}")
            advanceTo(4)
            assertEquals("Two!", client("Alice").actionbar)
            api.showTitle(
                alice,
                "%{gradient:[oklch(70% 100% 35),bold,#000000]Go}&r!",
                "%{gradient:[oklch(70% 100% 35),bold,oklch(0 0 0)]Go}&r!",
                Timing.createStatic(2500u),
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
            for (color in listOf("color:#fe5555", "color:$coral", "colour:$coral", "c:$coral")) {
                scenario(version) {
                    val styled = "&aA%{$color}&lB&rC"
                    api.showTitle(join("Alice"), styled, styled, Timing.createStatic(2500u))
                    advanceTo(2)
                    val reference = checkNotNull(javaClass.getResource("/formatting/$version.hex")).readText().trim()
                    val title = packets("Alice")[1]
                    assertEquals(reference, title.id.toString(16) + title.payload.toHexString())
                    assertEquals(TitlePacket.Title(text), decoded("Alice").filterIsInstance<TitlePacket.Title>().single())
                    assertEquals(text, client("Alice").title)
                    assertEquals(text, client("Alice").subtitle)
                    if (version == "1.15.2") {
                        assertContains(assertNotNull(hudWarning), "#fe5555")
                    } else {
                        assertNull(hudWarning)
                    }
                }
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
            fun switch(version: String) = viewer.submit(
                buildJsonObject {
                    put("action", "version")
                    put("version", version)
                },
            )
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
