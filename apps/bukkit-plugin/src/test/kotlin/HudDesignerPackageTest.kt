import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationResourceProvider
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

class HudDesignerPackageTest {
    @Test
    fun `fresh designs load without filling missing files from the plugin`(@TempDir folder: Path) {
        val designs = Path.of("../../skills/titlemanager-minecraft-config/examples/designs").toFile()
        val packages = designs.listFiles().orEmpty().filter { it.isDirectory }
        assertTrue(packages.isNotEmpty(), "No fresh installation packages in $designs")
        for (design in packages) {
            val installed = folder.resolve(design.name)
            design.copyRecursively(installed.toFile())
            val noDefaults = ConfigurationResourceProvider { fail("${design.name} needs a default from $it") }
            val configuration = ConfigurationManager(noDefaults, installed)
            assertTrue(configuration.advancedConfiguration.usingConfig, design.name)
        }
    }
}
