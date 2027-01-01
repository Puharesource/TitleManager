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
import java.net.InetAddress
import java.nio.file.Path
import java.sql.DriverManager
import java.sql.SQLException
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.fileSize
import kotlin.io.path.readText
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

class TitleManagerPluginSafeModeTest : TitleManagerPluginMockBukkitTestSupport() {

    @Test
    fun `unused scripts leave the plugin running normally`() {
        val server = MockBukkit.mock()

        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val scriptsDirectory = plugin.dataFolder.toPath().resolve("scripts")
            scriptsDirectory.createDirectories()
            scriptsDirectory.resolve("legacy-script.js").writeText("print('legacy')")

            server.pluginManager.enablePlugin(plugin)

            assertTrue(plugin.isEnabled)
            assertNotNull(TitleManagerServices.findFor(plugin))
            assertEquals("print('legacy')", scriptsDirectory.resolve("legacy-script.js").readText())
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `fixing an unresolved script reference restores service with the script still present`() {
        val server = MockBukkit.mock()

        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val scriptFile = plugin.dataFolder.toPath().resolve("scripts").also { it.createDirectories() }.resolve("legacy-script.js")
            scriptFile.writeText("print('legacy')")
            val list = plugin.dataFolder.toPath().resolve("player-list.yml")
            list.writeText("enabled: true\nheader: '\${legacy-script:Hello}'")

            server.pluginManager.enablePlugin(plugin)
            assertTrue(plugin.isEnabled)
            assertNull(TitleManagerServices.findFor(plugin))

            server.executeConsole("titlemanager", "diagnostics").apply {
                val errors = generateSequence { sender.nextMessage() }.joinToString()
                for (detail in listOf("player-list.yml", "header", "legacy-script")) assertTrue(detail in errors, errors)
            }

            list.writeText("enabled: true\nheader: Hello")

            server.executeConsole("titlemanager", "reload").apply {
                assertTrue(hasSucceeded())
                assertEquals("Reloading TitleManager from safe mode...", sender.nextMessage())
                assertEquals("Reload finished. TitleManager is now running normally.", sender.nextMessage())
                assertNull(sender.nextMessage())
            }

            assertNotNull(TitleManagerServices.findFor(plugin))
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `plugin enters safe mode during Bukkit startup when configuration is invalid`() {
        val server = MockBukkit.mock()

        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val pluginVersion = plugin.pluginVersion
            writeInvalidAdvancedConfig(plugin.dataFolder.toPath().resolve("advanced.yml"))

            server.pluginManager.enablePlugin(plugin)

            assertTrue(plugin.isEnabled)
            assertNotNull(server.getPluginCommand("titlemanager"))
            assertNull(TitleManagerServices.findFor(plugin))

            server.executeConsole("titlemanager").apply {
                assertTrue(hasSucceeded())
                assertEquals("TitleManager is running in safe mode because configuration failed to load.", sender.nextMessage())
                assertTrue(sender.nextMessage()!!.contains("Failed to load configuration file 'advanced.yml'"))
                assertEquals("Available safe-mode commands: /tm version, /tm diagnostics, /tm reload", sender.nextMessage())
                assertNull(sender.nextMessage())
            }

            server.executeConsole("titlemanager", "diagnostics").apply {
                assertTrue(hasSucceeded())
                assertEquals("TitleManager diagnostics", sender.nextMessage())
                assertEquals("Mode: safe-mode", sender.nextMessage())
                assertEquals("Plugin version: $pluginVersion", sender.nextMessage())
                assertTrue(sender.nextMessage()!!.startsWith("Server: "))
                assertTrue(sender.nextMessage()!!.startsWith("Bukkit API:"))
                assertEquals("Version module: unavailable (runtime not started)", sender.nextMessage())
                assertEquals("Version module threading: inactive", sender.nextMessage())
                assertEquals("Scheduler: inactive (safe mode)", sender.nextMessage())
                assertEquals("Loaded animation files: 0", sender.nextMessage())
                assertEquals("Registered animation placeholders: 0", sender.nextMessage())
                assertTrue(sender.nextMessage()!!.contains("runtime-features=unavailable"))
                assertTrue(sender.nextMessage()!!.contains("PlaceholderAPI=inactive"))
                assertEquals("Validation errors:", sender.nextMessage())
                assertTrue(sender.nextMessage()!!.contains("Failed to load configuration file 'advanced.yml'"))
                assertNull(sender.nextMessage())
            }

            server.executeConsole("titlemanager", "version").apply {
                assertTrue(hasSucceeded())
                assertEquals("TitleManager v$pluginVersion is running in safe mode.", sender.nextMessage())
                assertNull(sender.nextMessage())
            }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `safe mode help and shortcuts respect individual player permissions`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            writeInvalidAdvancedConfig(plugin.dataFolder.toPath().resolve("advanced.yml"))
            server.pluginManager.enablePlugin(plugin)
            val player = server.addPlayer("Helper")

            fun replies(vararg args: String): List<String> {
                assertTrue(server.execute("titlemanager", player, *args).hasSucceeded())
                return generateSequence { player.nextMessage() }.toList()
            }

            assertEquals(listOf("You do not have permission to use any TitleManager commands."), replies())
            player.addAttachment(plugin, "titlemanager.command.version", true)
            assertEquals(listOf("Available safe-mode commands: /tm version"), replies("unknown"))
            assertEquals(listOf("TitleManager v${plugin.pluginVersion} is running in safe mode."), replies("V"))
            assertTrue("titlemanager.command.diagnostics" in replies("diag").single())

            player.addAttachment(plugin, "titlemanager.command.diagnostics", true)
            assertTrue(replies("diag").any { "advanced.yml" in it })
            val help = replies()
            assertTrue(help.any { "advanced.yml" in it })
            assertEquals("Available safe-mode commands: /tm version, /tm diagnostics", help.last())
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `plugin enters safe mode when legacy Spigot fallback cannot support enabled player-list`() {
        val server = MockBukkit.mock()

        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.versionModuleSelectorFactory = {
                VersionModuleSelector(
                    listOf(
                        FixedRuntimeModuleFactory("legacy-spigot-api-test") { bukkitServer ->
                            LegacySpigotRuntimeAdapter(bukkitServer, runtimeVersion("1.12.2", "v1_12_R1"))
                        },
                    ),
                )
            }

            plugin.dataFolder.resolve("player-list.yml").writeText("enabled: true\nheader: Requested")
            server.pluginManager.enablePlugin(plugin)

            assertTrue(plugin.isEnabled)
            server.executeConsole("titlemanager", "diagnostics").apply {
                assertTrue(hasSucceeded())
                val messages = generateSequence { sender.nextMessage() }.toList()
                assertTrue(messages.contains("Mode: safe-mode"))
                assertTrue(messages.any { it.contains("Version module: legacy-spigot-api") })
                assertTrue(messages.any { it.contains("player-list=unavailable (player-list header/footer requires Spigot 1.16.2–1.16.5, Bukkit 1.17+ or a direct NMS module)") })
                assertTrue(messages.any { it.contains("player-list headers and footers requires capability 'player-list'") })
                assertTrue(messages.any { it.contains("player-list header/footer requires Spigot 1.16.2–1.16.5, Bukkit 1.17+ or a direct NMS module") })
                assertTrue(messages.none { it.contains("welcome titles requires capability 'titles'") })
                assertTrue(messages.none { it.contains("welcome actionbars requires capability 'actionbar'") })
                assertTrue(messages.none { it.contains("scoreboards requires capability 'sidebar'") })
            }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `plugin enters safe mode when title-only legacy Spigot fallback cannot support enabled actionbar and player-list`() {
        val server = MockBukkit.mock()

        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.versionModuleSelectorFactory = {
                VersionModuleSelector(
                    listOf(
                        FixedRuntimeModuleFactory("legacy-spigot-title-api-test") { bukkitServer ->
                            LegacySpigotTitleOnlyRuntimeAdapter(bukkitServer, runtimeVersion("1.8.8", "v1_8_R3"))
                        },
                    ),
                )
            }

            plugin.dataFolder.resolve("player-list.yml").writeText("enabled: true\nheader: Requested")
            plugin.dataFolder.resolve("welcome.yml").writeText("enabled: true\nvariants: {greeting: {title: Hello, actionbar: Requested}}")
            server.pluginManager.enablePlugin(plugin)

            assertTrue(plugin.isEnabled)
            server.executeConsole("titlemanager", "diagnostics").apply {
                assertTrue(hasSucceeded())
                val messages = generateSequence { sender.nextMessage() }.toList()
                assertTrue(messages.contains("Mode: safe-mode"))
                assertTrue(messages.any { it.contains("Version module: legacy-spigot-title-api") })
                assertTrue(messages.any { it.contains("actionbar=unavailable (actionbar requires Spigot 1.12+ or a direct NMS module)") })
                assertTrue(messages.any { it.contains("welcome actionbars requires capability 'actionbar'") })
                assertTrue(messages.any { it.contains("actionbar requires Spigot 1.12+ or a direct NMS module") })
                assertTrue(messages.any { it.contains("player-list headers and footers requires capability 'player-list'") })
                assertTrue(messages.none { it.contains("welcome titles requires capability 'titles'") })
                assertTrue(messages.none { it.contains("scoreboards requires capability 'sidebar'") })
            }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `safe mode reload recovers full runtime after configuration is fixed`() {
        val server = MockBukkit.mock()

        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val pluginVersion = plugin.pluginVersion
            val advancedConfigFile = plugin.dataFolder.toPath().resolve("advanced.yml")
            writeInvalidAdvancedConfig(advancedConfigFile)

            server.pluginManager.enablePlugin(plugin)
            assertTrue(plugin.isEnabled)

            server.executeConsole("titlemanager").apply {
                assertTrue(hasSucceeded())
                assertEquals("TitleManager is running in safe mode because configuration failed to load.", sender.nextMessage())
                assertTrue(sender.nextMessage()!!.contains("Failed to load configuration file 'advanced.yml'"))
                assertEquals("Available safe-mode commands: /tm version, /tm diagnostics, /tm reload", sender.nextMessage())
                assertNull(sender.nextMessage())
            }

            val defaultAdvancedConfig = requireNotNull(plugin.getResource("DefaultConfigs/advanced.yml")) {
                "Missing bundled advanced.yml default config"
            }.reader().use { it.readText() }
            advancedConfigFile.writeText(defaultAdvancedConfig)

            val operator = server.addPlayer("Operator")
            server.execute("titlemanager", operator, "reload")
            assertNull(TitleManagerServices.findFor(plugin))
            assertTrue("titlemanager.command.reload" in operator.nextMessage().orEmpty())
            assertNull(operator.nextMessage())

            operator.addAttachment(plugin, "titlemanager.command.reload", true)
            assertTrue(server.execute("titlemanager", operator, "reload").hasSucceeded())
            assertEquals("Reloading TitleManager from safe mode...", operator.nextMessage())
            assertEquals("Reload finished. TitleManager is now running normally.", operator.nextMessage())
            assertNull(operator.nextMessage())
            assertNotNull(TitleManagerServices.findFor(plugin))

            server.executeConsole("titlemanager", "version").apply {
                assertTrue(hasSucceeded())
                val versionMessage = sender.nextMessage()!!
                assertTrue(versionMessage.contains("Running TitleManager"))
                assertTrue(versionMessage.contains("v$pluginVersion"))
                assertNull(sender.nextMessage())
            }

            val player = server.addPlayer("Recovered")
            player.setOp(true)
            val playerStorage = plugin.runtime.storage

            assertNotNull(playerStorage.get(player.uniqueId))
            server.execute("titlemanager", player, "sidebar", "toggle").apply {
                assertTrue(hasSucceeded())
            }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `safe mode reload failure keeps plugin in safe mode`() {
        val server = MockBukkit.mock()

        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val pluginVersion = plugin.pluginVersion
            writeInvalidAdvancedConfig(plugin.dataFolder.toPath().resolve("advanced.yml"))

            server.pluginManager.enablePlugin(plugin)
            assertTrue(plugin.isEnabled)

            server.executeConsole("titlemanager", "reload").apply {
                assertTrue(hasSucceeded())
                assertEquals("Reloading TitleManager from safe mode...", sender.nextMessage())
                assertEquals("Reload failed. TitleManager is still running in safe mode.", sender.nextMessage())
                assertTrue(sender.nextMessage()!!.contains("Failed to load configuration file 'advanced.yml'"))
                assertNull(sender.nextMessage())
            }

            server.executeConsole("titlemanager", "version").apply {
                assertTrue(hasSucceeded())
                assertEquals("TitleManager v$pluginVersion is running in safe mode.", sender.nextMessage())
                assertNull(sender.nextMessage())
            }
        } finally {
            MockBukkit.unmock()
        }
    }
}
