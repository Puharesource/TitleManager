import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationResourceProvider
import dev.tarkan.titlemanager.bukkit.configuration.RuntimeConfigurationValidator
import dev.tarkan.titlemanager.bukkit.configuration.convertSidebarOffline
import dev.tarkan.titlemanager.bukkit.configuration.validateOffline
import dev.tarkan.titlemanager.bukkit.diagnostics.DiagnosticsStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilityStatus
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.RuntimeCapabilities
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.minecraft.authoring.ResolvedSidebar
import dev.tarkan.titlemanager.minecraft.yaml.YamlReader
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.copyTo
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HudDesignerSidebarTest {
    @Test
    fun `inactive fallback diagnostics retain the same source as the editor`(@TempDir folder: Path) {
        val yaml = """
            rows: []
            worlds:
              arena:
                rows:
                  - {value: coins, fallback: '${'$'}{absent}'}
        """.trimIndent()
        folder.resolve("sidebar.yml").writeText(yaml)
        val problem = validateOffline(folder).diagnostics.single { it.code == "animation.missing" }
        assertEquals("sidebar.yml", problem.location.name)
        assertEquals("worlds.arena.rows[0].fallback", problem.location.path)
        assertEquals(5, problem.location.line)
    }

    @Test
    fun `the two column example uses documented row fields and validates without integrations`(@TempDir folder: Path) {
        val reference = examples.parent.resolve("references/configuration.md").readText()
        for (prefix in listOf("rows[]", "worlds.*.rows[]")) {
            for (field in listOf("text", "value", "fallback", "scoreStyle")) {
                assertContains(reference, "`$prefix.$field` | String")
            }
            assertContains(reference, "`$prefix.showScore` | Boolean")
        }
        val example = examples.resolve("columns/sidebar.yml")
        val file = example.copyTo(folder.resolve("scoreboard.yml"))
        val report = validateOffline(folder, mapOf("vault-economy" to "unavailable", "vault-groups" to "unavailable"))
        assertEquals(0, report.exitCode, report.errors.toString())
        file.writeText(file.readText().replace("%{ping}", "%{balance}"))
        val errors = validateOffline(folder, mapOf("vault-economy" to "unavailable")).errors
        for (field in listOf("value", "fallback")) {
            assertTrue(errors.any { "scoreboard.yml" in it && "row 2 $field" in it }, errors.toString())
        }
    }

    @Test
    fun `a score style error identifies the source row before reversing it for delivery`(@TempDir folder: Path) {
        val file = folder.resolve("scoreboard.yml")
        file.writeText(
            """
            textFormat: minimessage
            rows: [Home]
            worlds:
              arena:
                rows:
                  - { text: First, scoreStyle: "<gold>points" }
                  - Second
            """.trimIndent(),
        )
        val report = validateOffline(folder)
        assertEquals(1, report.exitCode)
        val message = report.errors.single()
        assertContains(message, "scoreboard.yml")
        assertContains(message, "worlds.arena.rows[0].scoreStyle")
        assertContains(message, "value")
    }

    @Test
    fun `a structured parent keeps explicit score styles and only its multiline world changes order`(@TempDir folder: Path) {
        val file = folder.resolve("scoreboard.yml")
        file.writeText(
            """
            title: Home
            scoreStyle: "&6"
            rows: [Top, Bottom]
            worlds:
              custom: { scoreStyle: "" }
              lobby: { title: Lobby }
              tower:
                content: |-
                  Low
                  High
            """.trimIndent(),
        )
        val result = convertSidebarOffline(folder, apply = true)
        assertEquals(0, result.exitCode, result.errors.toString())
        val sidebar = ConfigurationManager(resources, folder).scoreboardConfiguration
        assertEquals(listOf("Top", "Bottom"), sidebar.rows?.map { it.text })
        assertEquals("", sidebar.worlds.getValue("custom").scoreStyle)
        assertEquals("&6", sidebar.worlds.getValue("lobby").scoreStyle)
        val tower = sidebar.worlds.getValue("tower")
        assertFalse(tower.showScores)
        assertEquals("&6", tower.scoreStyle)
        assertEquals(listOf("High", "Low"), tower.rows?.map { it.text })
    }

    @Test
    fun `preview keeps old replacement defaults even when the new parent has different settings`(@TempDir folder: Path) {
        val file = folder.resolve("scoreboard.yml")
        val source = """
            title: "&6Server"
            enabled: false
            updateIntervalMilliseconds: 1000
            showScores: false
            scoreStyle: "&a"
            content: Main
            worlds:
              lobby:
                title: Lobby
              arena:
                content: |-
                  Bottom

                  Top
                scoreStyle: "&6&l"
              end:
                enabled: false
                content: Hidden
              shop:
                rows: [{text: Buy, value: Coins}, Sell]
        """.trimIndent()
        for (yaml in listOf(source, source.substringBefore("worlds:"))) {
            file.writeText(yaml)
            val old = ConfigurationManager(resources, folder).scoreboardConfiguration
            assertEquals(yaml, file.readText())
            val report = convertSidebarOffline(folder)
            assertEquals(0, report.exitCode, report.errors.toString())
            assertEquals(yaml, file.readText())
            val proposed = assertNotNull(report.sidebarConversion).proposed
            val beforePreview = YamlReader.sidebar("original", yaml).resolve()
            val afterPreview = YamlReader.sidebar("proposal", proposed).resolve()
            assertSameDesign(beforePreview.main, afterPreview.main)
            assertEquals(beforePreview.worlds.keys, afterPreview.worlds.keys)
            for ((world, layout) in beforePreview.worlds) {
                assertSameDesign(layout, afterPreview.worlds.getValue(world))
            }
            file.writeText(proposed)
            val new = ConfigurationManager(resources, folder).scoreboardConfiguration
            assertFalse(new.enabled)
            assertFalse(new.showScores)
            assertEquals("&a", new.scoreStyle)
            assertEquals(listOf("Main"), new.rows?.map { it.text })
            assertEquals(old.worlds.keys, new.worlds.keys)
            for ((world, before) in old.worlds) {
                val after = new.worlds.getValue(world)
                assertEquals(before.enabled, after.enabled, world)
                assertEquals(before.title, after.title, world)
                assertEquals(before.updateIntervalMilliseconds, after.updateIntervalMilliseconds, world)
                assertEquals(before.showScores, after.showScores, world)
                assertEquals(before.scoreStyle, after.scoreStyle, world)
                if (before.rows != null) {
                    assertEquals(before.rows, after.rows, world)
                } else {
                    assertEquals(before.content.lines(), after.rows?.map { it.text }?.reversed(), world)
                }
            }
        }
    }

    private fun assertSameDesign(before: ResolvedSidebar, after: ResolvedSidebar) {
        assertEquals(before.enabled, after.enabled)
        assertEquals(before.updateIntervalMilliseconds, after.updateIntervalMilliseconds)
        val inputs = Placeholders<String>().evaluate("Alex")
        for (custom in listOf(false, true)) {
            val original = before.definition.frameAt(0, inputs, custom)
            val converted = after.definition.frameAt(0, inputs, custom)
            assertEquals(original.heading, converted.heading)
            assertEquals(
                original.rows.map { Triple(it.text, it.score, it.value) },
                converted.rows.map { Triple(it.text, it.score, it.value) },
            )
        }
    }

    @Test
    fun `structured Sidebar keeps omitted fields distinct from explicit empty fields`(@TempDir folder: Path) {
        folder.resolve("scoreboard.yml").writeText(
            """
            scoreStyle: "&7"
            rows:
              - Simple
              - text: "Balance"
                value: ""
                showScore: true
                scoreStyle: "&6&l"
                fallback: ""
              - value: "%{balance}"
            """.trimIndent(),
        )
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
    private val capabilities = RuntimeCapabilities(
        "test",
        "main",
        listOf(
            RuntimeCapability.TITLES,
            RuntimeCapability.ACTIONBAR,
            RuntimeCapability.PLAYER_LIST,
            RuntimeCapability.SIDEBAR,
        ).map { DiagnosticsStatus(it, RuntimeCapabilityStatus.AVAILABLE, "available") },
    )

    @Test
    fun `balance requires Vault economy while the alternate Sidebar loads without providers`(@TempDir folder: Path) {
        val file = folder.resolve("scoreboard.yml")
        examples.resolve("ravenhold-vault/sidebar.yml").copyTo(file)
        val withBalance = ConfigurationManager(resources, folder)
        RuntimeConfigurationValidator(vaultEconomyAvailable = true).validate(withBalance, capabilities)
        val failure = assertFailsWith<ConfigurationException> {
            RuntimeConfigurationValidator().validate(withBalance, capabilities)
        }
        assertContains(failure.message.orEmpty(), "%{balance}")

        examples.resolve("ravenhold/sidebar.yml").copyTo(file, overwrite = true)
        val fallback = ConfigurationManager(resources, folder)
        RuntimeConfigurationValidator().validate(fallback, capabilities)
        assertContains(fallback.scoreboardConfiguration.content, "%{online}")
    }

    @Test
    fun `reference counts the blank row and prevents installing a sixteenth line`(@TempDir folder: Path) {
        val example = examples.resolve("ravenhold/sidebar.yml").readText()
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
