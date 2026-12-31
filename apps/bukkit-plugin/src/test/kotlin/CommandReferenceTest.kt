import dev.tarkan.titlemanager.bukkit.command.RootSubCommand
import dev.tarkan.titlemanager.bukkit.command.TitleManagerCommand
import dev.tarkan.titlemanager.bukkit.command.TitleManagerSubCommand
import dev.tarkan.titlemanager.bukkit.command.ToggleSubCommand
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.mockbukkit.mockbukkit.MockBukkit
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals

class CommandReferenceTest {
    @Test
    fun `website publishes the installed command tree with its permissions and sender restrictions`() {
        val server = MockBukkit.mock()
        try {
            MockBukkit.load(TitleManagerPlugin::class.java)
            val root = requireNotNull(server.getPluginCommand("titlemanager")).executor as TitleManagerCommand
            val reference = JsonArray(
                root.commands.map { family ->
                    buildJsonObject {
                        put("name", family.name)
                        val actions = when (family) {
                            is RootSubCommand -> family.subCommands.map { it.action(it.name) }
                            is ToggleSubCommand -> family.choices.map { it.command.action(it.name) }
                            else -> listOf(family.action(""))
                        }
                        put("actions", JsonArray(actions))
                    }
                },
            )
            val output = Path.of("build/reports").createDirectories().resolve("commands.json")
            output.writeText(Json { prettyPrint = true }.encodeToString(reference) + "\n")
            assertEquals(Path.of("../../website/vendor/commands.json").readText(), output.readText(), "Refresh the command reference from $output")
        } finally {
            MockBukkit.unmock()
        }
    }

    private fun TitleManagerSubCommand.action(label: String) = buildJsonObject {
        put("name", label)
        put("permission", requireNotNull(permission))
        put("playerOnly", playerOnly)
    }
}
