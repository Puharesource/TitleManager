package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.announcer.AnnouncerService
import org.junit.jupiter.api.io.TempDir
import org.koin.core.context.GlobalContext
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class AnnouncementScenarioTest {
    private fun File.schedule(yaml: String) {
        resolve("advanced.yml").writeText("usingConfig: true")
        for (feature in listOf("player-list", "scoreboard", "welcome-title", "welcome-actionbar")) {
            resolve("$feature.yml").writeText("enabled: false")
        }
        resolve("announcer.yml").writeText("enabled: true\n" + yaml.trimIndent())
    }

    @Test
    fun `elapsed interval starts with one interval and repeats while the Title is visible`(@TempDir folder: File) {
        folder.schedule("""
            schedules:
              notices:
                interval: 1s
                messages: [{title: First}, {title: Second}]
        """)
        scenario("1.20.4", folder) {
            timing(tps = 10)
            join("Alice", returning = true)
            advanceTo(10)
            assertEquals(null, client("Alice").title)
            // The Bukkit adapter hands off the timings and Title on successive ticks.
            advanceTo(12)
            assertEquals("First", client("Alice").title)
            advanceTo(19)
            assertEquals("First", client("Alice").title)
            advanceTo(22)
            assertEquals("Second", client("Alice").title)
        }
    }

    @Test
    fun `each delay starts at activation and the Actionbar lasts ten seconds after delivery`(@TempDir folder: File) {
        folder.schedule("""
            messages:
              event:
                title: Hello
                subtitle: One
                timings: {fadeIn: 0t, stay: 70t, fadeOut: 0t}
                delay: 1s
                actionbar: {text: Ready, delay: 5s, duration: 10s}
            schedules:
              events:
                initialDelay: 2t
                interval: 5m
                messages: [event]
        """)
        scenario("1.20.4", folder) {
            timing(tps = 10)
            join("Alice", returning = true)
            advanceTo(12)
            assertEquals(null, client("Alice").title)
            advanceTo(13)
            assertEquals("Hello", client("Alice").title)
            assertEquals("One", client("Alice").subtitle)
            advanceTo(52)
            assertEquals(null, client("Alice").actionbar)
            advanceTo(53)
            assertEquals("Ready", client("Alice").actionbar)
            val reference = checkNotNull(javaClass.getResource("/paper/1.20.4-api.hex")).readText()
                .lineSequence().take(4).map { it.substringAfter(' ') }.toList()
            assertEquals(reference, packets("Alice").map { it.id.toString(16) + it.payload.toHexString() })
            advanceTo(152)
            assertEquals("Ready", client("Alice").actionbar)
            advanceTo(153)
            assertEquals(null, client("Alice").actionbar)
        }
    }

    @Test
    fun `immediate startup advances an empty schedule without choosing and tick repeats follow server ticks`(@TempDir folder: File) {
        folder.schedule("""
            schedules:
              notices:
                interval: 20t
                initialDelay: 0s
                messages: [{title: First, subtitle: "%{name}"}, {title: Second}]
        """)
        scenario("1.20.4", folder) {
            timing(tps = 10)
            advanceTo(12)
            join("Alice", returning = true)
            join("Bob", returning = true)
            advanceTo(20)
            assertEquals(null, client("Alice").title)
            advanceTo(21)
            for (name in listOf("Alice", "Bob")) {
                assertEquals("First", client(name).title)
                assertEquals(name, client(name).subtitle)
            }
        }
    }

    @Test
    fun `pause preserves the remaining interval while active parts finish`(@TempDir folder: File) {
        folder.schedule("""
            schedules:
              notices:
                initialDelay: 2t
                interval: 10t
                messages:
                  - {title: First, subtitle: Notice, delay: 4t}
                  - {title: Second, subtitle: Notice}
        """)
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            val schedules = GlobalContext.get().get<AnnouncerService>()
            advanceTo(3)
            schedules.pause("notices")
            advanceTo(7)
            assertEquals("First", client("Alice").title)
            advanceTo(20)
            assertEquals("First", client("Alice").title)
            schedules.resume("notices")
            advanceTo(28)
            assertEquals("First", client("Alice").title)
            advanceTo(30)
            assertEquals("Second", client("Alice").title)
        }
    }

    @Test
    fun `next starts now and restarts the full interval without unpausing`(@TempDir folder: File) {
        folder.schedule("""
            schedules:
              notices:
                initialDelay: 200ms
                interval: 1s
                messages: [{title: First, subtitle: Notice}, {title: Second, subtitle: Notice}]
        """)
        scenario("1.20.4", folder) {
            timing(tps = 10)
            join("Alice", returning = true)
            val schedules = GlobalContext.get().get<AnnouncerService>()
            advanceTo(1)
            schedules.pause("notices")
            schedules.next("notices")
            advanceTo(2)
            assertEquals("First", client("Alice").title)
            advanceTo(15)
            assertEquals("First", client("Alice").title)
            schedules.resume("notices")
            advanceTo(24)
            assertEquals("First", client("Alice").title)
            advanceTo(26)
            assertEquals("Second", client("Alice").title)
        }
    }

    @Test
    fun `reset restores the initial delay and first selection`(@TempDir folder: File) {
        folder.schedule("""
            schedules:
              notices:
                initialDelay: 3t
                interval: 1m
                messages: [{title: First, subtitle: Notice}, {title: Second, subtitle: Notice}]
        """)
        scenario("1.20.4", folder) {
            val alice = join("Alice", returning = true)
            advanceTo(4)
            assertEquals("First", client("Alice").title)
            api.clearTitle(alice)
            GlobalContext.get().get<AnnouncerService>().reset("notices")
            advanceTo(7)
            assertEquals("", client("Alice").title)
            advanceTo(8)
            assertEquals("First", client("Alice").title)
        }
    }

    @Test
    fun `simultaneous schedules replace displays in configuration order after a stalled update`(@TempDir folder: File) {
        folder.schedule("""
            schedules:
              zulu:
                interval: 1s
                messages: [{title: Earlier, subtitle: First, actionbar: Elapsed}]
              alpha:
                interval: 4t
                messages: [{title: Later, subtitle: Second}]
              ignored:
                enabled: false
                interval: 4t
                messages: [{title: Disabled, subtitle: Third}]
        """)
        fun replay() = scenario("1.20.4", folder) {
            join("Alice", returning = true)
            advanceTo(3)
            timing(lagMillis = 1300)
            advanceTo(4)
            timing(lagMillis = 0)
            advanceTo(5)
            assertEquals("Elapsed", client("Alice").actionbar)
            assertEquals("Later", client("Alice").title)
            assertEquals("Second", client("Alice").subtitle)
        }
        replay().assertMatches(replay())
    }

    @Test
    fun `a hundred busy schedules leave no backlog on an empty server`(@TempDir folder: File) {
        val entries = (1..100).joinToString("\n") { name ->
            "  event$name: {interval: 1t, messages: [event, other]}"
        }
        folder.schedule("messages: {event: {title: First, subtitle: Ready}, other: {title: Other}}\nschedules:\n$entries")
        scenario("1.20.4", folder) {
            advanceTo(1001)
            join("Alice", returning = true)
            advanceTo(1002)
            val schedules = GlobalContext.get().get<AnnouncerService>()
            for (id in 1..100) schedules.pause("event$id")
            advanceTo(1010)
            assertEquals("First", client("Alice").title)
            assertEquals("Ready", client("Alice").subtitle)
        }
    }
}
