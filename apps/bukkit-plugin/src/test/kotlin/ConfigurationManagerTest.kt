import dev.tarkan.titlemanager.animation.TimelineAnimation
import dev.tarkan.titlemanager.bukkit.animation.ColorCycleAnimation
import dev.tarkan.titlemanager.bukkit.animation.DefaultAnimationFiles
import dev.tarkan.titlemanager.bukkit.animation.animationPlaceholders
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationLoadException
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationMigrationException
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationResourceProvider
import dev.tarkan.titlemanager.bukkit.configuration.configString
import dev.tarkan.titlemanager.bukkit.configuration.validateOffline
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.animation.AnimationParser
import dev.tarkan.titlemanager.parser.placeholder.animation.AnimationPlaceholderRegistry
import dev.tarkan.titlemanager.parser.placeholder.animation.addCoreAnimationPlaceholders
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.fileSize
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConfigurationManagerTest {
    @Test
    fun `a generated legacy Sidebar uses static rules when the custom palette omits sunset`(@TempDir folder: Path) {
        val palette = "gradients: {glacier: {colorSpace: HSL, precision: 4, colors: ['#ffcc00', '#ffaa77']}}"
        folder.resolve("gradients.yml").writeText(palette)
        val report = validateOffline(folder)
        assertEquals(0, report.exitCode, report.errors.toString())
        ConfigurationManager(classpathResourceProvider(), folder)
        assertEquals(palette, folder.resolve("gradients.yml").readText())
        val sidebar = folder.resolve("sidebar.yml")
        assertFalse("cycle:sunset" in sidebar.readText())
        sidebar.writeText("rows: ['\${cycle:sunset}']")
        assertTrue(validateOffline(folder).errors.any { "sunset" in it })
    }

    @Test
    fun `a partial Sidebar can inherit legacy rows without the sunset palette`(@TempDir folder: Path) {
        folder.resolve("config.yml").writeText("schemaVersion: 1\nformatting: {textFormat: legacy}")
        folder.resolve("gradients.yml").writeText("gradients: {glacier: {colorSpace: HSL, precision: 4, colors: ['#ffcc00', '#ffaa77']}}")
        val sidebar = folder.resolve("sidebar.yml")
        sidebar.writeText("enabled: true")
        val report = validateOffline(folder)
        assertEquals(0, report.exitCode, report.errors.toString())
        ConfigurationManager(classpathResourceProvider(), folder)
        assertEquals("enabled: true", sidebar.readText())
        sidebar.writeText("rows: ['\${cycle:sunset}']")
        assertTrue(validateOffline(folder).errors.any { "sunset" in it })
    }

    @Test
    fun `a protected unsupported Sidebar prevents both migration and installation of missing defaults`(@TempDir folder: Path) {
        val legacy = checkNotNull(javaClass.getResource("/config-2.3.6.yml")).readText()
        for (global in listOf(legacy, "schemaVersion: 1")) {
            val supplied = mapOf("config.yml" to global, "sidebar.yml" to "schemaVersion: 2\nrows: []")
            for ((file, source) in supplied) folder.resolve(file).writeText(source)
            val failure = assertFailsWith<ConfigurationLoadException> { ConfigurationManager(classpathResourceProvider(), folder) }
            assertEquals("sidebar.yml", failure.fileName)
            assertTrue("schemaVersion" in failure.message.orEmpty())
            assertEquals(supplied, folder.toFile().listFiles()!!.associate { it.name to it.readText() })
        }
    }

    @Test
    fun `invalid global formatting identifies config yml before creating reusable defaults`(@TempDir folder: Path) {
        for (invalid in listOf("fontFallbacks: {Bad: {text: Hi}}", "dateFormat: invalid")) {
            val text = "schemaVersion: 1\nformatting: {$invalid}"
            folder.resolve("config.yml").writeText(text)
            val failure = assertFailsWith<ConfigurationLoadException> { ConfigurationManager(classpathResourceProvider(), folder) }
            assertEquals("config.yml", failure.fileName)
            assertEquals(mapOf("config.yml" to text), folder.toFile().listFiles()!!.associate { it.name to it.readText() })
        }
    }

    @Test
    fun `overlapping settings must agree before the first write`(@TempDir folder: Path) {
        val global = "schemaVersion: 1\ngeneral: {debug: false}\nformatting: {locale: da-DK}\nintegrations: {bungeeCord: true}"
        val split = mapOf("advanced.yml" to "debug: false\ncheckForUpdates: true", "placeholder.yml" to "locale: da-DK\naliases: {brand: Old}")
        val supplied = split + ("config.yml" to global)
        for ((file, setting) in listOf(
            "advanced.yml" to "debug: true",
            "advanced.yml" to "usingBungeeCord: false",
            "placeholder.yml" to "locale: en-US",
        )) {
            val sources = supplied + (file to setting)
            for ((name, text) in sources) folder.resolve(name).writeText(text)
            val failure = assertFailsWith<ConfigurationException> { ConfigurationManager(classpathResourceProvider(), folder) }
            for (message in listOf(failure.message.orEmpty(), validateOffline(folder).errors.single())) {
                assertTrue(file in message && "config.yml" in message && setting.substringBefore(':') in message, message)
            }
            assertEquals(sources, folder.toFile().listFiles()!!.associate { it.name to it.readText() })
        }
        for ((name, text) in supplied) folder.resolve(name).writeText(text)
        repeat(2) {
            val config = ConfigurationManager(classpathResourceProvider(), folder)
            assertTrue(config.advancedConfiguration.checkForUpdates)
            assertTrue(config.advancedConfiguration.usingBungeeCord)
            assertEquals("Old", config.placeholderConfiguration.aliases["brand"])
            assertFalse(folder.resolve("placeholders.yml").exists())
            for ((name, text) in supplied) assertEquals(text, folder.resolve(name).readText())
        }
    }

    @Test
    fun `global settings apply to reusable placeholders across restarts`(@TempDir folder: Path) {
        val global = """
            schemaVersion: 1
            configVersion: 42
            mode: standard
            general: {debug: true, checkForUpdates: true, updateTrack: beta}
            formatting: {textFormat: mixed, locale: da-DK, dateFormat: HH:mm, numberFormat: {enabled: false}}
            integrations: {bungeeCord: true}
        """.trimIndent()
        val placeholders = "aliases: {brand: Lobby}\nformats: {price: {pattern: '0.00'}}\nrefreshIntervalsMilliseconds: {'%{balance}': 2000}"
        folder.resolve("config.yml").writeText(global)
        folder.resolve("placeholders.yml").writeText(placeholders)
        repeat(2) {
            val config = ConfigurationManager(classpathResourceProvider(), folder)
            with(config.advancedConfiguration) {
                assertEquals(42, configVersion)
                assertTrue(debug && checkForUpdates && usingBungeeCord && usingConfig)
                assertEquals("MIXED", textFormat.name)
            }
            with(config.placeholderConfiguration) {
                assertEquals("da-DK", locale)
                assertEquals("HH:mm", dateFormat)
                assertFalse(numberFormat.enabled)
                assertEquals("Lobby", aliases["brand"])
                assertEquals("0.00", formats["price"]?.pattern)
                assertEquals(2000L, refreshIntervalsMilliseconds["%{balance}"])
            }
            assertEquals(global, folder.resolve("config.yml").readText())
            assertEquals(placeholders, folder.resolve("placeholders.yml").readText())
            for (file in listOf("advanced.yml", "placeholder.yml", "config.yml.legacy-backup")) {
                assertFalse(folder.resolve(file).exists())
            }
        }
        val report = validateOffline(folder)
        assertEquals(0, report.exitCode, report.errors.toString())
    }

    @Test
    fun `unknown global schema versions never start migration or write defaults`(@TempDir folder: Path) {
        for (version in listOf("0", "2", "future", "null")) {
            val text = "configVersion: 7\nschemaVersion: $version"
            folder.resolve("config.yml").writeText(text)
            val failure = assertFailsWith<ConfigurationException> { ConfigurationManager(classpathResourceProvider(), folder) }
            val report = validateOffline(folder)
            assertEquals(1, report.exitCode)
            for (message in listOf(failure.message.orEmpty(), report.errors.single())) {
                assertTrue("config.yml" in message && "schemaVersion" in message, message)
            }
            assertEquals(mapOf("config.yml" to text), folder.toFile().listFiles()!!.associate { it.name to it.readText() })
        }
    }

    @Test
    fun `empty documents defer to legacy settings or fresh defaults`(@TempDir root: Path) {
        for (migrate in listOf(false, true)) {
            val folder = root.resolve("legacy-$migrate").createDirectories()
            if (migrate) folder.resolve("config.yml").writeText(LEGACY_CONFIG)
            folder.resolve("scoreboard.yml").writeText("")
            folder.resolve("sidebar.yml").writeText("# My Sidebar\n")
            folder.resolve("announcer.yml").writeText("  \n")
            folder.resolve("integrations.yml").writeText("")

            val config = ConfigurationManager(classpathResourceProvider(), folder)
            assertEquals(migrate, config.scoreboardConfiguration.title == "Legacy Board")
            assertEquals("", folder.resolve("integrations.yml").readText())
            assertTrue(folder.resolve("welcome.yml").exists())
            assertTrue(folder.resolve("sidebar.yml").readText().startsWith("# My Sidebar"))
            assertTrue(folder.resolve("announcements.yml").fileSize() > 0)
            assertEquals("", folder.resolve("scoreboard.yml").readText())
            assertEquals("  \n", folder.resolve("announcer.yml").readText())
        }
    }

    @Test
    fun `conflicts identify both names before writing defaults or migration backups`(@TempDir root: Path) {
        for ((old, current) in listOf(
            "scoreboard.yml" to "sidebar.yml",
            "announcer.yml" to "announcements.yml",
            "hooks.yml" to "integrations.yml",
            "placeholder.yml" to "placeholders.yml",
        )) {
            val folder = root.resolve(old).createDirectories()
            val settings = if (old == "hooks.yml") "combatLogX: false" else "enabled: false"
            val sources = mapOf(old to settings, current to settings, "config.yml" to LEGACY_CONFIG)
            for ((file, text) in sources) folder.resolve(file).writeText(text)
            val failure = assertFailsWith<ConfigurationException> { ConfigurationManager(classpathResourceProvider(), folder) }
            assertTrue(old in failure.message.orEmpty() && current in failure.message.orEmpty())
            assertEquals(sources, folder.toFile().listFiles()!!.associate { it.name to it.readText() })
        }
    }

    @Test
    fun `existing settings win over missing or empty counterparts even during 2x migration`(@TempDir root: Path) {
        for (migrate in listOf(false, true)) {
            val folder = root.resolve("legacy-$migrate").createDirectories()
            if (migrate) folder.resolve("config.yml").writeText(LEGACY_CONFIG)
            folder.resolve("scoreboard.yml").writeText("enabled: false")
            folder.resolve("announcer.yml").writeText("enabled: true")
            folder.resolve("announcements.yml").writeText("")
            folder.resolve("integrations.yml").writeText("combatLogX: true")
            folder.resolve("hooks.yml").writeText("")

            repeat(2) {
                val config = ConfigurationManager(classpathResourceProvider(), folder)
                assertFalse(config.scoreboardConfiguration.enabled)
                assertTrue(config.announcerConfiguration.enabled)
                assertEquals("combatLogX: true", folder.resolve("integrations.yml").readText())
                assertFalse(folder.resolve("sidebar.yml").exists())
                assertEquals("", folder.resolve("announcements.yml").readText())
                assertEquals("", folder.resolve("hooks.yml").readText())
                assertEquals(migrate, folder.resolve("welcome.yml").exists())
                assertFalse(folder.resolve("config.yml.legacy-backup-1").exists())
            }
        }
    }

    @Test
    fun `copies and decodes bundled default configs without a running Bukkit plugin`() {
        val tempDirectory = Files.createTempDirectory("titlemanager-config")

        try {
            val configurationManager = ConfigurationManager(classpathResourceProvider(), tempDirectory)

            assertFalse(configurationManager.bossBarsConfiguration.enabled)
            assertTrue("<aqua>" in configurationManager.bossBarsConfiguration.bars.getValue("server-info").text)
            val background = configurationManager.actionbarConfiguration
            assertFalse(background.enabled)
            assertEquals(50L, background.updateIntervalMilliseconds)
            assertTrue("<aqua>%{name}</aqua>" in background.text)
            assertTrue("%{ping}ms" in background.text)
            val global = tempDirectory.resolve("config.yml").readText()
            assertTrue(global.startsWith("schemaVersion: 1\nmode: standard"))
            assertTrue("textFormat: minimessage" in global && "updateTrack: stable" in global)
            assertFalse("databaseConnectionString" in global || "combatLogX" in global)
            assertFalse(tempDirectory.resolve("advanced.yml").exists())
            assertFalse(tempDirectory.resolve("placeholder.yml").exists())
            assertFalse(configurationManager.advancedConfiguration.checkForUpdates)
            assertEquals(false, configurationManager.advancedConfiguration.debug)
            assertEquals(true, configurationManager.advancedConfiguration.usingConfig)
            assertEquals(false, configurationManager.advancedConfiguration.usingBungeeCord)
            assertEquals("en-US", configurationManager.placeholderConfiguration.locale)
            assertFalse(tempDirectory.resolve("welcome-title.yml").exists())
            assertFalse(tempDirectory.resolve("welcome-actionbar.yml").exists())
            assertTrue(Files.readString(tempDirectory.resolve("welcome.yml")).contains("Skyhaven"))
            assertEquals(50L, configurationManager.playerListConfiguration.updateIntervalMilliseconds)
            assertEquals(50L, configurationManager.scoreboardConfiguration.updateIntervalMilliseconds)
            assertTrue(configurationManager.playerListConfiguration.footer.contains("%{server-time}"))
            val sidebar = configurationManager.scoreboardConfiguration
            assertTrue(sidebar.worlds.isEmpty())
            assertFalse(sidebar.showScores)
            assertTrue(sidebar.rows.orEmpty().any { "%{safe-online}" in it.value.orEmpty() })
            assertTrue(configurationManager.gradientsConfiguration.findGradient("RAINBOW") != null)
            assertFalse(configurationManager.announcerConfiguration.enabled)
            assertTrue(configurationManager.announcerConfiguration.schedules.containsKey("example"))
            assertFalse(tempDirectory.resolve("integrations.yml").exists())

            assertTrue(configurationManager.countdownsConfiguration.definitions.isEmpty())
            assertEquals("Skyhaven", configurationManager.placeholderConfiguration.aliases["server-label"])
            assertTrue("diamond" in configurationManager.namedStyles.icons)
            val fresh = DEFAULT_CONFIG_FILES.filterNot { it.startsWith("welcome-") || it == "advanced.yml" || it == "placeholder.yml" }
            for (fileName in fresh + listOf("config.yml", "placeholders.yml", "welcome.yml", "styles.yml", "icons.yml")) {
                val configFile = tempDirectory.resolve(fileName)
                assertTrue(configFile.exists(), "$fileName should be copied to the data folder")
                assertTrue(configFile.fileSize() > 0L, "$fileName should not be empty")
            }
        } finally {
            tempDirectory.toFile().deleteRecursively()
        }
    }

    @Test
    fun `retired settings do not hide unrelated unknown keys in advanced files`() {
        val tempDirectory = Files.createTempDirectory("titlemanager-config")
        try {
            tempDirectory.resolve("advanced.yml").writeText(
                "threadPoolSize: unused\npreventDuplicatePackets: false\nusingConfigTypo: false\n",
            )

            val error = assertFailsWith<ConfigurationLoadException> {
                ConfigurationManager(classpathResourceProvider(), tempDirectory)
            }
            assertEquals("advanced.yml", error.fileName)
            assertTrue("usingConfigTypo" in error.message.orEmpty())
        } finally {
            tempDirectory.toFile().deleteRecursively()
        }
    }

    @Test
    fun `default scoreboard animations compile against default gradients`() {
        val tempDirectory = Files.createTempDirectory("titlemanager-config")

        try {
            val configurationManager = ConfigurationManager(classpathResourceProvider(), tempDirectory)
            val variablePlaceholderRegistry = VariablePlaceholderRegistry.build<Unit> {}
            val animationPlaceholderRegistry = AnimationPlaceholderRegistry.build<Unit> {
                addCoreAnimationPlaceholders()
                addSimple("cycle", dataSerializer = ColorCycleAnimation.DataSerializer(configurationManager.gradientsConfiguration)) { data ->
                    val cycleData = requireNotNull(data) { "No cycle data found" }

                    ColorCycleAnimation(cycleData.timing, cycleData.gradient)
                }
            }
            val parser = AnimationParser(variablePlaceholderRegistry, animationPlaceholderRegistry)
            val intermediaryParser = IntermediaryParser()

            fun compile(text: String) {
                parser.parseAnimation(intermediaryParser.parseText(text))
            }

            compile(configurationManager.scoreboardConfiguration.title)
            configurationManager.scoreboardConfiguration.rows.orEmpty().forEach { compile(it.text.orEmpty()) }
        } finally {
            tempDirectory.toFile().deleteRecursively()
        }
    }

    @Test
    fun `default player list animations render without missing animation placeholders`() {
        val tempDirectory = Files.createTempDirectory("titlemanager-config")

        try {
            val resourceProvider = classpathResourceProvider()
            val configurationManager = ConfigurationManager(resourceProvider, tempDirectory)
            val intermediaryParser = IntermediaryParser()
            val animationsFolder = DefaultAnimationFiles.copyMissingTo(tempDirectory, resourceProvider::openResource)
            val variablePlaceholderRegistry = VariablePlaceholderRegistry.build<Unit> {}
            lateinit var parser: AnimationParser<Unit>
            val animationPlaceholderRegistry = animationPlaceholders(
                configurationManager.gradientsConfiguration,
                DefaultAnimationFiles.FILE_NAMES.associate { it.removeSuffix(".txt") to animationsFolder.resolve(it).readText() },
                intermediaryParser,
            ) { parser }
            parser = AnimationParser(variablePlaceholderRegistry, animationPlaceholderRegistry)

            fun renderedFrames(text: String): List<String> {
                val animation = parser.parseAnimation(intermediaryParser.parseText(text))
                val timeline = (animation as TimelineAnimation<Unit, String>).singleIterationTimeline(Unit)

                return timeline.frames.map { it.item }
            }

            fun assertNoMissingAnimationPlaceholder(text: String) {
                assertFalse(
                    renderedFrames(text).any { it.contains("Unknown-Animation-Placeholder") },
                    "Default player-list text should not render missing animation placeholders",
                )
            }

            assertNoMissingAnimationPlaceholder(configurationManager.playerListConfiguration.header)
            assertNoMissingAnimationPlaceholder(configurationManager.playerListConfiguration.footer)
            configurationManager.playerListConfiguration.worlds.values.forEach { worldConfig ->
                assertNoMissingAnimationPlaceholder(worldConfig.header)
                assertNoMissingAnimationPlaceholder(worldConfig.footer)
            }
        } finally {
            tempDirectory.toFile().deleteRecursively()
        }
    }

    @Test
    fun `keeps non-empty existing configs instead of overwriting them`() {
        val tempDirectory = Files.createTempDirectory("titlemanager-config")

        try {
            tempDirectory.resolve("placeholder.yml").writeText(
                """
                    locale: "da-DK"
                    numberFormat:
                      enabled: true
                      format: "#,###.##"
                    dateFormat: "HH:mm:ss"
                    aliases: {}
                """.trimIndent(),
            )

            val configurationManager = ConfigurationManager(classpathResourceProvider(), tempDirectory)

            assertEquals("da-DK", configurationManager.placeholderConfiguration.locale)
            assertEquals("HH:mm:ss", configurationManager.placeholderConfiguration.dateFormat)
        } finally {
            tempDirectory.toFile().deleteRecursively()
        }
    }

    @Test
    fun `rejects negative welcome timing values while loading configuration`() {
        val tempDirectory = Files.createTempDirectory("titlemanager-config")

        try {
            tempDirectory.resolve("welcome-title.yml").writeText(
                """
                    enabled: true
                    delayMilliseconds: -1
                    title: "Bad delay"
                    subtitle: ""
                    fadeIn: 20
                    stay: 40
                    fadeOut: 20
                    firstJoin:
                      enabled: false
                    worlds: {}
                """.trimIndent(),
            )

            val exception = assertFailsWith<ConfigurationLoadException> {
                ConfigurationManager(classpathResourceProvider(), tempDirectory)
            }

            assertEquals("welcome-title.yml", exception.fileName)
            assertTrue(exception.message!!.contains("Welcome title delay must not be negative"))
        } finally {
            tempDirectory.toFile().deleteRecursively()
        }
    }

    @Test
    fun `rejects negative announcer title timing values while loading configuration`() {
        val tempDirectory = Files.createTempDirectory("titlemanager-config")

        try {
            tempDirectory.resolve("announcer.yml").writeText(
                """
                    enabled: true
                    announcements:
                      invalid:
                        interval: 60
                        timings:
                          fadeIn: -1
                          stay: 40
                          fadeOut: 20
                        titles:
                          - "Bad timing"
                        actionbar: []
                """.trimIndent(),
            )

            val exception = assertFailsWith<ConfigurationLoadException> {
                ConfigurationManager(classpathResourceProvider(), tempDirectory)
            }

            assertEquals("announcer.yml", exception.fileName)
            assertTrue(exception.message!!.contains("Announcer fade-in must not be negative"))
        } finally {
            tempDirectory.toFile().deleteRecursively()
        }
    }

    @Test
    fun `rejects invalid gradient definitions while loading configuration`() {
        val tempDirectory = Files.createTempDirectory("titlemanager-config")

        try {
            tempDirectory.resolve("gradients.yml").writeText(
                """
                    gradients:
                      invalid:
                        colorSpace: RGB
                        precision: 100
                        colors:
                          - '#000000'
                          - '#ffffff'
                """.trimIndent(),
            )

            val exception = assertFailsWith<ConfigurationLoadException> {
                ConfigurationManager(classpathResourceProvider(), tempDirectory)
            }

            assertEquals("gradients.yml", exception.fileName)
            assertTrue(exception.message!!.contains("HSL, HSL Long, OKLCH or OKLCH Long"))
        } finally {
            tempDirectory.toFile().deleteRecursively()
        }
    }

    @Test
    fun `rejects invalid number format while loading configuration`() {
        val tempDirectory = Files.createTempDirectory("titlemanager-config")

        try {
            tempDirectory.resolve("placeholder.yml").writeText(
                """
                    locale: en-US
                    numberFormat:
                      enabled: true
                      format: "0.00E"
                    dateFormat: "EEE, dd MMM yyyy HH:mm:ss z"
                    aliases: {}
                """.trimIndent(),
            )

            val exception = assertFailsWith<ConfigurationLoadException> {
                ConfigurationManager(classpathResourceProvider(), tempDirectory)
            }

            assertEquals("placeholder.yml", exception.fileName)
            assertTrue(exception.message!!.contains("Malformed exponential pattern"))
        } finally {
            tempDirectory.toFile().deleteRecursively()
        }
    }

    @Test
    fun `migrates legacy monolithic config into split config files`() {
        val tempDirectory = Files.createTempDirectory("titlemanager-config")

        try {
            tempDirectory.resolve("config.yml").writeText(LEGACY_CONFIG)

            val configurationManager = ConfigurationManager(classpathResourceProvider(), tempDirectory)

            assertTrue(tempDirectory.resolve("config.yml.legacy-backup").exists())
            assertEquals(7, configurationManager.advancedConfiguration.configVersion)
            assertEquals(true, configurationManager.advancedConfiguration.debug)
            assertEquals(false, configurationManager.advancedConfiguration.usingConfig)
            assertEquals(true, configurationManager.advancedConfiguration.usingBungeeCord)
            assertEquals(false, configurationManager.advancedConfiguration.checkForUpdates)
            assertRetiredSettingsOmitted(tempDirectory)
            assertEquals("\n${'$'}{shine:[0;2;0][&3;&b]Legacy Server}\n", configurationManager.playerListConfiguration.header)
            assertEquals("&7Online: &b%{online}", configurationManager.playerListConfiguration.footer)
            assertTrue("updateInterval: 125ms" in tempDirectory.resolve("player-list.yml").readText())
            assertFalse(tempDirectory.resolve("welcome-title.yml").exists())
            assertTrue("updateInterval: 250ms" in tempDirectory.resolve("sidebar.yml").readText())
            assertEquals(125L, configurationManager.playerListConfiguration.updateIntervalMilliseconds)
            assertEquals("da-DK", configurationManager.placeholderConfiguration.locale)
            assertEquals(false, configurationManager.placeholderConfiguration.numberFormat.enabled)
            assertEquals("HH:mm:ss", configurationManager.placeholderConfiguration.dateFormat)
            val greetings = checkNotNull(configurationManager.welcomes)
            assertEquals(listOf(null, null), greetings.enabledMessages.map { it.title })
            assertEquals(listOf("Legacy actionbar", "First legacy actionbar"), greetings.enabledMessages.map { it.actionbar?.text })
            assertTrue(greetings.enabledMessages.all { it.actionbarDelay.configString() == "3t" })
            assertEquals("Legacy Board", configurationManager.scoreboardConfiguration.title)
            assertEquals(listOf("&aLine 1", "&bLine 2"), configurationManager.scoreboardConfiguration.rows?.map { it.text })
            assertEquals(250L, configurationManager.scoreboardConfiguration.updateIntervalMilliseconds)
            assertEquals(false, configurationManager.scoreboardConfiguration.worlds["legacy-disabled-world"]?.enabled)
            assertEquals(false, configurationManager.scoreboardConfiguration.worlds["legacy-disabled-world-nether"]?.enabled)
            assertFalse(configurationManager.announcerConfiguration.enabled)
            assertFalse(tempDirectory.resolve("integrations.yml").exists())
            assertTrue(configurationManager.warnings.any { "hooks.combatlogx" in it })

            for (fileName in DEFAULT_CONFIG_FILES - "welcome-title.yml" - "welcome-actionbar.yml" + "welcome.yml") {
                assertTrue(tempDirectory.resolve(fileName).exists(), "$fileName should be created by migration")
            }
        } finally {
            tempDirectory.toFile().deleteRecursively()
        }
    }

    @Test
    fun `installing new display files leaves legacy migration and existing settings untouched`(
        @TempDir folder: Path,
    ) {
        folder.resolve("config.yml").writeText(LEGACY_CONFIG)
        ConfigurationManager(classpathResourceProvider(), folder)
        Files.delete(folder.resolve("actionbar.yml"))
        Files.delete(folder.resolve("countdowns.yml"))
        Files.delete(folder.resolve("boss-bars.yml"))
        val welcome = folder.resolve("welcome.yml")
        val original = Files.readString(welcome)
        val upgraded = ConfigurationManager(classpathResourceProvider(), folder)
        assertFalse(folder.resolve("config.yml.legacy-backup-1").exists())
        assertEquals(LEGACY_CONFIG, Files.readString(folder.resolve("config.yml")))
        assertEquals(original, Files.readString(welcome))
        assertFalse(upgraded.bossBarsConfiguration.enabled)
        assertTrue("&b" in upgraded.bossBarsConfiguration.bars.getValue("server-info").text)
        assertFalse(upgraded.actionbarConfiguration.enabled)
        assertTrue(upgraded.countdownsConfiguration.definitions.isEmpty())
        assertTrue("&b%{name}" in upgraded.actionbarConfiguration.text)
    }

    @Test
    fun `migrates older legacy config keys that old TitleManager auto-migrated`() {
        val tempDirectory = Files.createTempDirectory("titlemanager-config")

        try {
            tempDirectory.resolve("config.yml").writeText(OLDER_LEGACY_CONFIG)

            val configurationManager = ConfigurationManager(classpathResourceProvider(), tempDirectory)

            assertEquals(false, configurationManager.advancedConfiguration.usingConfig)
            assertEquals(true, configurationManager.advancedConfiguration.checkForUpdates)
            assertRetiredSettingsOmitted(tempDirectory)
            assertEquals(false, configurationManager.playerListConfiguration.enabled)
            assertEquals("Old Header\nSecond Header", configurationManager.playerListConfiguration.header)
            assertEquals("Old Footer", configurationManager.playerListConfiguration.footer)
            assertEquals(50L, configurationManager.playerListConfiguration.updateIntervalMilliseconds)
            assertEquals(false, configurationManager.placeholderConfiguration.numberFormat.enabled)
            assertEquals("0.000", configurationManager.placeholderConfiguration.numberFormat.format)
            assertEquals("HH:mm", configurationManager.placeholderConfiguration.dateFormat)
            val greetings = checkNotNull(configurationManager.welcomes)
            assertEquals(listOf("Old Welcome Title", "Old First Title"), greetings.enabledMessages.map { it.title })
            assertEquals(listOf("Old Actionbar", "Old First Actionbar"), greetings.enabledMessages.map { it.actionbar?.text })
            assertTrue(greetings.enabledMessages.all { it.timings.fadeIn.quantity == 3L && it.timings.fadeOut.quantity == 5L })
        } finally {
            tempDirectory.toFile().deleteRecursively()
        }
    }

    @Test
    fun `2_3_6 import reports overflow once and keeps the first fifteen entries`(@TempDir folder: Path) {
        val original = """
            config-version: 7
            scoreboard:
              title: Lobby
              lines: [Top, '', Same, Same, Five, Six, Seven, Eight, Nine, Ten, Eleven, Twelve, Thirteen, Fourteen, Bottom, Extra, Another]
        """.trimIndent()
        folder.resolve("config.yml").writeText(original)
        val warning = validateOffline(folder).warnings.single { "scoreboard.lines" in it }
        assertTrue("config.yml" in warning && "15" in warning && "skipped 2" in warning, warning)
        assertFalse(folder.resolve("sidebar.yml").exists())

        val config = ConfigurationManager(classpathResourceProvider(), folder)
        assertTrue(warning in config.warnings)
        assertTrue(config.scoreboardConfiguration.showScores)
        assertEquals(
            listOf("Top", "", "Same", "Same", "Five", "Six", "Seven", "Eight", "Nine", "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Bottom"),
            config.scoreboardConfiguration.rows?.map { it.text },
        )
        assertEquals(original, folder.resolve("config.yml.legacy-backup").readText())

        val edited = "title: Edited\nrows: [Keep]"
        folder.resolve("sidebar.yml").writeText(edited)
        val restarted = ConfigurationManager(classpathResourceProvider(), folder)
        assertFalse(restarted.warnings.any { "scoreboard.lines" in it })
        assertEquals(edited, folder.resolve("sidebar.yml").readText())
        assertFalse(folder.resolve("config.yml.legacy-backup-1").exists())
    }

    @Test
    fun `legacy migration does not overwrite existing split config files`() {
        val tempDirectory = Files.createTempDirectory("titlemanager-config")

        try {
            tempDirectory.resolve("config.yml").writeText(LEGACY_CONFIG)
            tempDirectory.resolve("placeholder.yml").writeText(
                """
                    locale: "sv-SE"
                    numberFormat:
                      enabled: true
                      format: "#"
                    dateFormat: "yyyy"
                    aliases: {}
                """.trimIndent(),
            )

            val configurationManager = ConfigurationManager(classpathResourceProvider(), tempDirectory)

            assertTrue(tempDirectory.resolve("config.yml.legacy-backup").exists())
            assertEquals("sv-SE", configurationManager.placeholderConfiguration.locale)
            assertEquals("yyyy", configurationManager.placeholderConfiguration.dateFormat)
            assertEquals(true, configurationManager.placeholderConfiguration.numberFormat.enabled)
            assertTrue(tempDirectory.resolve("player-list.yml").exists())
        } finally {
            tempDirectory.toFile().deleteRecursively()
        }
    }

    @Test
    fun `fails loudly when a missing default config must be copied`() {
        val tempDirectory = Files.createTempDirectory("titlemanager-config")

        try {
            val exception = assertFailsWith<ConfigurationLoadException> {
                ConfigurationManager(ConfigurationResourceProvider { null }, tempDirectory)
            }

            assertEquals("config.yml", exception.fileName)
            assertTrue(exception.message!!.contains("Missing default configuration resource: DefaultConfigs/config.yml"))
        } finally {
            tempDirectory.toFile().deleteRecursively()
        }
    }

    @Test
    fun `reports invalid edited split config file with file name`() {
        val tempDirectory = Files.createTempDirectory("titlemanager-config")

        try {
            tempDirectory.resolve("placeholder.yml").writeText(
                """
                    locale: []
                    numberFormat:
                      enabled: true
                      format: "#"
                    dateFormat: "yyyy"
                    aliases: {}
                """.trimIndent(),
            )

            val exception = assertFailsWith<ConfigurationLoadException> {
                ConfigurationManager(classpathResourceProvider(), tempDirectory)
            }

            assertEquals("placeholder.yml", exception.fileName)
            assertTrue(exception.message!!.contains("placeholder.yml"))
        } finally {
            tempDirectory.toFile().deleteRecursively()
        }
    }

    @Test
    fun `reports invalid legacy config migration without writing split files`() {
        val tempDirectory = Files.createTempDirectory("titlemanager-config")

        try {
            tempDirectory.resolve("config.yml").writeText("- this-is-not-a-root-map")

            val exception = assertFailsWith<ConfigurationMigrationException> {
                ConfigurationManager(classpathResourceProvider(), tempDirectory)
            }

            assertTrue(exception.message!!.contains("Failed to migrate legacy config.yml"))
            assertTrue(tempDirectory.resolve("config.yml.legacy-backup").exists())

            for (fileName in DEFAULT_CONFIG_FILES) {
                assertTrue(!tempDirectory.resolve(fileName).exists(), "$fileName should not be written after migration failure")
            }
        } finally {
            tempDirectory.toFile().deleteRecursively()
        }
    }

    @Test
    fun `migrates enabled legacy announcer into named messages and schedules`() {
        val tempDirectory = Files.createTempDirectory("titlemanager-config")

        try {
            tempDirectory.resolve("config.yml").writeText(
                """
                    config-version: 7
                    announcer:
                      enabled: true
                      announcements:
                        legacy:
                          interval: 5
                          timings:
                            fade-in: 1
                            stay: 2
                            fade-out: 3
                          titles:
                          - "Legacy title\nLegacy subtitle"
                          actionbar:
                          - "Legacy actionbar"
                """.trimIndent(),
            )

            val configurationManager = ConfigurationManager(classpathResourceProvider(), tempDirectory)

            assertTrue(tempDirectory.resolve("config.yml.legacy-backup").exists())
            assertTrue(configurationManager.announcerConfiguration.enabled)
            val schedule = configurationManager.announcements.schedules.getValue("legacy")
            assertEquals("5000ms", schedule.interval.configString())
            assertEquals("legacy-1", schedule.messages.single().id)
            val message = configurationManager.announcements.messages.getValue("legacy-1").message
            assertEquals("1t", message.timings.fadeIn.configString())
            assertEquals("2t", message.timings.stay.configString())
            assertEquals("3t", message.timings.fadeOut.configString())
            assertEquals("Legacy title", message.title)
            assertEquals("Legacy subtitle", message.subtitle)
            assertEquals("Legacy actionbar", message.actionbar?.text)
        } finally {
            tempDirectory.toFile().deleteRecursively()
        }
    }

    @Test
    fun `reports enabled unsupported legacy client support without writing split files`() {
        val tempDirectory = Files.createTempDirectory("titlemanager-config")

        try {
            tempDirectory.resolve("config.yml").writeText(
                """
                    config-version: 7
                    legacy-client-support: true
                    announcer:
                      enabled: false
                """.trimIndent(),
            )

            val exception = assertFailsWith<ConfigurationMigrationException> {
                ConfigurationManager(classpathResourceProvider(), tempDirectory)
            }

            assertTrue(exception.message!!.contains("Legacy 1.7 client actionbar support is not supported"))
            assertFalse(tempDirectory.resolve("advanced.yml").exists())
        } finally {
            tempDirectory.toFile().deleteRecursively()
        }
    }

    @Test
    fun `unresolved script calls identify the affected file and field`(@TempDir folder: Path) {
        folder.resolve("scripts").createDirectories().resolve("legacy.js").writeText("untrusted")
        folder.resolve("player-list.yml").writeText("enabled: true\nheader: '\${legacy:Hello}'")
        val report = validateOffline(folder)
        assertEquals(1, report.exitCode)
        val missing = report.diagnostics.single { it.code == "animation.missing" }
        assertEquals("player-list.yml", missing.location.name)
        assertEquals("header", missing.location.path)
        assertEquals(2, missing.location.line)
        assertTrue("legacy" in missing.message)
        assertTrue(report.warnings.any { "scripts/" in it })
    }

    private fun classpathResourceProvider(): ConfigurationResourceProvider {
        val classLoader = Thread.currentThread().contextClassLoader

        return ConfigurationResourceProvider { path ->
            classLoader.getResourceAsStream(path)
        }
    }

    private fun assertRetiredSettingsOmitted(directory: Path) {
        val advanced = directory.resolve("advanced.yml").readText()
        assertFalse("threadPoolSize" in advanced)
        assertFalse("preventDuplicatePackets" in advanced)
        assertFalse("databaseConnectionString" in advanced)
    }

    private companion object {
        val DEFAULT_CONFIG_FILES = listOf(
            "advanced.yml",
            "actionbar.yml",
            "boss-bars.yml",
            "player-list.yml",
            "placeholder.yml",
            "welcome-title.yml",
            "welcome-actionbar.yml",
            "sidebar.yml",
            "gradients.yml",
            "announcements.yml",
            "countdowns.yml",
        )

        const val LEGACY_CONFIG = """
            config-version: 7
            debug: true
            using-config: false
            using-bungeecord: true
            check-for-updates: false
            locale: "da-DK"
            bandwidth:
              prevent-duplicate-packets: false
              player-list-ms-per-tick: 125
              scoreboard-ms-per-tick: 250
            player-list:
              enabled: true
              header:
              - ''
              - '${'$'}{shine:[0;2;0][&3;&b]Legacy Server}'
              - ''
              footer: '&7Online: &b%{online}'
            welcome-title:
              enabled: false
              title: "Legacy title"
              subtitle: "Legacy subtitle"
              fade-in: 5
              stay: 6
              fade-out: 7
              delay: 8
              first-join:
                title: "Legacy first title"
                subtitle: "Legacy first subtitle"
            welcome-actionbar:
              enabled: true
              title: "Legacy actionbar"
              delay: 3
              first-join: "First legacy actionbar"
            placeholders:
              number-format:
                enabled: false
                format: "0.00"
              date-format: "HH:mm:ss"
            scoreboard:
              enabled: true
              title: "Legacy Board"
              lines:
              - "&aLine 1"
              - "&bLine 2"
              disabled-worlds:
              - "legacy-disabled-world"
              - "legacy-disabled-world-nether"
            hooks:
              combatlogx: false
        """

        const val OLDER_LEGACY_CONFIG = """
            config-version: 5
            usingConfig: false
            updater:
              check-automatically: true
            tabmenu:
              enabled: false
              header: 'Old Header\nSecond Header'
              footer: "Old Footer"
            number-format:
              enabled: false
              format: "0.000"
            date-format:
              format: "HH:mm"
            welcome_message:
              enabled: true
              title: "Old Welcome Title"
              subtitle: "Old Welcome Subtitle"
              fadeIn: 3
              stay: 4
              fadeOut: 5
              first-join:
                title: "Old First Title"
                subtitle: "Old First Subtitle"
            actionbar-welcome:
              enabled: true
              message: "Old Actionbar"
              first-join:
                message: "Old First Actionbar"
            scoreboard:
              enabled: false
              title: "Old Board"
              lines: []
            announcer:
              enabled: false
            hooks:
              combatlogx: false
        """
    }
}
