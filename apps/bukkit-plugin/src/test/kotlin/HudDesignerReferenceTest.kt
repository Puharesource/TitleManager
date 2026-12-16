import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationFiles
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationResourceProvider
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class HudDesignerReferenceTest {
    private val reference = Path.of("../../skills/titlemanager-minecraft-config/references/configuration.md").readText()

    @Test
    fun `reference matches the plugin release models and resources`() {
        val version = System.getProperty("titleManagerVersion")
        assertEquals(
            hudConfigurationGuide(version), reference,
            "Refresh the skill with ./gradlew :apps:bukkit-plugin:generateHudConfigurationGuide"
        )
    }

    @Test
    fun `all shipped configuration sections in the skill reproduce a fresh installation`(@TempDir folder: Path) {
        val resources = ConfigurationResourceProvider { javaClass.classLoader.getResourceAsStream(it) }
        val fresh = folder.resolve("fresh")
        ConfigurationManager(resources, fresh)

        for (file in ConfigurationFiles.SPLIT_CONFIGURATION_FILE_NAMES) {
            val section = reference.substringAfter("## `$file`\n", "").substringBefore("\n## ")
            val yaml = section.substringAfter("```yaml\n", "").substringBefore("\n```")
            assertEquals(fresh.resolve(file).readText().trimEnd().lines().map(String::trimEnd), yaml.lines().map(String::trimEnd), file)
            folder.resolve(file).writeText(yaml)
        }

        val installed = ConfigurationManager(resources, folder)
        assertEquals("en-US", installed.placeholderConfiguration.locale)
        assertContains(reference, "configVersion: 0")
        assertContains(reference, "nether-world")
        assertContains(reference, "`delayMilliseconds` | Long | milliseconds")
        assertContains(reference, "`firstJoin.stay` | Int | ticks")
        assertContains(reference, "`announcements.*.interval` | Long | seconds")
    }
}
