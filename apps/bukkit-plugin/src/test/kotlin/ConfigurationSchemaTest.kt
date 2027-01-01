import com.networknt.schema.SchemaRegistry
import com.networknt.schema.SpecificationVersion
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationResourceProvider
import dev.tarkan.titlemanager.bukkit.configuration.loadYamlValues
import org.junit.jupiter.api.io.TempDir
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.extension
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.walk
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConfigurationSchemaTest {
    @TempDir lateinit var folder: Path
    private val resources = ConfigurationResourceProvider { javaClass.classLoader.getResourceAsStream(it) }
    private val schemas = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7)
    private val mapper = JsonMapper.builder().build()

    private val output by lazy {
        folder.resolve("schemas").also { generateConfigurationSchemas(System.getProperty("titleManagerVersion"), it) }
    }

    private fun schema(file: String): JsonNode = mapper.readTree(output.resolve(file.removeSuffix(".yml") + ".schema.json").readText())

    @Test
    fun `editor and plugin agree on HUD clocks and mutually exclusive aliases`() {
        for (file in listOf("sidebar.yml", "player-list.yml", "actionbar.yml", "boss-bars.yml")) {
            assertAgreement(
                file,
                "updateInterval: 50ms" to true,
                "updateInterval: 20" to true,
                "updateInterval: 0" to false,
                "updateInterval: 2t\nupdateIntervalMilliseconds: 100" to false,
            )
        }
        for (file in listOf("welcome-title.yml", "welcome-actionbar.yml")) {
            assertAgreement(
                file,
                "delay: 1.5s\nfirstJoin: {delayMilliseconds: 20}" to true,
                "worlds: {hub: {delay: 20}}" to true,
                "firstJoin: {delay: 0, delayMilliseconds: 0}" to false,
            )
        }
        assertAgreement("actionbar.yml", "worlds: {hub: {updateInterval: 1t, updateIntervalMilliseconds: null}}" to false)
        assertAgreement("welcome-title.yml", "fadeIn: 20t\nstay: 40t\nfadeOut: 20" to true)
    }

    @Test
    fun `global schema identifies the format independently of release metadata`() {
        val document = schema("config.yml")
        assertContains(document.at("/properties/configVersion/description").asString(), "release")
        assertEquals(listOf("schemaVersion"), document.path("required").values().map { it.asString() })
        assertAgreement(
            "config.yml",
            "schemaVersion: 1\nconfigVersion: 42" to true,
            "schemaVersion: 1\nmode: api-only\ngeneral: {updateTrack: snapshot}" to true,
            "schemaVersion: 2" to false,
            "schemaVersion: 1\nmode: auto" to false,
            "schemaVersion: 1\ngeneral: {updateTrack: nightly}" to false,
            "schemaVersion: 1\nformatting: {textFormat: html}" to false,
            "schemaVersion: 1\nintegrations: {usingBungeeCord: false}" to false,
        )
        assertAgreement("placeholders.yml", "aliases: {brand: Lobby}" to true, "locale: en-US" to false)
    }

    @Test
    fun `text format completion and nested settings match the plugin`() {
        val file = "advanced.yml"
        val document = schema(file)
        val format = document.path("properties").path("textFormat")
        assertEquals(setOf("legacy", "minimessage", "mixed"), format.path("enum").values().map { it.asString() }.toSet())
        assertContains(format.path("description").asString(), "format")
        assertAgreement(
            file,
            "textFormat: mixed" to true,
            "fontFallbacks: {'my:font': {text: Hi}}" to true,
            "textFormat: html" to false,
            "threadPoolSize: [4]" to true,
            "preventDuplicatePackets: false" to true,
            "threadPoolSizeTypo: 4" to false,
            "fontFallbacks: {'my:font': {txt: Hi}}" to false,
        )
    }

    @Test
    fun `custom icons have one source and only sprites may choose an atlas`() {
        assertAgreement(
            "icons.yml",
            "icons: {my-gem: {sprite: item/diamond, atlas: items, fallback: ''}}" to true,
            "icons: {my.face: {head: '%{player}'}}" to true,
            "icons: {badge: {head: Alex, sprite: item/diamond}}" to false,
            "icons: {badge: {head: Alex, atlas: items}}" to false,
            "icons: {badge: {fallback: ''}}" to false,
            "icons: {badge: {sprite: item/diamond, fallback: []}}" to false,
            "{}" to false,
        )
    }

    private fun assertAgreement(file: String, vararg cases: Pair<String, Boolean>) {
        val validator = schemas.getSchema(schema(file))
        for ((value, valid) in cases) {
            assertEquals(valid, validator.validate(mapper.valueToTree(loadYamlValues(value))).isEmpty(), value)
            val root = folder.resolve("plugin-$file").createDirectories()
            root.resolve(file).writeText(value)
            if (valid) {
                ConfigurationManager(resources, root)
            } else {
                assertFailsWith<ConfigurationException>(value) { ConfigurationManager(resources, root) }
            }
        }
    }

    @Test
    fun `every shipped default and HUD Designer example passes structural validation`() {
        val folders = listOf(
            "../../apps/bukkit-plugin/src/main/resources/DefaultConfigs",
            "../../apps/bukkit-plugin/src/main/resources/LegacyConfigs",
            "../../skills/titlemanager-minecraft-config/examples",
        )
        val files = folders.flatMap { Path.of(it).toFile().walk().filter { it.extension == "yml" }.toList() }
        for ((name, examples) in files.groupBy { it.name }) {
            val validator = schemas.getSchema(schema(name))
            for (file in examples) {
                val errors = validator.validate(mapper.valueToTree(loadYamlValues(file.readText())))
                assertTrue(errors.isEmpty(), "$file $errors")
            }
        }
    }

    @Test
    fun `unit help distinguishes legacy intervals from flexible durations`() {
        val title = schema("welcome-title.yml").at("/properties/firstJoin/properties")
        assertContains(title.at("/stay/description").asString(), "ticks")
        assertContains(title.at("/delayMilliseconds/description").asString(), "milliseconds")
        val announcer = schema("announcer.yml").path("properties")
        assertContains(announcer.at("/announcements/additionalProperties/properties/interval/description").asString(), "seconds")
        assertContains(announcer.at("/schedules/additionalProperties/properties/interval/description").asString(), "ticks")
        assertAgreement(
            "welcome-actionbar.yml",
            "duration: 20" to true,
            "firstJoin: {duration: 1h30m}" to true,
            "worlds: {custom: {duration: 1.5}}" to false,
            "duration: [5s]" to false,
        )
    }

    @Test
    fun `legacy and structured Sidebar layouts can coexist in separate worlds`() {
        assertAgreement(
            "scoreboard.yml",
            "rows: ['Top', {text: Bottom, showScore: false}]\nworlds: {hub: {content: Legacy}}" to true,
            "schemaVersion: 1\nconfigVersion: 7\ncontent: Legacy" to true,
            "schemaVersion: 2\nrows: []" to false,
            "rows: []\nworlds: {hub: {updateIntervalMilliseconds: 0}}" to false,
            "updateIntervalMilliseconds: -1" to false,
            "rows: [{text: Coins, value: '10', fallback: Coins, scoreStyle: '&6'}]" to true,
            "content: Legacy\nrows: [New]" to false,
            "worlds: {hub: {rows: [{showScore: [true]}]}}" to false,
            "rows: [${List(16) { "Row" }.joinToString()}]" to false,
        )
    }

    @Test
    fun `Boss bars offer static choices and allow dynamic sources`() {
        assertAgreement(
            "boss-bars.yml",
            "bars: {event: {text: XP, style: SEGMENTED_10, progress: {current: 4, max: 10}}}" to true,
            "bars: {event: {text: XP, color: '%{rank}', progress: {value: 40}}}" to true,
            "bars: {event: {text: XP, type: timed, duration: 40}}" to true,
            "bars: {event: {text: XP, type: timed}}" to false,
            "bars: {event: {text: XP, type: controlled, duration: 5s}}" to false,
            "bars: {event: {text: XP, duration: 20}}" to false,
            "bars: {event: {text: XP, color: orange}}" to false,
            "bars: {event: {text: XP, style: dashed}}" to false,
            "bars: {event: {text: XP, type: flashing}}" to false,
            "bars: {event: {text: XP, progress: {current: 10}}}" to false,
        )
    }

    @Test
    fun `Countdown scope and source follow the released parser`() {
        assertAgreement(
            "countdowns.yml",
            "countdowns: {round: {duration: 20, scope: player, onDisconnect: pause}}" to true,
            "countdowns: {round: {deadline: '2027-01-01T00:00:00Z', start: automatic}}" to true,
            "countdowns: {round: {duration: 1h, timezone: Europe/Copenhagen}}" to false,
            "countdowns: {round: {duration: 1h, scope: world}}" to false,
            "countdowns: {round: {duration: 1h, start: now}}" to false,
            "countdowns: {round: {duration: 1h, scope: player, onDisconnect: stop}}" to false,
            "countdowns: {round: {duration: 1h, deadline: '2027-01-01T00:00:00Z'}}" to false,
            "countdowns: {round: {}}" to false,
        )
    }

    @Test
    fun `named maps keep their own choices and list item types`() {
        assertAgreement(
            "welcome.yml",
            "selection: SHUFFLE\nvariants: {intro: {title: Hello}}" to true,
            "selection: first\nvariants: {intro: {title: Hello}}" to false,
            "title: Hello\nvariants: {intro: {title: Hello}}" to false,
            "worlds: {shop: {onEnter: {variants: {tip: {title: Buy, weight: 0}}}}}" to false,
        )
        assertAgreement(
            "announcements.yml",
            "announcements: {news: {interval: 0}}" to false,
            "schedules: {news: {interval: 1, messages: [{title: Hello, weight: 0}]}}" to false,
        )
        assertAgreement(
            "gradients.yml",
            "gradients: {sky: {colorSpace: OKLCH Long, precision: 64, colors: ['oklch(80% 0.1 40)', '#ffffff']}}" to true,
            "gradients: {sky: {colorSpace: hSl, precision: 64, colors: ['#000000', '#ffffff']}}" to true,
            "gradients: {sky: {colorSpace: RGB, precision: 64, colors: ['#000000', '#ffffff']}}" to false,
            "gradients: {sky: {colorSpace: HSL, precision: 64, colors: ['#000000']}}" to false,
        )
    }

    @Test
    fun `completion explains each key including icon alternatives and legacy layout order`() {
        for (path in output.listDirectoryEntries("*.json")) {
            val schema = mapper.readTree(path.readText())
            for (properties in schema.findValues("properties")) {
                for ((name, property) in properties.properties()) {
                    val description = property.path("description").asString()
                    assertTrue(description.isNotBlank() && description != name, "$path $name")
                }
            }
        }
        val icon = schema("icons.yml").at("/properties/icons/additionalProperties/properties")
        assertContains(icon.at("/atlas/description").asString(), "sprite")
        assertContains(icon.at("/fallback/description").asString(), "empty")
        assertContains(schema("scoreboard.yml").at("/properties/content/description").asString(), "bottom")
    }

    @Test
    fun `completion shows the shipped text format without changing the omission rule for upgrades`() {
        val document = schema("advanced.yml")
        val format = document.path("properties").path("textFormat")
        assertEquals("minimessage", format.at("/examples/0").asString())
        assertFalse(format.has("default"))
        assertAgreement("advanced.yml", "{}" to true)
    }

    @Test
    fun `only qualified names are accepted under extensions and core keys stay strict`() {
        assertAgreement(
            "sidebar.yml",
            "extensions: {'shop:typewriter': {speed: 4}}" to true,
            "extensions: {typewriter: {speed: 4}}" to false,
            "extensions: {'shop::typewriter': {}}" to false,
            "extensions: []" to false,
            "worlds: {shop: {extensions: {}}}" to false,
            "extensions: {}\nrowz: []" to false,
        )
        assertAgreement(
            "advanced.yml",
            "threadPoolSize: [4]\nextensions: {'shop:threadPoolSize': {}}" to true,
            "extensions: {threadPoolSize: [4]}" to false,
        )
    }
}
