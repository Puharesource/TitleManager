import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import org.mockbukkit.mockbukkit.MockBukkit
import java.nio.file.Path
import java.util.UUID
import kotlin.io.path.copyTo
import kotlin.test.Test
import kotlin.test.assertEquals

class HudDesignerWelcomeTest : TitleManagerPluginMockBukkitTestSupport() {
    @Test
    fun `bundled welcome delays a distinct Title for first and repeat visits`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            Path.of("../../skills/titlemanager-minecraft-config/examples/welcome-title.yml")
                .copyTo(plugin.dataFolder.toPath().resolve("welcome-title.yml"), overwrite = true)
            server.pluginManager.enablePlugin(plugin)

            val newcomer = CapturingPlayerMock(server, "Alice", UUID.randomUUID())
            server.addPlayer(newcomer)
            val returningId = UUID.randomUUID()
            server.playerList.setFirstPlayed(returningId, 1L)
            val regular = CapturingPlayerMock(server, "Bob", returningId)
            server.addPlayer(regular)

            assertNoTitleWithin(newcomer)
            assertNoTitleWithin(regular)
            assertEquals(CapturedTitle("Welcome to Ravenhold", "Your adventure begins"), awaitNextTitle(newcomer))
            assertEquals(CapturedTitle("Welcome back", "The gates are open"), awaitNextTitle(regular))
        } finally {
            MockBukkit.unmock()
        }
    }
}
