import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationFiles
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.util.zip.ZipFile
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
                GLOBAL_FILE_NAME,
                PLACEHOLDER_CONFIGURATION_FILE_NAME,
                ICONS_CONFIGURATION_FILE_NAME,
                STYLES_CONFIGURATION_FILE_NAME,
                WELCOME_CONFIGURATION_FILE_NAME,
                "scoreboard.yml",
                "announcer.yml",
                "hooks.yml",
            )
        }
        val names = files.map { it.removeSuffix(".yml") + ".schema.json" }
        generateConfigurationSchemas(version, fresh)
        ZipFile("../../build/distributions/$directory.zip").use { zip ->
            val entries = zip.entries().asSequence().filterNot { it.isDirectory }.toList()
            val examples = listOf("welcome-title.yml", "sidebar.yml", "animations/route.txt")
            val contents = names + "vscode-settings.json" + examples.map { "example/plugins/TitleManager/$it" }
            assertEquals(contents.map { "$directory/$it" }.sorted(), entries.map { it.name }.sorted())
            val settings = zip.getInputStream(zip.getEntry("$directory/vscode-settings.json")).bufferedReader().use { it.readText() }
            val mappings = Json.parseToJsonElement(settings).jsonObject.getValue("yaml.schemas").jsonObject
            for (file in listOf("config", "placeholders", "placeholder", "scoreboard", "sidebar", "announcer", "announcements", "hooks", "integrations")) {
                assertEquals("**/plugins/TitleManager/$file.yml", mappings.getValue("./$directory/$file.schema.json").jsonPrimitive.content)
            }
            for (name in names) {
                val entry = requireNotNull(zip.getEntry("$directory/$name")) { "Missing $name in $directory" }
                val archived = zip.getInputStream(entry).bufferedReader().use { it.readText() }
                assertEquals(fresh.resolve(name).readText(), archived, "Stale $name in $directory")
            }
        }
    }
}
