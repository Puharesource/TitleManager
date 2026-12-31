import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.bukkit.metrics.MetricsService
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.bstats.bukkit.Metrics
import org.bstats.charts.CustomChart
import org.junit.jupiter.api.io.TempDir
import org.mockbukkit.mockbukkit.MockBukkit
import java.nio.file.Path
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class MetricsTest {
    @Test
    fun `shared opt-out stops the reporter and malformed settings fail closed`(@TempDir folder: Path) {
        val server = MockBukkit.mock()
        val shared = folder.resolve("config.yml")
        val client = mockk<Metrics>(relaxUnitFun = true)
        var starts = 0
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.metricsFactory = {
                MetricsService(plugin, shared) {
                    starts++
                    client
                }
            }
            fun status(expected: String) {
                val command = server.executeConsole("titlemanager", "diagnostics")
                val messages = generateSequence { command.sender.nextMessage() }.toList()
                assertTrue(messages.any { it.contains("Metrics=$expected (bStats)") }, "messages=$messages")
            }

            shared.writeText("enabled: false")
            server.pluginManager.enablePlugin(plugin)
            status("disabled")
            assertEquals(0, starts)

            shared.writeText("enabled: true")
            plugin.reload()
            status("active")
            repeat(5) { plugin.reload() }
            assertEquals(1, starts)
            shared.writeText("enabled: false")
            plugin.reload()
            status("disabled")
            verify(exactly = 1) { client.shutdown() }

            shared.writeText("enabled: 'false'")
            plugin.reload()
            status("unavailable")
            assertEquals(1, starts)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `charts expose bounded configuration categories only from accepted loads`(@TempDir folder: Path) {
        val server = MockBukkit.mock()
        val charts = mutableListOf<CustomChart>()
        val client = mockk<Metrics>(relaxUnitFun = true)
        every { client.addCustomChart(capture(charts)) } returns Unit
        fun sample(): Map<String, String> {
            assertEquals(14, charts.size)
            return charts.associate { chart ->
                val request = chart.getRequestJsonObject({ _, cause -> throw cause }, true)
                val json = Json.parseToJsonElement(request.toString()).jsonObject
                val data = json.getValue("data").jsonObject
                assertEquals(setOf("chartId", "data"), json.keys)
                assertEquals(setOf("value"), data.keys)
                json.getValue("chartId").jsonPrimitive.content to data.getValue("value").jsonPrimitive.content
            }
        }

        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.metricsFactory = { MetricsService(plugin, folder.resolve("config.yml")) { client } }
            server.pluginManager.enablePlugin(plugin)
            val defaults = mapOf(
                "servers_using_config" to "true",
                "servers_using_player_list" to "true",
                "servers_using_scoreboard" to "true",
                "servers_using_announcer" to "false",
                "servers_using_bungeecord_features" to "false",
                "servers_using_welcomes" to "true",
                "servers_using_background_actionbar" to "false",
                "servers_using_boss_bars" to "false",
                "servers_using_countdowns" to "false",
                "servers_using_placeholderapi" to "false",
                "servers_using_vault" to "false",
                "servers_using_legacy_config" to "false",
                "servers_using_custom_animations" to "false",
                "text_format" to "minimessage",
            )
            assertEquals(defaults, sample())

            val files = plugin.dataFolder
            files.resolve("config.yml").writeText("schemaVersion: 1\nformatting: {textFormat: mixed}\nintegrations: {bungeeCord: true}")
            files.resolve("actionbar.yml").writeText("enabled: true\ntext: 'Private %{papi:secret_prefix} %{badge}'")
            files.resolve("placeholders.yml").writeText("aliases: {badge: '%{balance|default:Hidden}'}")
            files.resolve("boss-bars.yml").writeText("enabled: true")
            files.resolve("countdowns.yml").writeText("countdowns: {secret: {duration: 30s}}")
            files.resolve("animations/private.txt").writeText("Secret")
            plugin.reload()
            val custom = defaults + mapOf(
                "servers_using_bungeecord_features" to "true",
                "servers_using_background_actionbar" to "true",
                "servers_using_boss_bars" to "true",
                "servers_using_countdowns" to "true",
                "servers_using_placeholderapi" to "true",
                "servers_using_vault" to "true",
                "servers_using_custom_animations" to "true",
                "text_format" to "mixed",
            )
            assertEquals(custom, sample())
            files.resolve("config.yml").writeText("schemaVersion: 1\nmode: broken")
            assertFailsWith<ConfigurationException> { plugin.reload() }
            repeat(50) { assertEquals(custom, sample()) }

            files.resolve("config.yml").writeText("schemaVersion: 1")
            files.resolve("actionbar.yml").writeText("enabled: true\ntext: '${'$'}{left-to-right}'")
            files.resolve("animations/private.txt").delete()
            files.resolve("animations/left-to-right.txt").writeText("Private %secret_rank%")
            files.resolve("advanced.yml").writeText("debug: true")
            plugin.reload()
            assertEquals("true", sample()["servers_using_placeholderapi"])
            assertEquals("true", sample()["servers_using_custom_animations"])
            assertEquals("true", sample()["servers_using_legacy_config"])
            assertEquals("false", sample()["servers_using_vault"])

            files.resolve("advanced.yml").delete()
            files.resolve("config.yml").writeText("schemaVersion: 1\nmode: api-only")
            plugin.reload()
            assertEquals(
                defaults.mapValues { (id, value) ->
                    when (id) {
                        "text_format" -> value
                        "servers_using_countdowns", "servers_using_custom_animations" -> "true"
                        else -> "false"
                    }
                },
                sample(),
            )
        } finally {
            MockBukkit.unmock()
        }
    }
}
