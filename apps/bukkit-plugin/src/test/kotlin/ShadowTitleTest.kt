import dev.tarkan.titlemanager.bukkit.api.HudText
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.text.TextShadow
import dev.tarkan.titlemanager.text.richText
import dev.tarkan.titlemanager.time.Timing
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertEquals
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer
import net.kyori.adventure.title.Title
import org.koin.core.context.GlobalContext
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.entity.PlayerMock

class ShadowTitleTest : TitleManagerPluginMockBukkitTestSupport() {
    @Test
    fun `a mixed Title restores the heading shadow after a styled placeholder and a disabled icon`() {
        val server = MockBukkit.mock()
        try {
            val plugin = MockBukkit.load(TitleManagerPlugin::class.java)
            plugin.dataFolder.resolve("styles.yml").writeText("""
                styles:
                  heading:
                    color: "#FFD700"
                    bold: true
                    shadow:
                      color: "#663300"
                      opacity: 0.8
                  icon:
                    font: "myserver:icons"
                    shadow: false
                  subtle:
                    color: "#AAAAAA"
                    shadow:
                      color: black
                      opacity: 0.15
                  emphasis: {italic: true}
            """.trimIndent())
            plugin.dataFolder.resolve("placeholder.yml").writeText("""
                aliases:
                  badge: '<style:subtle>%{name}</style><style:emphasis>!</style>'
            """.trimIndent())
            plugin.reload()
            val received = ConcurrentLinkedQueue<Title>()
            val player = object : PlayerMock(server, "Alice") {
                override fun showTitle(title: Title) { received.add(title) }
            }
            server.addPlayer(player)
            val context = GlobalContext.get().get<PlayerContextManager>().getContext(player)
            context.sendTitleAndSubtitle(
                "<style:heading>Hi %{badge}<style:icon>☆</style>?</style>.",
                "<shadow:#000000FF><gradient:red:gold>AB</gradient></shadow>",
                Timing.default, format = TextFormat.MIXED
            )
            val heading = richText("Hi ", color = "#FFD700", bold = true, shadow = HudText.shadow("#663300", 0.8),
                children = listOf(
                    richText("Alice", color = "gray", shadow = HudText.shadow("black", 0.15)),
                    richText("!", italic = true),
                    richText("☆", font = "myserver:icons", shadow = TextShadow.disabled()),
                    richText("?")
                ))
            fun runs(component: Component) = HudText.fromAdventureJson(GsonComponentSerializer.gson().serialize(component)).runs()
            assertEventually {
                val title = received.lastOrNull()
                assertEquals(heading.runs() + richText("."), title?.let { runs(it.title()) })
                assertEquals(listOf(
                    richText("A", color = "red", shadow = HudText.shadow("black", 1.0)),
                    richText("B", color = "gold", shadow = HudText.shadow("black", 1.0))
                ), title?.let { runs(it.subtitle()) })
            }
        } finally {
            MockBukkit.unmock()
        }
    }
}
