package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarDefinition
import org.junit.jupiter.api.io.TempDir
import org.mockbukkit.mockbukkit.MockBukkit
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class FeatureSwitchTest {
    private fun files(enabled: Boolean) = mapOf(
        "config.yml" to "schemaVersion: 1",
        "welcome.yml" to "enabled: false",
        "sidebar.yml" to "enabled: false",
        "player-list.yml" to "enabled: false",
        "boss-bars.yml" to """
            enabled: $enabled
            bars:
              auto: {text: Automatic}
              quest: {type: controlled, text: Quest}
              blocked: {type: controlled, enabled: false, text: Blocked}
        """.trimIndent(),
    )

    @Test
    fun `API-only reload stops automatic work without interrupting an owner or a named animation`(@TempDir folder: File) {
        val standard = files(true) + mapOf(
            "announcements.yml" to "enabled: true\nmessages: {info: {title: News}}\nschedules: {news: {interval: 10t, messages: [info]}}",
            "countdowns.yml" to "countdowns: {news: {duration: 12t, start: automatic, onComplete: info}}",
            "placeholders.yml" to "aliases: {team: Arena}",
            "animations/round.txt" to "[5]%{team} %{name}",
        )
        val manual = standard + ("config.yml" to "schemaVersion: 1\nmode: api-only")
        standard.forEach { (name, yaml) -> folder.resolve(name).apply { parentFile.mkdirs() }.writeText(yaml) }
        val trace = scenario("1.20.4", folder) {
            val alice = join("Alice")
            val manager = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Arena"))
            val bar = manager.bossBars.show(alice, "quest")
            val board = manager.sidebars.show(alice, SidebarDefinition.builder().heading("Match").build())
            advanceTo(4)
            assertEquals(listOf("Automatic", "Quest"), client("Alice").bossBars.map { it.text })
            repeat(3) { reload(manual) }
            assertEquals(0, pendingPluginTasks())
            advanceTo(22)
            assertEquals(null, client("Alice").title)
            assertEquals("Match", client("Alice").sidebar?.title)
            assertTrue(bar.isVisible(alice))
            assertEquals(listOf("Quest"), client("Alice").bossBars.map { it.text })
            assertEquals(0, pendingPluginTasks())
            command("tm msg Alice \${round}")
            advanceTo(25)
            assertEquals("Arena Alice", client("Alice").title)
            bar.close()
            board.close()
        }
        assertEquals(HudWork(), trace.work(6L..21))
    }

    @Test
    fun `API-only starts Countdowns on demand and returns to idle after the last delivery`(@TempDir folder: File) {
        val settings = files(true) + mapOf(
            "config.yml" to "schemaVersion: 1\nmode: api-only",
            "welcome.yml" to "enabled: true\ntitle: Hello",
            "announcements.yml" to """
                enabled: true
                messages: {finish: {title: Finish, delay: 3t}}
                schedules: {news: {interval: 4t, messages: [finish]}}
            """.trimIndent(),
            "countdowns.yml" to """
                countdowns:
                  race: {duration: 10t, start: automatic, onComplete: finish}
                  personal: {scope: player, duration: 10t, start: automatic}
            """.trimIndent(),
        )
        settings.forEach { (name, yaml) -> folder.resolve(name).writeText(yaml) }
        val trace = scenario("1.20.4", folder) {
            val alice = join("Alice").apply { isOp = true }
            val bars = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Arena")).bossBars
            fun checkTimer(request: String, expected: String) {
                command("tm cd $request", alice)
                assertContains(checkNotNull(alice.nextMessage()), expected)
            }
            advanceTo(15)
            checkTimer("status race", "idle")
            checkTimer("status -player=Alice personal", "idle")
            assertEquals(0, pendingPluginTasks())
            val owned = bars.show(alice, "quest")
            checkTimer("start race", "running")
            advanceTo(20)
            repeat(3) { reload(settings + ("welcome.yml" to "title: Hello $it")) }
            checkTimer("status race", "5t")
            assertTrue(owned.isVisible(alice))
            advanceTo(27)
            assertEquals(null, client("Alice").title)
            advanceTo(30)
            checkTimer("status race", "completed")
            assertEquals("Finish", client("Alice").title)
            owned.close()
            advanceTo(45)
            assertEquals(0, pendingPluginTasks())
        }
        assertEquals(HudWork(), trace.work(0L..14))
        assertEquals(HudWork(), trace.work(31L..45))
    }

    @Test
    fun `API-only validates requestable expressions before replacing a live design`(@TempDir folder: File) {
        val settings = files(true) + mapOf(
            "config.yml" to "schemaVersion: 1\nmode: api-only",
            "sidebar.yml" to "enabled: true\ntitle: '%{balance}'\nrows: [Info]",
            "actionbar.yml" to "enabled: true\ntext: '%{group}'",
        )
        settings.forEach { (name, yaml) -> folder.resolve(name).writeText(yaml) }
        scenario("1.20.4", folder) {
            val alice = join("Alice")
            val bars = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Arena")).bossBars
            val owned = bars.show(alice, "quest")
            val invalid = mapOf(
                "boss-bars.yml" to "bars: {quest: {type: controlled, text: '\${missing}'}}",
                "actionbar.yml" to "messages: {warning: {text: '%{balance|format:missing}'}}",
                "announcements.yml" to "messages: {notice: {title: '\${missing}'}}",
                "countdowns.yml" to "countdowns: {race: {duration: 5t, onComplete: {title: '\${missing}'}}}",
            )
            for ((file, yaml) in invalid) {
                val error = assertFailsWith<ConfigurationException>(file) { reload(settings + (file to yaml)) }
                assertTrue(file in error.message.orEmpty(), error.message)
                assertTrue(owned.isVisible(alice))
                assertEquals("Quest", client("Alice").bossBars.single().text)
            }
        }
    }

    @Test
    fun `switching automatic bars preserves named requests until their owners close them`(@TempDir folder: File) {
        files(false).forEach { (name, yaml) -> folder.resolve(name).writeText(yaml) }
        val trace = scenario("1.20.4", folder) {
            val alice = join("Alice")
            val bars = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Arena")).bossBars
            fun labels() = client("Alice").bossBars.map { it.text }
            advanceTo(10)
            assertEquals(emptyList(), labels())
            assertFailsWith<IllegalArgumentException> { bars.show(alice, "blocked") }
            command("tm bb show Alice quest", alice)
            assertEquals(emptyList(), labels())
            command("tm bb show Alice quest")
            assertEquals(listOf("Quest"), labels())
            val owned = bars.show(alice, "quest")
            assertEquals(listOf("Quest", "Quest"), labels())
            reload(files(true))
            assertEquals(listOf("Automatic", "Quest", "Quest"), labels())
            reload(files(false))
            assertEquals(listOf("Quest", "Quest"), labels())
            command("tm bb clear Alice")
            assertTrue(owned.isVisible(alice))
            assertEquals(listOf("Quest"), labels())
            advanceTo(30)
            owned.close()
            assertEquals(emptyList(), labels())
            advanceTo(60)
        }
        assertEquals(HudWork(), trace.work(0L..9))
        assertEquals(HudWork(), trace.work(11L..29))
        assertEquals(1, trace.work(30L..30, "Alice", Display.BOSS_BAR).packets)
        assertEquals(HudWork(), trace.work(31L..60))
    }

    @Test
    fun `a legacy disabled switch blocks requests until explicit migration`(@TempDir folder: File) {
        val legacy = files(false) - "config.yml" + mapOf(
            "advanced.yml" to "usingConfig: true\ntextFormat: minimessage",
            "placeholder.yml" to "locale: en-US",
        )
        legacy.forEach { (name, yaml) -> folder.resolve(name).writeText(yaml) }
        scenario("1.20.4", folder) {
            val alice = join("Alice")
            val bars = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Arena")).bossBars
            command("tm bb show Alice quest")
            assertEquals(emptyList(), client("Alice").bossBars)
            assertFailsWith<IllegalArgumentException> { bars.show(alice, "quest") }
            reload(legacy + ("config.yml" to "schemaVersion: 1"))
            val owned = bars.show(alice, "quest")
            assertTrue(owned.isVisible(alice))
            owned.close()
        }
    }

    @Test
    fun `a missing animation in a requestable bar rejects reload while automatic bars stay off`(@TempDir folder: File) {
        val settings = files(false)
        settings.forEach { (name, yaml) -> folder.resolve(name).writeText(yaml) }
        scenario("1.20.4", folder) {
            val alice = join("Alice")
            val bars = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Arena")).bossBars
            val owned = bars.show(alice, "quest")
            val invalid = settings.getValue("boss-bars.yml").replace("Quest", "'\${missing}'")
            val error = assertFailsWith<ConfigurationException> { reload(settings + ("boss-bars.yml" to invalid)) }
            assertTrue("bars.quest.text" in error.message.orEmpty(), error.message)
            assertTrue(owned.isVisible(alice))
            assertEquals("Quest", client("Alice").bossBars.single().text)
        }
    }

    @Test
    fun `scheduled and direct Announcements own their named displays while backgrounds stay off`(@TempDir folder: File) {
        fun messages(enabled: Boolean) = files(false) + mapOf(
            "actionbar.yml" to "enabled: false\ntext: Lobby\nmessages: {reward: {text: Reward, persistent: true}}",
            "announcements.yml" to """
                enabled: $enabled
                messages: {event: {title: Event, actionbar: {reference: reward}, bossBar: quest}}
                schedules: {news: {interval: 10t, initialDelay: 2t, messages: [event]}}
            """.trimIndent(),
        )
        messages(false).forEach { (name, yaml) -> folder.resolve(name).writeText(yaml) }
        val trace = scenario("1.20.4", folder) {
            val alice = join("Alice")
            val notices = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Arena")).announcements
            fun event() {
                assertEquals("Event", client("Alice").title)
                assertEquals("Reward", client("Alice").actionbar)
                assertEquals("Quest", client("Alice").bossBars.single().text)
            }
            fun cleared() {
                assertEquals("", client("Alice").title)
                assertEquals(null, client("Alice").actionbar)
                assertEquals(emptyList(), client("Alice").bossBars)
            }
            advanceTo(15)
            val direct = notices.send(alice, "event")
            advanceTo(17)
            event()
            assertTrue(direct.cancel())
            advanceTo(19)
            cleared()
            reload(messages(true))
            advanceTo(23)
            event()
            command("tm ann cancel news")
            advanceTo(25)
            cleared()
            reload(messages(false))
            advanceTo(46)
            cleared()
            command("tm ann send Alice event")
            advanceTo(48)
            event()
        }
        assertEquals(HudWork(), trace.work(0L..14))
        assertEquals(HudWork(), trace.work(26L..45))
        assertEquals(5, trace.work(0L..48, "Alice", Display.BOSS_BAR).packets)
    }

    @Test
    fun `a manual Countdown follower keeps its own activation across automatic starts and stops`(@TempDir folder: File) {
        fun timer(enabled: Boolean) = files(false) + mapOf(
            "countdowns.yml" to "countdowns: {race: {duration: 50t, start: automatic}}",
            "boss-bars.yml" to """
                enabled: $enabled
                bars:
                  race: {type: controlled, text: Race, progress: {countdown: race, follow: true}}
            """.trimIndent(),
        )
        timer(false).forEach { (name, yaml) -> folder.resolve(name).writeText(yaml) }
        val trace = scenario("1.20.4", folder) {
            val alice = join("Alice")
            advanceTo(5)
            assertEquals(emptyList(), client("Alice").bossBars)
            val bars = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Arena")).bossBars
            val owned = bars.show(alice, "race")
            assertEquals(0.9f, client("Alice").bossBars.single().progress)
            reload(timer(true))
            advanceTo(10)
            assertEquals(listOf(0.8f, 0.8f), client("Alice").bossBars.map { it.progress })
            reload(timer(false))
            advanceTo(15)
            assertTrue(owned.isVisible(alice))
            assertEquals(0.7f, client("Alice").bossBars.single().progress)
            command("tm cd cancel race")
            advanceTo(20)
            assertEquals(emptyList(), client("Alice").bossBars)
            advanceTo(60)
        }
        assertEquals(HudWork(), trace.work(0L..4))
        assertEquals(HudWork(), trace.work(21L..60))
    }

    @Test
    fun `automatic HUD switches leave owned sessions alone and cancel pending greetings`(@TempDir folder: File) {
        fun hud(enabled: Boolean) = files(false) + mapOf(
            "welcome.yml" to "enabled: $enabled\ntitle: Welcome\nbossBar: quest\ndelay: 5t",
            "sidebar.yml" to "enabled: $enabled\ntitle: Home\nrows: [Info]",
            "player-list.yml" to "enabled: $enabled\nheader: Lobby\nfooter: Info",
            "actionbar.yml" to "enabled: $enabled\ntext: Background",
        )
        hud(false).forEach { (name, yaml) -> folder.resolve(name).writeText(yaml) }
        val trace = scenario("1.20.4", folder) {
            val alice = join("Alice")
            advanceTo(8)
            val manager = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Arena"))
            val list = manager.playerLists.show(alice, "Match", "Final")
            val board = manager.sidebars.show(alice, SidebarDefinition.builder().heading("Round").build())
            val foreground = manager.actionbars.showPersistent(alice, "Fight")
            advanceTo(10)
            reload(hud(true))
            join("Bob")
            advanceTo(13)
            assertEquals("Home", client("Bob").sidebar?.title)
            assertEquals("Background", client("Bob").actionbar)
            reload(hud(false))
            advanceTo(20)
            val view = client("Alice").apply { playerListOpen = true }
            assertEquals("Match", view.playerList?.header)
            assertEquals("Round", view.sidebar?.title)
            assertEquals("Fight", view.actionbar)
            assertEquals(null, client("Bob").title)
            assertEquals(null, client("Bob").sidebar)
            assertEquals(null, client("Bob").actionbar)
            assertEquals(emptyList(), client("Bob").bossBars)
            list.close()
            board.close()
            foreground.close()
            advanceTo(60)
            assertEquals("", client("Alice").apply { playerListOpen = true }.playerList?.header)
            assertEquals(null, client("Alice").sidebar)
            assertEquals(null, client("Alice").actionbar)
        }
        assertEquals(HudWork(), trace.work(0L..7))
        assertEquals(HudWork(), trace.work(23L..60))
    }
}
