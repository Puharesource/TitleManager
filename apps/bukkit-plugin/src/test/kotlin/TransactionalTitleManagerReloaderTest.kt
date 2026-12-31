import dev.tarkan.titlemanager.bukkit.api.TitleManagerApi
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
            assertNull(server.servicesManager.load(TitleManagerApi::class.java))
            list.writeText("header: 'Welcome'")
            plugin.reload()
            val api = assertNotNull(server.servicesManager.load(TitleManagerApi::class.java))
            list.writeText(active)
            val failure = assertFailsWith<ConfigurationException> { plugin.reload() }
            assertContains(failure.message.orEmpty(), "banner.txt")
            assertContains(failure.message.orEmpty(), "usingBungeeCord")
            assertSame(api, server.servicesManager.load(TitleManagerApi::class.java))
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
            assertNull(server.servicesManager.load(TitleManagerApi::class.java))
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
            plugin.versionModuleSelectorFactory = {
                val missing = DiagnosticsStatus(RuntimeCapability.SIDEBAR, RuntimeCapabilityStatus.UNAVAILABLE, "No Sidebar")
                val adapter = ThreadRecordingRuntimeModule(capabilities = ThreadRecordingRuntimeModule.runtimeCapabilities(sidebar = missing))
                adapters += adapter
                VersionModuleSelector(listOf(ThreadRecordingRuntimeModuleFactory(adapter)))
            }
            server.pluginManager.enablePlugin(plugin)
            repeat(2) {
                assertNull(server.servicesManager.load(TitleManagerApi::class.java))
                assertEquals(listOf("module-close"), adapters.last().operations.toList())
                plugin.reload()
            }
            plugin.dataFolder.resolve("config.yml").writeText("schemaVersion: 1\nmode: api-only")
            plugin.reload()
            assertNotNull(server.servicesManager.load(TitleManagerApi::class.java))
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
