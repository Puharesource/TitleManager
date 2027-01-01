import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.bukkit.diagnostics.DiagnosticsStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilityStatus
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.VersionModuleSelector
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

class TransactionalTitleManagerReloaderTest : TitleManagerPluginMockBukkitTestSupport() {
    @Test
    fun `failed first imports preserve the live rotation and the same candidate can be retried`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val folder = plugin.dataFolder
            folder.mkdirs()
            val announcements = folder.resolve("announcements.yml")
            val rotation = """
                enabled: true
                schedules:
                  news:
                    initialDelay: 5t
                    interval: 10t
                    persistSelection: false
                    messages: [{chat: [First]}, {chat: [Second]}]
            """.trimIndent()
            announcements.writeText(rotation)
            val history = folder.resolve("announcement-history.json")
            history.writeText("broken")
            server.pluginManager.enablePlugin(plugin)
            val player = server.addPlayer("Bob")
            server.scheduler.performTicks(5)
            assertEquals("First", player.nextMessage())
            announcements.writeText(rotation.replace("false", "true").replace("First", "New"))
            assertFailsWith<ConfigurationException> { plugin.reload() }
            server.scheduler.performTicks(10)
            assertEquals("Second", player.nextMessage())
            history.writeText("{}")
            val timers = folder.resolve("countdown-state.json")
            timers.writeText("broken")
            folder.resolve("countdowns.yml").writeText("countdowns: {gate: {duration: 50t, persistent: true}}")
            assertFailsWith<ConfigurationException> { plugin.reload() }
            server.scheduler.performTicks(10)
            assertEquals("First", player.nextMessage())
            timers.writeText("[]")
            plugin.reload()
            server.scheduler.performTicks(10)
            assertEquals("Second", player.nextMessage())
            server.scheduler.performTicks(10)
            assertEquals("New", player.nextMessage())
            assertNull(player.nextMessage())
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `startup and reload require providers only in reachable animation frames`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val folder = plugin.dataFolder
            folder.resolve("animations").mkdirs()
            folder.resolve("animations/banner.txt").writeText("[10]%{server-name}")
            folder.resolve("advanced.yml").writeText("usingBungeeCord: false")
            val list = folder.resolve("player-list.yml")
            val active = "header: '\${banner}'"
            list.writeText(active)
            server.pluginManager.enablePlugin(plugin)
            assertNull(TitleManagerServices.findFor(plugin))
            list.writeText("header: 'Welcome'")
            plugin.reload()
            val api = assertNotNull(TitleManagerServices.findFor(plugin))
            list.writeText(active)
            val failure = assertFailsWith<ConfigurationException> { plugin.reload() }
            assertContains(failure.message.orEmpty(), "banner.txt")
            assertContains(failure.message.orEmpty(), "usingBungeeCord")
            assertSame(api, TitleManagerServices.findFor(plugin))
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `missing gradients in legacy Player list animations block startup before a player joins`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.dataFolder.mkdirs()
            plugin.dataFolder.resolve("config.yml").writeText("player-list:\n  header: '\${cycle:absent}'")
            server.pluginManager.enablePlugin(plugin)
            assertNull(TitleManagerServices.findFor(plugin))
            val messages = server.executeConsole("titlemanager").sender
            messages.nextMessage()
            assertContains(messages.nextMessage().orEmpty(), "No gradient with name 'absent' found")
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `each failed preparation releases its adapter and successful recovery keeps its own until disable`() {
        val server = MockBukkit.mock()
        val adapters = mutableListOf<ThreadRecordingRuntimeModule>()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.dataFolder.mkdirs()
            plugin.dataFolder.resolve("config.yml").writeText("schemaVersion: 1")
            plugin.dataFolder.resolve("sidebar.yml").writeText("enabled: true\nrows: [Ready]")
            plugin.versionModuleSelectorFactory = {
                val missing = DiagnosticsStatus(RuntimeCapability.SIDEBAR, RuntimeCapabilityStatus.UNAVAILABLE, "No Sidebar")
                val adapter = ThreadRecordingRuntimeModule(capabilities = ThreadRecordingRuntimeModule.runtimeCapabilities(sidebar = missing))
                adapters += adapter
                VersionModuleSelector(listOf(ThreadRecordingRuntimeModuleFactory(adapter)))
            }
            server.pluginManager.enablePlugin(plugin)
            repeat(2) {
                assertNull(TitleManagerServices.findFor(plugin))
                assertEquals(listOf("module-close"), adapters.last().operations.toList())
                plugin.reload()
            }
            plugin.dataFolder.resolve("config.yml").writeText("schemaVersion: 1\nmode: api-only")
            plugin.reload()
            assertNotNull(TitleManagerServices.findFor(plugin))
            plugin.reload()
            assertEquals(4, adapters.size)
            assertEquals(emptyList(), adapters.last().operations.toList())
            server.pluginManager.disablePlugin(plugin)
            adapters.forEach { assertEquals(listOf("module-close"), it.operations.toList()) }
        } finally {
            MockBukkit.unmock()
        }
    }
}
