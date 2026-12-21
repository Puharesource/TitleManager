import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationFiles
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.util.zip.ZipFile
import kotlin.io.path.bufferedReader
import kotlin.io.path.isDirectory
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals

class ConfigurationSchemaPackageTest {
    @TempDir lateinit var fresh: Path
    private val version = System.getProperty("titleManagerVersion")
    private val release = System.getenv("TITLEMANAGER_RELEASE_TAG") ?: version
    private val directory = "titlemanager-schemas-$release"

    @Test
    fun `the release archive has the current schema for every split configuration`() {
        val files = with(ConfigurationFiles) {
            SPLIT_CONFIGURATION_FILE_NAMES + listOf(
                ICONS_CONFIGURATION_FILE_NAME,
                STYLES_CONFIGURATION_FILE_NAME,
                WELCOME_CONFIGURATION_FILE_NAME,
            )
        }
        val names = files.map { it.removeSuffix(".yml") + ".schema.json" }
        generateConfigurationSchemas(version, fresh)
        ZipFile("../../build/distributions/$directory.zip").use { zip ->
            val entries = zip.entries().asSequence().filterNot { it.isDirectory }.toList()
            val contents = names + "vscode-settings.json" + "example/plugins/TitleManager/welcome-title.yml"
            assertEquals(contents.map { "$directory/$it" }.sorted(), entries.map { it.name }.sorted())
            for (name in names) {
                val entry = requireNotNull(zip.getEntry("$directory/$name")) { "Missing $name in $directory" }
                val archived = zip.getInputStream(entry).bufferedReader().use { it.readText() }
                assertEquals(fresh.resolve(name).readText(), archived, "Stale $name in $directory")
            }
        }
    }
}
