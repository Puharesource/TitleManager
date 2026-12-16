import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationResourceProvider
import dev.tarkan.titlemanager.bukkit.configuration.RuntimeConfigurationValidator
import dev.tarkan.titlemanager.bukkit.diagnostics.DiagnosticsStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilities
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilityStatus
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.*
import kotlin.test.*

class HudDesignerSidebarTest {
    @Test
    fun `structured Sidebar keeps omitted fields distinct from explicit empty fields`(@TempDir folder: Path) {
        folder.resolve("scoreboard.yml").writeText("""
            scoreStyle: "&7"
            rows:
              - Simple
              - text: "Balance"
                value: ""
                showScore: true
                scoreStyle: "&6&l"
                fallback: ""
              - value: "%{balance}"
        """.trimIndent())
        val manager = ConfigurationManager(resources, folder)
        val sidebar = manager.scoreboardConfiguration
        assertTrue(sidebar.worlds.isEmpty())
        assertFalse(sidebar.showScores)
        assertEquals("&7", sidebar.scoreStyle)
        val rows = assertNotNull(sidebar.rows)
        assertEquals("Simple", rows.first().text)
        assertNull(rows.first().value)
        assertNull(rows.first().fallback)
        assertNull(rows.first().showScore)
        assertEquals("", rows[1].value)
        assertEquals("", rows[1].fallback)
        assertEquals(true, rows[1].showScore)
        assertEquals("&6&l", rows[1].scoreStyle)
        assertNull(rows.last().text)
        val error = assertFailsWith<ConfigurationException> {
            RuntimeConfigurationValidator().validate(manager, capabilities)
        }
        assertContains(error.message.orEmpty(), "row 3 value")
        assertContains(error.message.orEmpty(), "%{balance}")
    }
    private val examples = Path.of("../../skills/titlemanager-minecraft-config/examples")
    private val resources = ConfigurationResourceProvider { javaClass.classLoader.getResourceAsStream(it) }
    private val capabilities = RuntimeCapabilities("test", "main", listOf(
        RuntimeCapability.TITLES, RuntimeCapability.ACTIONBAR, RuntimeCapability.PLAYER_LIST, RuntimeCapability.SIDEBAR
    ).map { DiagnosticsStatus(it, RuntimeCapabilityStatus.AVAILABLE, "available") })

    @Test
    fun `balance requires Vault economy while the alternate Sidebar loads without providers`(@TempDir folder: Path) {
        val file = folder.resolve("scoreboard.yml")
        examples.resolve("ravenhold-vault/scoreboard.yml").copyTo(file)
        val withBalance = ConfigurationManager(resources, folder)
        RuntimeConfigurationValidator(vaultEconomyAvailable = true).validate(withBalance, capabilities)
        val failure = assertFailsWith<ConfigurationException> {
            RuntimeConfigurationValidator().validate(withBalance, capabilities)
        }
        assertContains(failure.message.orEmpty(), "%{balance}")

        examples.resolve("ravenhold/scoreboard.yml").copyTo(file, overwrite = true)
        val fallback = ConfigurationManager(resources, folder)
        RuntimeConfigurationValidator().validate(fallback, capabilities)
        assertContains(fallback.scoreboardConfiguration.content, "%{online}")
    }

    @Test
    fun `reference counts the blank row and prevents installing a sixteenth line`(@TempDir folder: Path) {
        val example = examples.resolve("ravenhold/scoreboard.yml").readText()
        fun load(extra: Int) {
            val rows = "  Extra\n".repeat(extra)
            folder.resolve("scoreboard.yml").writeText(example.replace("worlds:", rows + "worlds:"))
            RuntimeConfigurationValidator().validate(ConfigurationManager(resources, folder), capabilities)
        }
        load(12)
        val failure = assertFailsWith<ConfigurationException> { load(13) }
        assertContains(failure.message.orEmpty(), "16 lines")
        val reference = examples.parent.resolve("references/configuration.md").readText()
        assertContains(reference, "15 rows")
    }
}
