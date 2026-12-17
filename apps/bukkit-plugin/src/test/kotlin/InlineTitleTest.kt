import dev.tarkan.titlemanager.bukkit.api.HudText
import dev.tarkan.titlemanager.bukkit.api.TitleManagerApi
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.`object`.ObjectContents
import net.kyori.adventure.title.Title
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.entity.PlayerMock
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertEquals

class InlineTitleTest : TitleManagerPluginMockBukkitTestSupport() {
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
