import com.destroystokyo.paper.profile.ProfileProperty
import dev.tarkan.titlemanager.bukkit.api.HudText
import dev.tarkan.titlemanager.bukkit.api.TitleManagerApi
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeDiagnosticsService
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.time.Timing
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.ShadowColor
import net.kyori.adventure.text.`object`.ObjectContents
import net.kyori.adventure.text.`object`.PlayerHeadObjectContents
import net.kyori.adventure.title.Title
import org.koin.core.context.GlobalContext
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import org.mockbukkit.mockbukkit.entity.PlayerMock
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class InlineTitleTest : TitleManagerPluginMockBukkitTestSupport() {
    @Test
    fun `a player on an older protocol sees the styled alternative on a modern server`() {
        val server = MockBukkit.mock()
        try {
            MockBukkit.load(TitleManagerPlugin::class.java)
            val api = requireNotNull(server.servicesManager.load(TitleManagerApi::class.java))
            val title = HudText.parse("<font:hud:heading><!shadow>A<sprite:block/stone>B</!shadow></font>")
            for (protocol in listOf(772, 773)) {
                val titles = ConcurrentLinkedQueue<Component>()
                val player = object : PlayerMock(server, "Player$protocol") {
                    override fun getProtocolVersion() = protocol
                    override fun showTitle(title: Title) {
                        titles.add(title.title())
                    }
                }
                server.addPlayer(player)
                api.showTitle(player, title)
                val image = Component.`object`(ObjectContents.sprite(Key.key("block/stone")))
                val expected = if (protocol == 772) {
                    Component.text("AStoneB")
                } else {
                    Component.text("A").append(image).append(Component.text("B"))
                }
                assertEventually {
                    assertEquals(
                        expected.font(Key.key("hud:heading")).shadowColor(ShadowColor.none()),
                        titles.firstOrNull()?.compact(),
                    )
                }
            }
            val warning = assertNotNull(GlobalContext.get().get<RuntimeDiagnosticsService>().hudWarning)
            assertContains(warning, "Client protocol 772")
            assertContains(warning, "Title")
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `named icons keep unverified art on Paper while a missing source uses its alternative`() {
        val server = MockBukkit.mock()
        try {
            val plugin = MockBukkit.load(TitleManagerPlugin::class.java)
            plugin.dataFolder.resolve("icons.yml").writeText(
                """
                icons:
                  ruby: {sprite: "hud:item/ruby", atlas: items, fallback: Ruby}
                  mask: {head: "hud:skins/mask", fallback: "%{missing}"}
                  account: {head: "%{missing}", fallback: "%{player}"}
                """.trimIndent(),
            )
            plugin.reload()
            val titles = ConcurrentLinkedQueue<Component>()
            val player = object : PlayerMock(server, "Alice") {
                override fun showTitle(title: Title) {
                    titles.add(title.title())
                }
            }
            server.addPlayer(player)
            GlobalContext.get().get<PlayerContextManager>().getContext(player).sendTitleAndSubtitle(
                "A<icon:ruby><icon:mask><icon:account>B",
                "",
                Timing.default,
                format = TextFormat.MINIMESSAGE,
            )
            val expected = Component.text("A")
                .append(Component.`object`(ObjectContents.sprite(Key.key("items"), Key.key("hud:item/ruby"))))
                .append(Component.`object`(ObjectContents.playerHead().texture(Key.key("hud:skins/mask")).build()))
                .append(Component.text("AliceB"))
            assertEventually { assertEquals(expected, titles.firstOrNull()?.compact()) }
            val warning = assertNotNull(GlobalContext.get().get<RuntimeDiagnosticsService>().hudWarning)
            assertContains(warning, "Cannot verify hud:item/ruby")
            assertContains(warning, "icons.mask.fallback")
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `Paper reuses each recipient's signed skin across Title refreshes by name and UUID`() {
        val server = MockBukkit.mock()
        try {
            MockBukkit.load(TitleManagerPlugin::class.java)
            class Viewer(name: String) : PlayerMock(server, name) {
                val titles = ConcurrentLinkedQueue<Component>()
                var reads = 0

                init {
                    super.getPlayerProfile().setProperty(ProfileProperty("textures", "skin-$name", "signature-$name"))
                }

                override fun getPlayerProfile() = super.getPlayerProfile().also { reads++ }
                override fun showTitle(title: Title) {
                    titles.add(title.title())
                }
            }

            val viewers = listOf(Viewer("Alice"), Viewer("Bob"))
            viewers.forEach { server.addPlayer(it) }
            val contexts = GlobalContext.get().get<PlayerContextManager>()
            viewers.forEach { it.reads = 0 }
            repeat(4) { frame ->
                for (viewer in viewers) {
                    contexts.getContext(viewer).sendTitleAndSubtitle(
                        "$frame<head:%{player}><head:${viewer.uniqueId}:false>",
                        "",
                        Timing.default,
                        format = TextFormat.MINIMESSAGE,
                    )
                    val name = viewer.name
                    val head = ObjectContents.playerHead().id(viewer.uniqueId).name(name)
                        .profileProperty(PlayerHeadObjectContents.property("textures", "skin-$name", "signature-$name"))
                    val expected = Component.text("$frame").append(Component.`object`(head.build()))
                        .append(Component.`object`(head.hat(false).build()))
                    assertEventually { assertEquals(expected, viewer.titles.lastOrNull()?.compact()) }
                }
            }
            viewers.forEach { assertEquals(1, it.reads, it.name) }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `Paper receives the version's item atlas unless the author selected one`() {
        val title = HudText.parse(
            """A<sprite:item/diamond><sprite:"minecraft:item/emerald"><sprite:block/stone>""" +
                """<sprite:blocks:item/diamond><sprite:items:item/diamond><sprite:"hud:icons":"hud:item/ruby">""",
        )
        for ((target, items) in mapOf("1.21.9" to "blocks", "1.21.10" to "blocks", "1.21.11" to "items", "26.3" to "items")) {
            val server = MockBukkit.mock(object : ServerMock() {
                override fun getBukkitVersion() = "$target-R0.1-SNAPSHOT"
            })
            try {
                MockBukkit.load(TitleManagerPlugin::class.java)
                val titles = ConcurrentLinkedQueue<Component>()
                val player = object : PlayerMock(server, "Alice") {
                    override fun showTitle(title: Title) {
                        titles.add(title.title())
                    }
                }
                server.addPlayer(player)
                val api = requireNotNull(server.servicesManager.load(TitleManagerApi::class.java))
                api.showTitle(player, title)
                fun sprite(atlas: String, key: String) = Component.`object`(ObjectContents.sprite(Key.key(atlas), Key.key(key)))
                val expected = Component.text("A")
                    .append(sprite(items, "item/diamond"))
                    .append(sprite(items, "item/emerald"))
                    .append(sprite("blocks", "block/stone"))
                    .append(sprite("blocks", "item/diamond"))
                    .append(sprite("items", "item/diamond"))
                    .append(sprite("hud:icons", "hud:item/ruby"))
                assertEventually { assertEquals(expected, titles.firstOrNull()?.compact(), target) }
                val warning = assertNotNull(GlobalContext.get().get<RuntimeDiagnosticsService>().hudWarning)
                val mismatch = if (items == "blocks") "items" else "blocks"
                assertContains(warning, "Vanilla minecraft:item/diamond uses minecraft:$items on Minecraft $target")
                assertContains(warning, "Keeping the explicit minecraft:$mismatch atlas")
                assertContains(warning, "Cannot verify hud:item/ruby in hud:icons")
            } finally {
                MockBukkit.unmock()
            }
        }
    }

    @Test
    fun `Paper receives one Title with text around native sprites and player heads`() {
        val server = MockBukkit.mock()
        try {
            MockBukkit.load(TitleManagerPlugin::class.java)
            val titles = ConcurrentLinkedQueue<Component>()
            val player = object : PlayerMock(server, "Alice") {
                override fun showTitle(title: Title) {
                    titles.add(title.title())
                }
            }
            server.addPlayer(player)
            val api = requireNotNull(server.servicesManager.load(TitleManagerApi::class.java))
            val uuid = UUID.fromString("12345678-1234-1234-1234-123456789abc")
            val title = HudText.parse(
                """A<sprite:block/stone><sprite:items:"hud:item/ruby"><head:Alice:false><head:$uuid><head:entity/player/wide/steve>""" +
                    """<head:"hud:skins/ruby":false>B""",
            )
            api.showTitle(player, title)
            val expected = Component.text("A")
                .append(Component.`object`(ObjectContents.sprite(Key.key("block/stone"))))
                .append(Component.`object`(ObjectContents.sprite(Key.key("items"), Key.key("hud:item/ruby"))))
                .append(Component.`object`(ObjectContents.playerHead().name("Alice").hat(false).build()))
                .append(Component.`object`(ObjectContents.playerHead(uuid)))
                .append(Component.`object`(ObjectContents.playerHead().texture(Key.key("entity/player/wide/steve")).build()))
                .append(Component.`object`(ObjectContents.playerHead().texture(Key.key("hud:skins/ruby")).hat(false).build()))
                .append(Component.text("B"))
            assertEventually { assertEquals(expected, titles.firstOrNull()?.compact()) }
            val warning = assertNotNull(GlobalContext.get().get<RuntimeDiagnosticsService>().hudWarning)
            assertContains(warning, "Cannot verify skin texture hud:skins/ruby")
        } finally {
            MockBukkit.unmock()
        }
    }
}
