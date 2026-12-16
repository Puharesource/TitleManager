import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationResourceProvider
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.*
import kotlin.test.Test
import kotlin.test.assertEquals

class HudDesignerMigrationTest {
    private val resources = ConfigurationResourceProvider { javaClass.classLoader.getResourceAsStream(it) }
    private val examples = Path.of("../../skills/titlemanager-minecraft-config/examples")

    @Test
    fun `migration keeps custom Sidebar and allows a focused Player list edit before full rollback`(@TempDir temp: Path) {
        val folder = temp.resolve("TitleManager").createDirectory()
        folder.resolve("config.yml").writeText(
            """
            player-list:
              header: "Ravenhold"
              footer: "Enjoy your stay"
            bandwidth:
              player-list-ms-per-tick: 500
            scoreboard:
              title: "Old heading"
            """.trimIndent()
        )
        examples.resolve("ravenhold/scoreboard.yml").copyTo(folder.resolve("scoreboard.yml"))
        val playerList = folder.resolve("player-list.yml").createFile()
        val startingFiles = contents(folder)
        val backup = temp.resolve("backup")
        folder.toFile().copyRecursively(backup.toFile())
        assertEquals(startingFiles, contents(backup))

        val migrated = ConfigurationManager(resources, folder)
        assertEquals("Ravenhold", migrated.playerListConfiguration.header)
        assertEquals("&6Ravenhold", migrated.scoreboardConfiguration.title)
        assertEquals(startingFiles["config.yml"], folder.resolve("config.yml.legacy-backup").readText())

        examples.resolve("migrated/player-list.yml").copyTo(playerList, overwrite = true)
        val edited = ConfigurationManager(resources, folder)
        assertEquals("&6Ravenhold", edited.playerListConfiguration.header)
        assertEquals("Enjoy your stay", edited.playerListConfiguration.footer)
        assertEquals(500L, edited.playerListConfiguration.updateIntervalMilliseconds)
        assertEquals(startingFiles["config.yml"], folder.resolve("config.yml").readText())
        assertEquals(startingFiles["scoreboard.yml"], folder.resolve("scoreboard.yml").readText())

        folder.moveTo(temp.resolve("upgraded"))
        backup.toFile().copyRecursively(folder.toFile())
        assertEquals(startingFiles, contents(folder))
    }

    private fun contents(folder: Path) = folder.listDirectoryEntries().associate { it.name to it.readText() }
}
