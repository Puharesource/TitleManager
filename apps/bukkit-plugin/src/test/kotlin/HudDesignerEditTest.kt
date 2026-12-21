import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationResourceProvider
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.copyTo
import kotlin.io.path.createDirectories
import kotlin.io.path.createDirectory
import kotlin.io.path.invariantSeparatorsPathString
import kotlin.io.path.isRegularFile
import kotlin.io.path.readText
import kotlin.io.path.relativeTo
import kotlin.io.path.walk
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals

class HudDesignerEditTest {
    private val examples = Path.of("../../skills/titlemanager-minecraft-config/examples")
    private val resources = ConfigurationResourceProvider { javaClass.classLoader.getResourceAsStream(it) }

    @Test
    fun `Ravenhold edit changes only the returning Title and can be undone`(@TempDir temp: Path) {
        val folder = temp.resolve("TitleManager")
        val welcome = folder.resolve("welcome-title.yml")
        folder.createDirectories()
        examples.resolve("welcome-title.yml").copyTo(welcome)
        ConfigurationManager(resources, folder)
        folder.resolve("animations").createDirectory()
        for (path in listOf("scoreboard.yml", "player-list.yml", "animations/ravenhold.txt")) {
            examples.resolve("ravenhold/$path").copyTo(folder.resolve(path), overwrite = true)
        }
        val original = contents(folder)
        val backup = welcome.copyTo(temp.resolve("welcome-title.yml"))

        val delivery = contents(examples.resolve("returning-title"))
        assertEquals(setOf("welcome-title.yml"), delivery.keys)
        welcome.writeText(delivery.getValue("welcome-title.yml"))
        val edited = ConfigurationManager(resources, folder).welcomeTitleConfiguration
        assertEquals("Welcome home", edited.title)
        assertEquals("Welcome to Ravenhold", edited.firstJoin.title)
        val expected = original.getValue("welcome-title.yml").replace("Welcome back", "Welcome home")
        assertEquals(original + ("welcome-title.yml" to expected), contents(folder))

        backup.copyTo(welcome, overwrite = true)
        assertEquals("Welcome back", ConfigurationManager(resources, folder).welcomeTitleConfiguration.title)
        assertEquals(original, contents(folder))
    }

    private fun contents(folder: Path) = Files.walk(folder).use { paths ->
        paths.filter { it.isRegularFile() }.toList().associate { it.relativeTo(folder).invariantSeparatorsPathString to it.readText() }
    }
}
