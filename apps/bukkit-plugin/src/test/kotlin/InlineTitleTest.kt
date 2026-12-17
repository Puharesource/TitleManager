import dev.tarkan.titlemanager.bukkit.api.HudText
import dev.tarkan.titlemanager.bukkit.api.TitleManagerApi
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeDiagnosticsService
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.`object`.ObjectContents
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
    fun `Paper receives the version's item atlas unless the author selected one`() {
        val title = HudText.parse(
            """A<sprite:item/diamond><sprite:"minecraft:item/emerald"><sprite:block/stone>""" +
                """<sprite:blocks:item/diamond><sprite:items:item/diamond><sprite:"hud:icons":"hud:item/ruby">"""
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
                """A<sprite:block/stone><sprite:items:"hud:item/ruby"><head:Alice:false><head:$uuid><head:entity/player/wide/steve>B"""
            )
            api.showTitle(player, title)
            val expected = Component.text("A")
                .append(Component.`object`(ObjectContents.sprite(Key.key("block/stone"))))
                .append(Component.`object`(ObjectContents.sprite(Key.key("items"), Key.key("hud:item/ruby"))))
                .append(Component.`object`(ObjectContents.playerHead().name("Alice").hat(false).build()))
                .append(Component.`object`(ObjectContents.playerHead(uuid)))
                .append(Component.`object`(ObjectContents.playerHead().texture(Key.key("entity/player/wide/steve")).build()))
                .append(Component.text("B"))
            assertEventually { assertEquals(expected, titles.firstOrNull()?.compact()) }
        } finally {
            MockBukkit.unmock()
        }
    }
}
