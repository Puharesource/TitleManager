import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import me.clip.placeholderapi.PlaceholderAPI
import net.milkbowl.vault.economy.Economy
import net.milkbowl.vault.permission.Permission
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.bukkit.plugin.PluginDescriptionFile
import org.bukkit.plugin.ServicePriority
import org.junit.jupiter.api.io.TempDir
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import org.mockbukkit.mockbukkit.plugin.MockBukkitURLClassLoader
import java.io.File
import java.util.jar.JarFile
import kotlin.test.Test
import kotlin.test.assertContains

class PackagedProvidersTest : TitleManagerPluginMockBukkitTestSupport() {
    @TempDir
    lateinit var plugins: File

    @Test
    fun `a permission provider without groups does not activate Vault`() = packaged { plugin ->
        val permissions = mockk<Permission>()
        every { permissions.isEnabled } returns true
        every { permissions.hasGroupSupport() } returns false
        servicesManager.register(Permission::class.java, permissions, MockBukkit.createMockPlugin("Vault"), ServicePriority.Normal)
        pluginManager.enablePlugin(plugin)
        assertContains(diagnostics(), "Vault=inactive (economy=inactive, permissions=active/no-groups)")
    }

    @Test
    fun `missing APIs leave optional fields usable and report missing services`() = packaged(hideApis = true) { plugin ->
        MockBukkit.createMockPlugin("PlaceholderAPI")
        plugin.dataFolder.resolve("player-list.yml").writeText(
            "header: '%{balance|default:free} %{group|default:guest}'\nfooter: '%{papi:hud_rank|default:visitor}'",
        )
        pluginManager.enablePlugin(plugin)
        val alice = CapturingPlayerMock(this, "Alice")
        addPlayer(alice)
        awaitNextPlayerList(alice, "free guest", "visitor")
        val report = diagnostics()
        assertContains(report, "PlaceholderAPI=inactive")
        assertContains(report, "Vault=inactive (economy=inactive, permissions=inactive)")
        assertContains(report.lineSequence().first { "External lookup PlaceholderAPI hud" in it }, "missing=1")
    }

    @Test
    fun `a failed provider is distinct from an unresolved expansion and recovers after reload`() = packaged { plugin ->
        val vault = MockBukkit.createMockPlugin("Vault")
        val economy = mockk<Economy>()
        val permissions = mockk<Permission>()
        var failed = true
        every { economy.isEnabled } returns true
        every { economy.getBalance(any<Player>()) } answers { if (failed) error("economy offline") else 1250.5 }
        every { permissions.isEnabled } returns true
        every { permissions.hasGroupSupport() } returns true
        every { permissions.getPrimaryGroup(any<Player>()) } returns "Builder"
        servicesManager.register(Economy::class.java, economy, vault, ServicePriority.Normal)
        servicesManager.register(Permission::class.java, permissions, vault, ServicePriority.Normal)
        MockBukkit.createMockPlugin("PlaceholderAPI")
        mockkStatic(PlaceholderAPI::class)
        try {
            every { PlaceholderAPI.setPlaceholders(any<Player>(), any<String>()) } answers {
                when (val token = secondArg<String>()) {
                    "%hud_rank%" -> if (failed) error("expansion offline") else "Guide"
                    else -> token
                }
            }
            plugin.dataFolder.resolve("player-list.yml").writeText(
                "header: '%{money|default:free} %{group-name}'\nfooter: '%{papi:hud_rank|default:visitor} %{papi:missing_rank|default:unknown}'",
            )
            pluginManager.enablePlugin(plugin)
            val alice = CapturingPlayerMock(this, "Alice")
            addPlayer(alice)
            awaitNextPlayerList(alice, "free Builder", "visitor unknown")
            val report = diagnostics()
            assertContains(report, "Vault=active (economy=active, permissions=active/groups)")
            assertContains(report, "PlaceholderAPI=active")
            assertContains(report.lineSequence().first { "External lookup Vault balance" in it }, "failed=1")
            assertContains(report.lineSequence().first { "External lookup PlaceholderAPI hud" in it }, "failed=1")
            assertContains(report.lineSequence().first { "External lookup PlaceholderAPI missing" in it }, "unresolved=1")
            failed = false
            executeConsole("titlemanager", "reload")
            awaitNextPlayerList(alice, "1,250.5 Builder", "Guide unknown")
        } finally {
            unmockkStatic(PlaceholderAPI::class)
        }
    }

    @Test
    fun `reload validates only enabled Vault services and preserves the previous display on rejection`() = packaged { plugin ->
        val vault = MockBukkit.createMockPlugin("Vault")
        val economy = mockk<Economy>()
        val permissions = mockk<Permission>()
        every { economy.isEnabled } returns false
        every { economy.getBalance(any<Player>()) } returns 100.0
        every { permissions.isEnabled } returns true
        every { permissions.hasGroupSupport() } returns true
        every { permissions.getPrimaryGroup(any<Player>()) } returns "Builder"
        servicesManager.register(Economy::class.java, economy, vault, ServicePriority.Normal)
        servicesManager.register(Permission::class.java, permissions, vault, ServicePriority.Normal)
        val file = plugin.dataFolder.resolve("player-list.yml")
        file.writeText("header: '%{balance|default:free} %{group}'")
        pluginManager.enablePlugin(plugin)
        assertContains(diagnostics(), "Vault=partial (economy=inactive, permissions=active/groups)")
        val alice = CapturingPlayerMock(this, "Alice")
        addPlayer(alice)
        awaitNextPlayerList(alice, "free Builder")
        file.writeText("header: '%{balance} %{group}'")
        val result = executeConsole("titlemanager", "reload")
        assertContains(generateSequence { result.sender.nextMessage() }.joinToString("\n"), "Vault economy")
        val bob = CapturingPlayerMock(this, "Bob")
        addPlayer(bob)
        awaitNextPlayerList(bob, "free Builder")
        every { economy.isEnabled } returns true
        every { permissions.isEnabled } returns false
        file.writeText("header: '%{balance} %{group|default:guest}'")
        executeConsole("titlemanager", "reload")
        assertContains(diagnostics(), "Vault=partial (economy=active, permissions=inactive)")
        awaitNextPlayerList(alice, "100 guest")
    }

    private fun ServerMock.diagnostics(): String {
        val result = executeConsole("titlemanager", "diagnostics")
        return generateSequence { result.sender.nextMessage() }.joinToString("\n")
    }

    private fun packaged(hideApis: Boolean = false, run: ServerMock.(Plugin) -> Unit) {
        val jar = File(System.getProperty("validator.jar"))
        val description = JarFile(jar).use { PluginDescriptionFile(it.getInputStream(it.getJarEntry("plugin.yml"))) }
        // MockBukkit delegates to the test classpath first. Hide unpackaged plugin classes.
        val parent = object : ClassLoader(javaClass.classLoader) {
            override fun loadClass(name: String, resolve: Boolean): Class<*> {
                if (name.startsWith("dev.tarkan.titlemanager.")) throw ClassNotFoundException(name)
                if (hideApis && (name.startsWith("net.milkbowl.vault.") || name.startsWith("me.clip.placeholderapi."))) {
                    throw ClassNotFoundException(name)
                }
                return super.loadClass(name, resolve)
            }
        }
        plugins.resolve("bStats").mkdir()
        plugins.resolve("bStats/config.yml").writeText("enabled: false")
        val data = plugins.resolve("TitleManager").apply { mkdir() }
        data.resolve("advanced.yml").writeText("usingConfig: true\ncheckForUpdates: false")
        val server = MockBukkit.mock()
        MockBukkitURLClassLoader(jar, parent, server, description, data).use { loader ->
            try {
                val plugin = loader.loadClass(description.main).getConstructor().newInstance() as Plugin
                server.pluginManager.registerLoadedPlugin(plugin)
                server.run(plugin)
            } finally {
                MockBukkit.unmock()
            }
        }
    }
}
