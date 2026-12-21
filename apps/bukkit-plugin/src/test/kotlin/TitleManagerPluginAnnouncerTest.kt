import com.destroystokyo.paper.event.player.PlayerConnectionCloseEvent
import dev.tarkan.titlemanager.bukkit.animation.DefaultAnimationFiles
import dev.tarkan.titlemanager.bukkit.api.TitleManagerApi
import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.bukkit.api.TitleManagerSessionType
import dev.tarkan.titlemanager.bukkit.configuration.AdvancedConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.PlaceholderConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.PlayerListConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.ScoreboardConfiguration
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.diagnostics.DiagnosticsStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilityStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeServerVersion
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeSidebar
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeThreadingMode
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeThreadingPolicy
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeVersionModule
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeVersionModuleFactory
import dev.tarkan.titlemanager.bukkit.diagnostics.VersionModuleSelector
import dev.tarkan.titlemanager.bukkit.integration.BungeeCordService
import dev.tarkan.titlemanager.bukkit.metrics.MetricsService
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.LegacySpigotRuntimeAdapter
import dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.LegacySpigotTitleOnlyRuntimeAdapter
import dev.tarkan.titlemanager.bukkit.storage.PlayerStorage
import dev.tarkan.titlemanager.bukkit.update.UpdateClient
import dev.tarkan.titlemanager.bukkit.update.UpdateService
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
import org.koin.core.context.GlobalContext
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.entity.PlayerMock
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.InputStreamReader
import java.net.InetAddress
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

class TitleManagerPluginAnnouncerTest : TitleManagerPluginMockBukkitTestSupport() {

    @Test
    fun `restart restores only opted in choices with a fresh clock and no pending displays`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val file = plugin.dataFolder.resolve("announcer.yml")
            fun configure(rotation: String) = file.writeText(
                """
                enabled: true
                messages: {shop: {chat: [Shop]}}
                schedules:
                  saved:
                    persistSelection: true
                    initialDelay: 6t
                    interval: 20t
                    messages: [$rotation]
                  fresh:
                    initialDelay: 6t
                    interval: 20t
                    messages: [{chat: [First]}, {chat: [Second]}]
                """.trimIndent(),
            )
            configure("{reference: shop, id: morning, delay: 4t}, {reference: shop, id: evening}")
            server.pluginManager.enablePlugin(plugin)
            val player = server.addPlayer("Bob")
            server.scheduler.performTicks(7)
            assertEquals("First", player.nextMessage())
            assertNull(player.nextMessage())
            server.pluginManager.disablePlugin(plugin)
            configure("{id: intro, chat: [New]}, {reference: shop, id: morning}, {reference: shop, id: evening, chat: [Evening]}")
            server.pluginManager.enablePlugin(plugin)
            server.scheduler.performTicks(5)
            assertNull(player.nextMessage())
            server.scheduler.performTicks(1)
            assertEquals("Evening", player.nextMessage())
            assertEquals("First", player.nextMessage())
            assertNull(player.nextMessage())
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `plugin migrates legacy announcer and sends paired announcements`() {
        val server = MockBukkit.mock()

        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val dataFolder = plugin.dataFolder.toPath()
            dataFolder.resolve("config.yml").writeText(LEGACY_CONFIG_WITH_ANNOUNCER)

            server.pluginManager.enablePlugin(plugin)

            assertTrue(plugin.isEnabled)
            assertTrue(dataFolder.resolve("config.yml.legacy-backup").toFile().isFile)
            assertTrue(dataFolder.resolve("announcements.yml").toFile().isFile)
            assertNotNull(server.servicesManager.load(TitleManagerApi::class.java))
            assertTrue(GlobalContext.get().get<ConfigurationManager>().announcerConfiguration.enabled)

            val player = CapturingPlayerMock(server, "Announced")
            server.addPlayer(player)
            performMockBukkitTicks(20)

            awaitNextTitle(player, expectedTitle = "Legacy title", expectedSubtitle = "Legacy subtitle")
            assertEquals("Legacy actionbar", awaitNextActionBar(player, expected = "Legacy actionbar"))
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `announcer uses one shared index for mismatched title and actionbar lists`() {
        val server = MockBukkit.mock()

        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val dataFolder = plugin.dataFolder.toPath()
            dataFolder.toFile().mkdirs()
            dataFolder.resolve("announcer.yml").writeText(
                """
                    enabled: true
                    announcements:
                      test:
                        interval: 1
                        timings:
                          fadeIn: 1
                          stay: 2
                          fadeOut: 3
                        titles:
                          - "First title"
                          - "Second title"
                        actionbar:
                          - "First actionbar"
                """.trimIndent(),
            )

            server.pluginManager.enablePlugin(plugin)

            val player = CapturingPlayerMock(server, "Indexed")
            server.addPlayer(player)

            performMockBukkitTicks(20)
            awaitNextTitle(player, expectedTitle = "First title")
            assertEquals("First actionbar", awaitNextActionBar(player, expected = "First actionbar"))

            player.titles.clear()
            player.actionBars.clear()
            performMockBukkitTicks(20)
            awaitNextTitle(player, expectedTitle = "Second title")
            assertNoActionBarWithin(player)

            player.titles.clear()
            player.actionBars.clear()
            performMockBukkitTicks(20)
            awaitNextTitle(player, expectedTitle = "First title")
            assertEquals("First actionbar", awaitNextActionBar(player, expected = "First actionbar"))
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `announcer does not run when config features are disabled globally`() {
        val server = MockBukkit.mock()

        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val dataFolder = plugin.dataFolder.toPath()
            dataFolder.toFile().mkdirs()
            dataFolder.resolve("advanced.yml").writeText(
                """
                    configVersion: 7
                    threadPoolSize: 4
                    usingConfig: false
                    usingBungeeCord: false
                    checkForUpdates: false
                    databaseConnectionString: ""
                """.trimIndent(),
            )
            dataFolder.resolve("announcer.yml").writeText(announcerConfig("Suppressed title", "Suppressed actionbar"))

            server.pluginManager.enablePlugin(plugin)

            val player = CapturingPlayerMock(server, "Suppressed")
            server.addPlayer(player)
            performMockBukkitTicks(20)

            assertNoTitleWithin(player)
            assertNoActionBarWithin(player)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `reload replaces active announcer schedules`() {
        val server = MockBukkit.mock()

        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val dataFolder = plugin.dataFolder.toPath()
            dataFolder.toFile().mkdirs()
            val announcerConfigFile = dataFolder.resolve("announcer.yml")
            announcerConfigFile.writeText(announcerConfig("Old title", "Old actionbar"))

            server.pluginManager.enablePlugin(plugin)

            assertTrue(plugin.isEnabled)
            assertNotNull(server.servicesManager.load(TitleManagerApi::class.java))

            val player = CapturingPlayerMock(server, "Reloaded")
            server.addPlayer(player)
            performMockBukkitTicks(20)
            awaitNextTitle(player, expectedTitle = "Old title")
            assertEquals("Old actionbar", awaitNextActionBar(player, expected = "Old actionbar"))

            player.titles.clear()
            player.actionBars.clear()
            announcerConfigFile.writeText(announcerConfig("New title", "New actionbar"))

            server.executeConsole("titlemanager", "reload").apply {
                assertTrue(hasSucceeded())
                assertTrue(sender.nextMessage()!!.contains("Reloading TitleManager configuration"))
                assertTrue(sender.nextMessage()!!.contains("TitleManager configuration reload complete"))
                assertNull(sender.nextMessage())
            }

            performMockBukkitTicks(20)
            awaitNextTitle(player, expectedTitle = "New title")
            assertEquals("New actionbar", awaitNextActionBar(player, expected = "New actionbar"))
            assertNoTitleWithin(player, unexpectedTitle = "Old title")
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `named Title previews stay private when scheduling is off`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.dataFolder.toPath().createDirectories().resolve("welcome-title.yml")
                .writeText("enabled: false\nfirstJoin: {enabled: false}")
            plugin.dataFolder.toPath().resolve("announcer.yml").writeText(
                """
                enabled: false
                messages:
                  event:
                    delay: 20t
                    actionbar: {text: Bonus, delay: 1t}
                    title: "Hi %{name}!"
                    subtitle: "Double XP"
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            val player = CapturingPlayerMock(server, "Alice")
            val other = CapturingPlayerMock(server, "Bob")
            server.addPlayer(player)
            server.addPlayer(other)
            player.addAttachment(plugin, "titlemanager.command.announce.preview", true)
            server.execute("titlemanager", player, "announce", "preview", "event")
            performMockBukkitTicks(10)
            assertNoTitleWithin(player)
            performMockBukkitTicks(9)
            assertNoTitleWithin(player)
            awaitNextTitle(player, "Hi Alice!", "Double XP")
            assertNoTitleWithin(other, unexpectedTitle = "Hi Bob!")
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `disabled schedules preview isolated overrides with inherited timings and inline entries`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.dataFolder.toPath().createDirectories().resolve("welcome-title.yml")
                .writeText("enabled: false\nfirstJoin: {enabled: false}")
            plugin.dataFolder.toPath().resolve("announcer.yml").writeText(
                """
                enabled: false
                messages:
                  event:
                    title: Double XP
                    subtitle: Weekend
                    timings: {stay: 3s}
                schedules:
                  reminders:
                    enabled: false
                    interval: 5m
                    defaults:
                      timings: {fadeIn: 4t, stay: 1s, fadeOut: 500ms}
                    messages:
                      - reference: event
                        subtitle: Ending soon
                        timings: {fadeOut: 0s}
                      - {title: Inline, subtitle: Notice}
                      - {id: finale, reference: event, subtitle: Final minute}
                  promotions:
                    interval: 15m
                    messages: [event]
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            val player = CapturingPlayerMock(server, "Alice")
            server.addPlayer(player)
            player.setOp(true)
            fun preview(vararg args: String, title: String, subtitle: String): Title.Times {
                player.titles.clear()
                server.execute("titlemanager", player, "ann", "preview", *args)
                return assertNotNull(awaitNextTitle(player, title, subtitle).times)
            }
            val local = preview("-schedule=reminders", "event", title = "Double XP", subtitle = "Ending soon")
            assertEquals(200L, local.fadeIn().toMillis())
            assertEquals(3000L, local.stay().toMillis())
            assertEquals(0L, local.fadeOut().toMillis())
            val inline = preview("-schedule=reminders", "#2", title = "Inline", subtitle = "Notice")
            assertEquals(1000L, inline.stay().toMillis())
            assertEquals(500L, inline.fadeOut().toMillis())
            preview("-schedule=reminders", "finale", title = "Double XP", subtitle = "Final minute")
            val shared = preview("-schedule=promotions", "event", title = "Double XP", subtitle = "Weekend")
            assertEquals(1000L, shared.fadeIn().toMillis())
            assertEquals(1000L, shared.fadeOut().toMillis())
            assertEquals(shared, preview("event", title = "Double XP", subtitle = "Weekend"))
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `a personal preview on a Title-only runtime skips the delayed Actionbar`() {
        val server = MockBukkit.mock()
        val previous = TitleManagerPlugin.versionModuleSelectorFactory
        try {
            TitleManagerPlugin.versionModuleSelectorFactory = {
                VersionModuleSelector(
                    listOf(
                        FixedRuntimeModuleFactory("legacy-spigot-title-api-test") {
                            LegacySpigotTitleOnlyRuntimeAdapter(it, runtimeVersion("1.8.8", "v1_8_R3"))
                        },
                    ),
                )
            }
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val folder = plugin.dataFolder.toPath().createDirectories()
            for (file in listOf("player-list", "welcome-title", "welcome-actionbar", "scoreboard")) {
                val firstJoin = if (file.startsWith("welcome")) "\nfirstJoin: {enabled: false}" else ""
                folder.resolve("$file.yml").writeText("enabled: false\nworlds: {}$firstJoin")
            }
            folder.resolve("announcer.yml").writeText(
                """
                messages:
                  notice:
                    title: News
                    subtitle: Tonight
                    actionbar: {text: Bonus, delay: 2t}
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            val player = CapturingPlayerMock(server, "Alice")
            server.addPlayer(player)
            player.setOp(true)
            server.execute("titlemanager", player, "ann", "preview", "notice")
            performMockBukkitTicks(4)
            awaitNextTitle(player, "News", "Tonight")
            assertNoActionBarWithin(player)
        } finally {
            TitleManagerPlugin.versionModuleSelectorFactory = previous
            MockBukkit.unmock()
        }
    }
}
