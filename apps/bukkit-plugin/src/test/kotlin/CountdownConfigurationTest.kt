import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationResourceProvider
import dev.tarkan.titlemanager.bukkit.configuration.validateOffline
import dev.tarkan.titlemanager.time.CountdownSnapshot
import dev.tarkan.titlemanager.time.CountdownState
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class CountdownConfigurationTest {
    @TempDir lateinit var folder: Path

    @Test
    fun `a mismatched Milestone retains its source and clock diagnosis`() {
        folder.resolve("countdowns.yml").writeText("countdowns:\n  race: {duration: 40t, milestones: {1s: end}}")
        val problem = validateOffline(folder).diagnostics.single { it.code == "countdown.clock" }
        assertEquals("countdowns.race.milestones.1s", problem.location.path)
        assertEquals(2, problem.location.line)
    }

    @Test
    fun `Countdown messages require available HUD displays independently of schedules`() {
        folder.resolve("countdowns.yml").writeText(
            """
            countdowns:
              home:
                duration: 10t
                milestones: {5t: {actionbar: Soon}}
                onComplete: {title: Done}
                onCancel: {subtitle: Cancelled}
            """.trimIndent(),
        )
        val errors = validateOffline(folder, mapOf("titles" to "unavailable", "actionbar" to "unavailable")).errors
        for (capability in listOf("titles", "actionbar")) {
            assertEquals(true, errors.any { "countdowns.yml" in it && capability in it }, errors.joinToString())
        }
    }

    @Test
    fun `Milestones require distinct positive thresholds on the timer clock and cannot run commands`() {
        reject("duration: 1m, milestones: {0s: {title: Soon}}", "milestones.0s")
        reject("duration: 10t, milestones: {1s: {title: Soon}}", "milestones.1s")
        reject("deadline: '2027-12-24T18:00:00Z', milestones: {5: {title: Soon}}", "milestones.5")
        reject("duration: 1m, milestones: {5s: {title: A}, 5000ms: {title: B}}", "milestones.5000ms")
        reject("duration: 1m, milestones: {5s: {title: Final, command: stop}}", "milestones.5s")
        reject("duration: 1m, onComplete: {title: End, commands: [stop]}", "onComplete")
    }

    @Test
    fun `offline checks allow bare aliases and report conflicting names and invalid duration patterns`() {
        val aliases = folder.resolve("placeholder.yml")
        aliases.writeText("aliases: {countdown: Lobby}")
        val playerList = folder.resolve("player-list.yml")
        playerList.writeText("header: '%{countdown} %{countdown:event:HH:mm:ss}'")
        assertEquals(emptyList(), validateOffline(folder).errors)

        playerList.writeText("header: '%{countdown:event:hh:mm:ss}'")
        val invalid = validateOffline(folder).errors.single()
        for (detail in listOf("player-list.yml", "header", "duration unit")) assertContains(invalid, detail)

        playerList.writeText("header: '%{countdown:event}'")
        aliases.writeText("aliases: {'CountDown:event': Lobby}")
        val conflict = validateOffline(folder).errors.single()
        for (detail in listOf("placeholder.yml", "CountDown:event", "reserved")) assertContains(conflict, detail)
    }

    private fun reject(settings: String, key: String) {
        folder.resolve("countdowns.yml").writeText("countdowns:\n  event: { $settings }")
        val report = validateOffline(folder)
        assertEquals(1, report.exitCode, settings)
        val message = report.errors.single()
        assertContains(message, "countdowns.yml")
        assertContains(message, "countdowns.event.$key", message = settings)
    }

    @Test
    fun `offline checks validate persistence and retention without loading player state`() {
        val file = folder.resolve("countdowns.yml")
        file.writeText("adHocRetention: 1t30s")
        assertContains(validateOffline(folder).errors.single(), "adHocRetention")
        file.writeText("countdowns:\n  quest: { duration: 1h, persistent: sometimes }")
        val error = validateOffline(folder).errors.single()
        for (key in listOf("countdowns.yml", "quest", "persistent")) assertContains(error, key)
        folder.resolve("countdown-state.json").writeText("private runtime data")
        file.writeText(
            """
            adHocRetention: 30s
            countdowns:
              quest: { duration: 1h, persistent: true, scope: player }
            """.trimIndent(),
        )
        assertEquals(emptyList(), validateOffline(folder).errors)
    }

    @Test
    fun `deadlines must identify one instant and origins must precede them`() {
        reject("deadline: '2027-12-24T18:00:00'", "deadline")
        reject("deadline: '2027-10-31T02:30:00', timezone: Europe/Copenhagen", "deadline")
        reject("deadline: '2027-03-28T02:30:00', timezone: Europe/Copenhagen", "deadline")
        reject("deadline: '2027-12-24T18:00:00+05:00', timezone: Europe/Copenhagen", "deadline")
        reject("deadline: '2027-12-24T18:00:00', timezone: Unknown/City", "timezone")
        reject("deadline: tomorrow", "deadline")
        reject("deadline: '2027-12-24T18:00:00Z', startsAt: '2027-12-22T18:00:00'", "startsAt")
        reject("deadline: '2027-12-24T18:00:00Z', startsAt: '2027-12-25T18:00:00Z'", "startsAt")
    }

    @Test
    fun `relative durations require one positive duration and no absolute settings`() {
        reject("", "duration")
        reject("duration: 0", "duration")
        reject("duration: 5t2s", "duration")
        reject("duration: 1h, deadline: '2027-12-24T18:00:00Z'", "duration")
        reject("duration: 1s, timezone: Europe/Copenhagen", "timezone")
        reject("duration: 1s, startsAt: '2027-12-24T18:00:00Z'", "startsAt")
        reject("duration: 5s, start: recurring", "start")
    }

    @Test
    fun `only personal definitions allow disconnect policies and deadlines cannot pause`() {
        reject("duration: 5s, scope: world", "scope")
        reject("duration: 5s, onDisconnect: cancel", "onDisconnect")
        reject("duration: 5s, scope: player, onDisconnect: reset", "onDisconnect")
        reject("deadline: '2027-12-24T18:00:00Z', scope: player, onDisconnect: pause", "onDisconnect")
        folder.resolve("countdowns.yml").writeText(
            """
            countdowns:
              teleport: { duration: 5s, scope: player, onDisconnect: pause }
              run: { duration: 5s, scope: player, onDisconnect: continue }
              bonus: { deadline: '2027-12-24T18:00:00Z', scope: player, onDisconnect: cancel }
            """.trimIndent(),
        )
        assertEquals(emptyList(), validateOffline(folder).errors)
    }

    @Test
    fun `Countdown formats use the shared duration patterns and optional fallback text`() {
        reject("duration: 5s, format: 'hh:mm:ss'", "format")
        folder.resolve("countdowns.yml").writeText(
            """
            countdowns:
              restart: { duration: 10m, inactiveText: 'No restart', completedText: 'Restarting' }
              event: { duration: 10m, format: compact }
            """.trimIndent(),
        )
        val resources = ConfigurationResourceProvider { javaClass.classLoader.getResourceAsStream(it) }
        val definitions = ConfigurationManager(resources, folder).countdownsConfiguration.definitions
        val restart = definitions.getValue("restart")
        val event = definitions.getValue("event")
        fun reading(state: CountdownState, seconds: Long) = CountdownSnapshot(state, TitleManagerDuration.minutes(10), TitleManagerDuration.seconds(seconds))
        assertEquals("No restart", restart.remainingText(reading(CountdownState.IDLE, 600)))
        assertEquals("04:32", restart.remainingText(reading(CountdownState.RUNNING, 272)))
        assertEquals("Restarting", restart.remainingText(reading(CountdownState.COMPLETED, 0)))
        assertEquals("", event.remainingText(reading(CountdownState.CANCELLED, 5)))
        assertEquals("4m 32s", event.remainingText(reading(CountdownState.PAUSED, 272)))
        assertEquals("0s", event.remainingText(reading(CountdownState.COMPLETED, 0)))
    }

    @Test
    fun `Countdown identifiers are unique and addressable in commands and placeholders`() {
        val file = folder.resolve("countdowns.yml")
        file.writeText(
            """
            countdowns:
              restart: { duration: 10m }
              restart: { duration: 1h }
            """.trimIndent(),
        )
        val duplicate = validateOffline(folder).errors.single()
        assertContains(duplicate, "countdowns.yml")
        assertContains(duplicate, "restart")
        for (invalid in listOf("", "my timer", "timer:seconds")) {
            file.writeText("countdowns:\n  '$invalid': { duration: 1h }")
            assertEquals(1, validateOffline(folder).exitCode, invalid)
        }
    }
}
