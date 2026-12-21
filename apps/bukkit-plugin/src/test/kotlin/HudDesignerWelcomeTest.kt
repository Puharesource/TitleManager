import dev.tarkan.titlemanager.bukkit.configuration.convertWelcomeOffline
import dev.tarkan.titlemanager.bukkit.configuration.validateOffline
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import org.bukkit.Location
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.mockbukkit.mockbukkit.MockBukkit
import java.nio.file.Path
import java.util.UUID
import kotlin.io.path.copyTo
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals

class HudDesignerWelcomeTest : TitleManagerPluginMockBukkitTestSupport() {
    @Test
    fun `the three Welcome designs load offline and identify unavailable displays`() {
        val examples = Path.of("../../skills/titlemanager-minecraft-config/examples/welcome")
        for (design in listOf("single", "variants", "world")) {
            val folder = examples.resolve(design)
            val report = validateOffline(folder, mapOf("server-version" to "1.20.4"))
            assertEquals(0, report.exitCode, report.errors.joinToString())
            assertEquals(emptyList(), report.warnings.filter { "welcome.yml" in it })
            val missing = validateOffline(folder, mapOf("titles" to "unavailable", "actionbar" to "unavailable"))
            assertEquals(2, missing.errors.count { "welcome.yml" in it }, missing.errors.joinToString())
        }
    }

    @Test
    fun `a converted design keeps separate Title and Actionbar formatting on each visit`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val folder = plugin.dataFolder.toPath()
            folder.resolve("welcome-title.yml").writeText(
                """
                textFormat: minimessage
                title: "<aqua>Welcome back</aqua>"
                delayMilliseconds: 0
                firstJoin: {title: "<red>Begin</red>", delayMilliseconds: 0}
                worlds: {}
                """.trimIndent(),
            )
            folder.resolve("welcome-actionbar.yml").writeText(
                """
                textFormat: legacy
                title: "&eAgain"
                delayMilliseconds: 0
                firstJoin: {title: "&bStart", delayMilliseconds: 0}
                worlds:
                  plaza: {title: "&6Market", delayMilliseconds: 0}
                """.trimIndent(),
            )
            val report = convertWelcomeOffline(folder, apply = true)
            assertEquals(0, report.exitCode, report.errors.joinToString())
            server.pluginManager.enablePlugin(plugin)
            val alice = CapturingPlayerMock(server, "Alice")
            val id = UUID.randomUUID()
            server.playerList.setFirstPlayed(id, 1L)
            val bob = CapturingPlayerMock(server, "Bob", id)
            server.addPlayer(alice)
            server.addPlayer(bob)
            assertEquals("Begin", awaitNextTitle(alice).title)
            assertEquals("Start", awaitNextActionBar(alice))
            assertEquals("Welcome back", awaitNextTitle(bob).title)
            assertEquals("Again", awaitNextActionBar(bob))
            bob.titles.clear()
            val from = bob.world
            bob.teleport(Location(server.addSimpleWorld("plaza"), 0.0, 64.0, 0.0))
            server.pluginManager.callEvent(PlayerChangedWorldEvent(bob, from))
            assertEquals("Market", awaitNextActionBar(bob))
            assertNoTitleWithin(bob)
        } finally {
            MockBukkit.unmock()
        }
    }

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
