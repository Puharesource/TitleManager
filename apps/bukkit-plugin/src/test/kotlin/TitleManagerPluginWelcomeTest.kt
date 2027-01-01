import com.destroystokyo.paper.event.player.PlayerConnectionCloseEvent
import dev.tarkan.titlemanager.bukkit.animation.DefaultAnimationFiles
import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.bukkit.api.TitleManagerSessionType
import dev.tarkan.titlemanager.bukkit.configuration.AnnouncerConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.PlayerListConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.ScoreboardConfiguration
import dev.tarkan.titlemanager.bukkit.diagnostics.DiagnosticsStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilityStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeServerVersion
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeSidebar
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeThreadingMode
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeThreadingPolicy
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeVersionModuleFactory
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.VersionModuleSelector
import dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.LegacySpigotRuntimeAdapter
import dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.LegacySpigotTitleOnlyRuntimeAdapter
import dev.tarkan.titlemanager.bukkit.update.UpdateClient
import dev.tarkan.titlemanager.time.Timing
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.runBlocking
import me.clip.placeholderapi.PlaceholderAPI
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import net.kyori.adventure.title.Title
import net.kyori.adventure.title.TitlePart
import net.milkbowl.vault.economy.Economy
import net.milkbowl.vault.permission.Permission
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Server
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.plugin.ServicePriority
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.entity.PlayerMock
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.nio.file.Path
import java.sql.DriverManager
import java.sql.SQLException
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteExisting
import kotlin.io.path.exists
import kotlin.io.path.fileSize
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class TitleManagerPluginWelcomeTest : TitleManagerPluginMockBukkitTestSupport() {

    @Test
    fun `a world change during the Spigot preference read replaces the pending join greeting`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.dataFolder.toPath().resolve("welcome.yml").writeText(
                """
                title: Joined
                worlds:
                  lobby:
                    onJoin: {title: Lobby join}
                    onEnter: {title: Entering lobby}
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            val player = CapturingPlayerMock(server, "Alice")
            server.addPlayer(player)
            assertEquals("Joined", awaitNextTitle(player).title)
            player.titles.clear()

            val origin = player.world
            val lobby = server.addSimpleWorld("lobby")
            val context = plugin.playerContext(player)
            plugin.loadJoiningPlayer(context)
            assertTrue(context.awaitingPreferences)
            player.setLocation(lobby.spawnLocation)
            assertEquals("lobby", player.world.name)
            server.pluginManager.callEvent(PlayerChangedWorldEvent(player, origin))
            assertEquals("Entering lobby", awaitNextTitle(player).title)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `Welcome history follows surviving identifiers through reloads and resets strategy progress`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val file = plugin.dataFolder.toPath().resolve("welcome.yml")
            val uuid = UUID.randomUUID()
            server.playerList.setFirstPlayed(uuid, 1L)

            fun visit(strategy: String, vararg ids: String): String {
                file.writeText(
                    buildString {
                        appendLine("selection: $strategy")
                        appendLine("avoidRepeats: false")
                        appendLine("variants:")
                        ids.forEach { appendLine("  $it: {title: $it}") }
                    },
                )
                if (plugin.isEnabled) plugin.reload() else server.pluginManager.enablePlugin(plugin)
                val player = CapturingPlayerMock(server, "Alice", uuid)
                server.addPlayer(player)
                val title = awaitNextTitle(player).title
                player.disconnect()
                server.pluginManager.callEvent(
                    PlayerConnectionCloseEvent(uuid, player.name, InetSocketAddress("127.0.0.1", 25565), false),
                )
                return title
            }

            assertEquals("Join", visit("sequential", "Join", "Shop", "Help"))
            assertEquals("Help", visit("sequential", "Shop", "Join", "Help"))
            assertEquals("Shop", visit("sequential", "Shop", "Join"))
            val first = visit("shuffle", "Shop", "Join")
            assertTrue(first in listOf("Shop", "Join"))
            assertEquals("News", visit("shuffle", first, "News"))
            assertEquals("News", visit("sequential", "News", "Shop", "Join"))
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `a first visit in a configured world gets the introduction before any world greeting`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.dataFolder.toPath().resolve("welcome.yml").writeText(
                """
                title: Welcome back
                firstJoin:
                  title: Welcome to the server
                  actionbar: Use /help
                worlds:
                  world_nether:
                    title: The Nether
                    onJoin: {actionbar: Welcome back}
                    onEnter: {actionbar: Watch your step}
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            val player = CapturingPlayerMock(server, "Alice")
            player.setLocation(server.addSimpleWorld("world_nether").spawnLocation)
            server.addPlayer(player)

            assertEquals("world_nether", player.world.name)
            assertEquals("Welcome to the server", awaitNextTitle(player).title)
            assertEquals("Use /help", awaitNextActionBar(player))
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `a first visit inherits the unified greeting when firstJoin is omitted`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.dataFolder.toPath().resolve("welcome.yml").writeText(
                """
                enabled: true
                textFormat: minimessage
                delay: 1s
                title: "<aqua>Welcome back, %{name}!</aqua>"
                subtitle: "<gray>Enjoy your stay</gray>"
                actionbar: "<green>There are %{online} players online</green>"
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            assertFalse(plugin.dataFolder.resolve("welcome-title.yml").exists())
            assertFalse(plugin.dataFolder.resolve("welcome-actionbar.yml").exists())

            val player = CapturingPlayerMock(server, "Alice", UUID.randomUUID())
            server.addPlayer(player)

            assertNoTitleWithin(player)
            assertEquals(CapturedTitle("Welcome back, Alice!", "Enjoy your stay"), awaitNextTitle(player))
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `welcome title feature listener sends configured title on join and world change`() {
        val server = MockBukkit.mock()

        try {
            MockBukkit.load(TitleManagerPlugin::class.java)
            val player = CapturingPlayerMock(server, "Alice")
            server.addPlayer(player)
            val oldWorld = player.world
            val endWorld = server.addSimpleWorld("world_the_end")

            assertEquals("Skyhaven", awaitNextTitle(player).title)

            assertTrue(player.teleport(Location(endWorld, 0.0, 64.0, 0.0)))
            server.pluginManager.callEvent(PlayerChangedWorldEvent(player, oldWorld))

            assertEquals("The End", awaitNextTitle(player, expectedTitle = "The End").title)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `welcome title and actionbar use first join config only for new players`() {
        val server = MockBukkit.mock()

        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.dataFolder.toPath().resolve("welcome-title.yml").writeText(
                """
                    enabled: true
                    delayMilliseconds: 0
                    title: "Regular Title"
                    subtitle: "Regular Subtitle"
                    fadeIn: 0
                    stay: 1
                    fadeOut: 0
                    firstJoin:
                      enabled: true
                      delayMilliseconds: 0
                      title: "First Join Title"
                      subtitle: "First Join Subtitle"
                      fadeIn: 0
                      stay: 1
                      fadeOut: 0
                    worlds: {}
                """.trimIndent(),
            )
            plugin.dataFolder.toPath().resolve("welcome-actionbar.yml").writeText(
                """
                    enabled: true
                    delayMilliseconds: 0
                    title: "Regular Actionbar"
                    firstJoin:
                      enabled: true
                      delayMilliseconds: 0
                      title: "First Join Actionbar"
                    worlds: {}
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            assertFalse(plugin.dataFolder.resolve("welcome.yml").exists())

            val newPlayer = CapturingPlayerMock(server, "Alice", UUID.randomUUID())
            server.addPlayer(newPlayer)

            awaitNextTitle(newPlayer, expectedTitle = "First Join Title", expectedSubtitle = "First Join Subtitle").apply {
                assertEquals("First Join Title", title)
                assertEquals("First Join Subtitle", subtitle)
            }
            assertEquals("First Join Actionbar", awaitNextActionBar(newPlayer, expected = "First Join Actionbar"))

            val returningPlayerId = UUID.randomUUID()
            server.playerList.setFirstPlayed(returningPlayerId, 1L)
            val returningPlayer = CapturingPlayerMock(server, "Bob", returningPlayerId)
            server.addPlayer(returningPlayer)

            awaitNextTitle(returningPlayer, expectedTitle = "Regular Title", expectedSubtitle = "Regular Subtitle").apply {
                assertEquals("Regular Title", title)
                assertEquals("Regular Subtitle", subtitle)
            }
            assertEquals("Regular Actionbar", awaitNextActionBar(returningPlayer, expected = "Regular Actionbar"))
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `welcome title honors configured join delay`() {
        val server = MockBukkit.mock()

        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.dataFolder.toPath().resolve("welcome-title.yml").writeText(
                """
                    enabled: true
                    delayMilliseconds: 2000
                    title: "Delayed Title"
                    subtitle: "Delayed Subtitle"
                    fadeIn: 0
                    stay: 1
                    fadeOut: 0
                    firstJoin:
                      enabled: true
                      delayMilliseconds: 2000
                      title: "Delayed First Title"
                      subtitle: "Delayed First Subtitle"
                      fadeIn: 0
                      stay: 1
                      fadeOut: 0
                    worlds: {}
                """.trimIndent(),
            )
            plugin.dataFolder.toPath().resolve("welcome-actionbar.yml").writeText(
                """
                    enabled: false
                    delayMilliseconds: 0
                    title: ""
                    firstJoin:
                      enabled: false
                      delayMilliseconds: 0
                      title: ""
                    worlds: {}
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)

            val player = CapturingPlayerMock(server, "Alice")
            server.addPlayer(player)

            assertNoTitleWithin(player)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `welcome actionbar feature listener sends configured message on join and world change`() {
        val server = MockBukkit.mock()

        try {
            MockBukkit.load(TitleManagerPlugin::class.java)
            val player = CapturingPlayerMock(server, "Alice")
            server.addPlayer(player)
            val oldWorld = player.world
            val endWorld = server.addSimpleWorld("world_the_end")

            assertEquals("Press Tab for the player list", awaitNextActionBar(player))

            assertTrue(player.teleport(Location(endWorld, 0.0, 64.0, 0.0)))
            server.pluginManager.callEvent(PlayerChangedWorldEvent(player, oldWorld))

            assertEquals("Keep an eye on the sky", awaitNextActionBar(player))
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `disabled welcome title flag suppresses title on next join`() {
        val server = MockBukkit.mock()

        try {
            MockBukkit.load(TitleManagerPlugin::class.java)
            val uuid = UUID.randomUUID()
            val player = CapturingPlayerMock(server, "Alice", uuid)
            server.addPlayer(player)
            player.setOp(true)

            assertEquals("Skyhaven", awaitNextTitle(player).title)

            server.execute("titlemanager", player, "title", "toggle").apply {
                assertTrue(hasSucceeded())
            }

            player.disconnect()
            server.pluginManager.callEvent(
                PlayerConnectionCloseEvent(player.uniqueId, player.name, InetSocketAddress("127.0.0.1", 25565), false),
            )

            val rejoinedPlayer = CapturingPlayerMock(server, "Alice", uuid)
            server.addPlayer(rejoinedPlayer)

            assertNoTitleWithin(rejoinedPlayer)
        } finally {
            MockBukkit.unmock()
        }
    }
}
