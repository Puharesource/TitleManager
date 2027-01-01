import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationResourceProvider
import dev.tarkan.titlemanager.bukkit.configuration.convertAnnouncementsOffline
import dev.tarkan.titlemanager.bukkit.configuration.convertSidebarOffline
import dev.tarkan.titlemanager.bukkit.configuration.convertTextOffline
import dev.tarkan.titlemanager.bukkit.configuration.convertWelcomeOffline
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.copyTo
import kotlin.io.path.createDirectory
import kotlin.io.path.createFile
import kotlin.io.path.fileSize
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.moveTo
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class HudDesignerMigrationTest {
    private val resources = ConfigurationResourceProvider { javaClass.classLoader.getResourceAsStream(it) }
    private val examples = Path.of("../../skills/titlemanager-minecraft-config/examples")

    @Test
    fun `text conversion selects MiniMessage when no shared legacy display settings remain`(@TempDir folder: Path) {
        folder.resolve("scoreboard.yml").writeText("title: '&eTeam'\nrows: [{text: '&cRank', value: '&61', fallback: '&aOne'}]")
        folder.resolve("player-list.yml").writeText("header: '&bTeam'\nfooter: '&e%{online}'\nworlds: {}")
        val report = convertTextOffline(folder)
        assertEquals(0, report.exitCode, report.errors.toString())
        val proposed = requireNotNull(report.textConversion).proposed
        assertEquals(2, proposed.size)
        for (yaml in proposed.values) assertContains(yaml, "textFormat: minimessage")
        val board = proposed.getValue("scoreboard.yml")
        for (detail in listOf("<red>Rank</red>", "<gold>1</gold>", "<green>One</green>")) assertContains(board, detail)
    }

    @Test
    fun `text conversion preserves Announcement actions and selection while converting visible chat`(@TempDir folder: Path) {
        val file = folder.resolve("announcer.yml")
        file.writeText(
            """
            enabled: true
            messages:
              intro:
                chat:
                  - '&aOne'
                  - text: '&bCopy'
                    hover: '&6Here'
                    click: {action: copy_to_clipboard, value: '&bCode'}
            schedules:
              launch:
                selection: shuffle
                interval: 3m
                messages:
                  - intro
                  - {title: '&eLocal', actionbar: {text: '&cReady', duration: 7t}}
            """.trimIndent(),
        )
        val result = convertTextOffline(folder, apply = true)
        assertEquals(0, result.exitCode, result.errors.toString())
        val converted = file.readText()
        for (detail in listOf(
            "<green>One</green>", "<aqua>Copy</aqua>", "<gold>Here</gold>", "&bCode",
            "selection: shuffle", "3m", "7t", "<yellow>Local</yellow>", "<red>Ready</red>",
        )) {
            assertContains(converted, detail)
        }
    }

    @Test
    fun `text conversion preserves literal tags from shared assets and flags partial RGB by location`(@TempDir folder: Path) {
        val title = folder.resolve("welcome-title.yml")
        title.writeText("title: '&eTeam \${rank}'\nsubtitle: '&a%{prefix}'")
        val file = folder.resolve("animations").createDirectory().resolve("rank.txt")
        file.writeText("[20]&aPlayer\n[20]<red>Rank</red>")
        folder.resolve("placeholder.yml").writeText("aliases: {prefix: '<green>New'}")
        val actionbar = folder.resolve("actionbar.yml")
        actionbar.writeText("text: '&x&1&2&3Invalid'")
        val report = convertTextOffline(folder, apply = true)
        assertEquals(0, report.exitCode, report.errors.toString())
        assertEquals(null, report.textConversion)
        for (detail in listOf("animations/rank.txt: frame 2", "placeholder.yml: aliases.prefix", "actionbar.yml: text")) {
            assertContains(report.warnings.joinToString(), detail)
        }
    }

    @Test
    fun `text conversion keeps shared animation sources and explicit Welcome overrides in the designer example`(@TempDir folder: Path) {
        examples.resolve("rich-text").toFile().copyRecursively(folder.toFile())
        val report = convertTextOffline(folder, apply = true)
        assertEquals(0, report.exitCode, report.errors.toString())
        val proposals = requireNotNull(report.textConversion).proposed
        assertEquals(setOf("welcome.yml", "player-list.yml"), proposals.keys)
        val welcome = proposals.getValue("welcome.yml")
        assertContains(welcome, "<white>%{player}</white>")
        assertContains(welcome, "<gold>Hi <green>%{player}</green>!</gold>")
        val list = proposals.getValue("player-list.yml")
        assertContains(list, "textFormat: mixed")
        assertContains(list, "<yellow>Team \${status}</yellow>")
        assertContains(list, "<gray>\${text_delete:&bGood luck}</gray>")
        assertEquals(null, convertTextOffline(folder, apply = true).textConversion)
    }

    @Test
    fun `text and structural conversions preserve worlds selection rows and clocks in both orders`(@TempDir temp: Path) {
        for (textFirst in listOf(true, false)) {
            val folder = temp.resolve(textFirst.toString()).createDirectory()
            folder.resolve("scoreboard.yml").writeText(
                """
                title: '&eHeading'
                content: |-
                  &bLast

                  &eFirst
                worlds:
                  cave: {title: '&eCave', content: '&6Gold', updateIntervalMilliseconds: 70}
                """.trimIndent(),
            )
            folder.resolve("welcome-title.yml").writeText("title: '&bHello'\nfadeIn: 4\ndelayMilliseconds: 150\nworlds: {}")
            folder.resolve("welcome-actionbar.yml").writeText("title: '&eBar'\nduration: 12t\nworlds: {}")
            folder.resolve("announcer.yml").writeText(
                """
                announcements:
                  news:
                    interval: 70
                    timings: {stay: 13}
                    titles: ['&aHi<nl>&6There', '&aHi<nl>&6There']
                    actionbar: ['&bPair']
                """.trimIndent(),
            )
            fun convert() {
                val result = convertTextOffline(folder, apply = true)
                assertEquals(0, result.exitCode, result.errors.toString())
            }
            if (textFirst) convert()
            val reports = listOf(
                convertSidebarOffline(folder, apply = true),
                convertWelcomeOffline(folder, apply = true),
                convertAnnouncementsOffline(folder, apply = true),
            )
            reports.forEach { assertEquals(0, it.exitCode, it.errors.toString()) }
            if (!textFirst) convert()
            val before = contents(folder)
            convert()
            assertEquals(before, contents(folder))
            val welcome = before.getValue("welcome.yml")
            for (fragment in listOf("<aqua>Hello</aqua>", "<yellow>Bar</yellow>", "4t", "150ms", "12t")) assertContains(welcome, fragment)
            val announcements = before.getValue("announcer.yml")
            for (fragment in listOf("<green>Hi</green>", "<gold>There</gold>", "<aqua>Pair</aqua>", "70s", "13t")) {
                assertContains(announcements, fragment)
            }
            val config = ConfigurationManager(resources, folder)
            assertEquals(2, config.announcerConfiguration.schedules.getValue("news").messages.size)
            val board = config.scoreboardConfiguration
            assertEquals(listOf("<yellow>First</yellow>", "", "<aqua>Last</aqua>"), board.rows!!.map { it.text })
            val cave = board.worlds.getValue("cave")
            assertEquals(70, cave.updateIntervalMilliseconds)
            assertEquals("<gold>Gold</gold>", cave.rows!!.single().text)
        }
    }

    @Test
    fun `text conversion preserves codes and expressions while isolating ambiguous fields by feature`(@TempDir folder: Path) {
        folder.resolve("advanced.yml").writeText("textFormat: minimessage")
        val welcome = folder.resolve("welcome-title.yml")
        welcome.writeText(
            """
            textFormat: legacy
            title: '&a&lA&cB&rC <team>'
            subtitle: '§x§1§2§3§4§5§6§oHi %{player}'
            firstJoin: {title: '&e${'$'}{text_write:Hello %{name}}'}
            """.trimIndent(),
        )
        val list = folder.resolve("player-list.yml")
        list.writeText("textFormat: legacy\nheader: '&eHi'\nworlds: {lobby: {footer: '&a<red>Both</red>'}}")
        val mixed = folder.resolve("actionbar.yml")
        mixed.writeText("textFormat: mixed\ntext: '&cA <blue>B</blue>'")
        folder.resolve("welcome-actionbar.yml").writeText("title: '&6Literal'")
        val before = contents(folder)
        val report = convertTextOffline(folder, apply = true)
        assertEquals(0, report.exitCode, report.errors.joinToString())
        assertContains(report.warnings.joinToString(), "player-list.yml: worlds.lobby.footer")
        assertContains(report.warnings.joinToString(), "actionbar.yml: text")
        val backup = "welcome-title.yml.backup" to before.getValue(welcome.name)
        assertEquals((before - welcome.name) + backup, contents(folder) - welcome.name)
        val result = ConfigurationManager(resources, folder).welcomeTitleConfiguration
        assertEquals("<green><bold>A</bold></green><red>B</red>C \\<team>", result.title)
        assertEquals("<#123456><italic>Hi %{player}</italic></#123456>", result.subtitle)
        assertEquals("<yellow>\${text_write:Hello %{name}}</yellow>", result.firstJoin.title)
    }

    @Test
    fun `conversion never promotes generated defaults or staged 2x migration to an installation`(@TempDir temp: Path) {
        for (file in listOf("welcome.yml", "welcome-title.yml", "welcome-actionbar.yml", "config.yml")) {
            val folder = temp.resolve(file).createDirectory()
            folder.resolve(file).writeText(if (file == "config.yml") "welcome-title: {title: Old}" else "")
            val before = contents(folder)
            val report = convertWelcomeOffline(folder, apply = true)
            assertEquals(0, report.exitCode, report.errors.joinToString())
            assertEquals(null, report.welcomeConversion)
            assertEquals(before, contents(folder))
        }
    }

    @Test
    fun `an explicitly empty unified map wins and survives repeated loads`(@TempDir folder: Path) {
        folder.resolve("welcome-title.yml").writeText("broken: [")
        folder.resolve("welcome-actionbar.yml").writeText("title: Old")
        folder.resolve("welcome.yml").writeText("{}")
        ConfigurationManager(resources, folder)
        val before = contents(folder)
        repeat(2) { ConfigurationManager(resources, folder) }
        val report = convertWelcomeOffline(folder, mapOf("titles" to "unavailable", "actionbar" to "unavailable"), apply = true)
        assertEquals(0, report.exitCode, report.errors.joinToString())
        assertEquals(null, report.welcomeConversion)
        assertEquals(before, contents(folder))
    }

    @Test
    fun `conversion keeps deliberately blank display fields without adding split defaults`(@TempDir folder: Path) {
        folder.resolve("welcome-title.yml").writeText("title: ''\nsubtitle: ''\nworlds: {}")
        folder.resolve("welcome-actionbar.yml").writeText("enabled: false\nfirstJoin: {title: ''}\nworlds: {}")
        val before = contents(folder)
        val report = convertWelcomeOffline(folder)
        assertEquals(0, report.exitCode, report.errors.joinToString())
        val proposed = requireNotNull(report.welcomeConversion).proposed
        for (field in listOf("title", "subtitle", "text")) assertContains(proposed, "$field: \"\"")
        assertEquals(before, contents(folder))
    }

    @Test
    fun `only 2x imports fill an empty unified Welcome on partial installations`(@TempDir temp: Path) {
        for ((file, yaml) in mapOf(
            "welcome-title.yml" to "{}",
            "welcome-actionbar.yml" to "worlds: {}",
            "advanced.yml" to "{}",
            "styles.yml" to "styles: {}",
            "config.yml" to "welcome-title: {title: Old}",
        )) {
            val folder = temp.resolve(file).createDirectory()
            folder.resolve(file).writeText(yaml)
            folder.resolve("welcome.yml").createFile()
            if (file != "welcome-title.yml") folder.resolve("welcome-title.yml").createFile()

            val installed = ConfigurationManager(resources, folder)
            if (file == "config.yml") {
                assertEquals("Old", installed.welcomes?.default?.enabledEntries?.single()?.value?.title)
                assertEquals(yaml, folder.resolve("config.yml.legacy-backup").readText())
            } else {
                assertEquals(0L, folder.resolve("welcome.yml").fileSize(), file)
                assertEquals(yaml, folder.resolve(file).readText())
            }
            if (file == "welcome-title.yml") assertEquals(setOf("nether-world"), installed.welcomeTitleConfiguration.worlds.keys)
            if (file == "welcome-actionbar.yml") assertEquals(emptySet(), installed.welcomeActionbarConfiguration.worlds.keys)
            assertEquals(if (file == "config.yml") 1 else 0, folder.listDirectoryEntries("*.legacy-backup*").size)
            val snapshot = contents(folder)
            repeat(2) { ConfigurationManager(resources, folder) }
            assertEquals(snapshot, contents(folder))
        }
    }

    @Test
    fun `bulk conversion preserves all 200 Announcement titles and the original file`(@TempDir folder: Path) {
        val titles = (1..200).associate { "item$it" to "Offer $it" }
        val original = buildString {
            appendLine("announcements:")
            for ((id, title) in titles) appendLine("  $id: {titles: [$title]}")
        }
        folder.resolve("announcer.yml").writeText(original)

        val conversion = convertAnnouncementsOffline(folder, apply = true)
        assertEquals(0, conversion.exitCode, conversion.errors.joinToString())
        assertEquals(original, folder.resolve("announcer.yml.backup").readText())
        val schedules = ConfigurationManager(resources, folder).announcerConfiguration.schedules
        assertEquals(titles, schedules.mapValues { (_, schedule) -> schedule.messages.single().message.fields.getValue("title").text() })
    }

    @Test
    fun `conversion keeps duplicate pairs and distinguishes blank and absent elements`(@TempDir folder: Path) {
        val file = folder.resolve("announcer.yml")
        file.writeText(
            """
            enabled: true
            announcements:
              news:
                titles: ["Same", "Same", "<nl>Only", "", "End"]
                actionbar: ["Pair", "Pair", ""]
              other:
                titles: ["Hi"]
                actionbar: ["First", "", "Last"]
            """.trimIndent(),
        )
        val original = file.readText()
        assertEquals(2, ConfigurationManager(resources, folder).announcerConfiguration.announcements.size)
        assertEquals(original, file.readText())
        val conversion = convertAnnouncementsOffline(folder, apply = true)
        assertEquals(0, conversion.exitCode, conversion.errors.joinToString())
        val schedules = ConfigurationManager(resources, folder).announcerConfiguration.schedules
        fun entries(name: String) = schedules.getValue(name).messages.map { node ->
            node.message.fields.mapValues { it.value.text() }
        }
        val pair = mapOf("title" to "Same", "actionbar" to "Pair")
        assertEquals(
            listOf(
                pair,
                pair,
                mapOf("subtitle" to "Only", "actionbar" to ""),
                mapOf("title" to ""),
                mapOf("title" to "End"),
            ),
            entries("news"),
        )
        assertEquals(
            listOf(
                mapOf("title" to "Hi", "actionbar" to "First"),
                mapOf("actionbar" to ""),
                mapOf("actionbar" to "Last"),
            ),
            entries("other"),
        )
    }

    @Test
    fun `fresh installations use disabled Announcement schedules`(@TempDir folder: Path) {
        val config = ConfigurationManager(resources, folder).announcerConfiguration
        assertEquals(false, config.enabled)
        assertEquals(emptyMap(), config.announcements)
        assertEquals(dev.tarkan.titlemanager.time.TitleManagerDuration.seconds(60), config.schedules.getValue("example").interval)
        assertEquals(2, config.schedules.getValue("example").messages.size)
    }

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
            """.trimIndent(),
        )
        examples.resolve("ravenhold/sidebar.yml").copyTo(folder.resolve("scoreboard.yml"))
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
