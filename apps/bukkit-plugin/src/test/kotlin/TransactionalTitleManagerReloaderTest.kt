import dev.tarkan.titlemanager.bukkit.api.TitleManagerApi
import dev.tarkan.titlemanager.bukkit.diagnostics.DiagnosticsStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilityStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.VersionModuleSelector
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class TransactionalTitleManagerReloaderTest : TitleManagerPluginMockBukkitTestSupport() {
    @Test
    fun `each failed preparation releases its adapter and successful recovery keeps its own until disable`() {
        val server = MockBukkit.mock()
        val previous = TitleManagerPlugin.versionModuleSelectorFactory
        val adapters = mutableListOf<ThreadRecordingRuntimeModule>()
        try {
            TitleManagerPlugin.versionModuleSelectorFactory = {
                val missing = DiagnosticsStatus(RuntimeCapability.SIDEBAR, RuntimeCapabilityStatus.UNAVAILABLE, "No Sidebar")
                val adapter = ThreadRecordingRuntimeModule(capabilities = ThreadRecordingRuntimeModule.runtimeCapabilities(sidebar = missing))
                adapters += adapter
                VersionModuleSelector(listOf(ThreadRecordingRuntimeModuleFactory(adapter)))
            }
            val plugin = MockBukkit.load(TitleManagerPlugin::class.java)
            repeat(2) {
                assertNull(server.servicesManager.load(TitleManagerApi::class.java))
                assertEquals(listOf("module-close"), adapters.last().operations.toList())
                plugin.reload()
            }
            plugin.dataFolder.resolve("advanced.yml").writeText("usingConfig: false")
            plugin.reload()
            assertNotNull(server.servicesManager.load(TitleManagerApi::class.java))
            plugin.reload()
            assertEquals(4, adapters.size)
            assertEquals(emptyList(), adapters.last().operations.toList())
            server.pluginManager.disablePlugin(plugin)
            adapters.forEach { assertEquals(listOf("module-close"), it.operations.toList()) }
        } finally {
            TitleManagerPlugin.versionModuleSelectorFactory = previous
            MockBukkit.unmock()
        }
    }
}
