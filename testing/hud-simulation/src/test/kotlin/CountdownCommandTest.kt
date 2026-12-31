package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class CountdownCommandTest {
    private val files = mapOf(
        "advanced.yml" to "usingConfig: true",
        "player-list.yml" to "enabled: false",
        "scoreboard.yml" to "enabled: false",
        "welcome-actionbar.yml" to "enabled: false",
        "actionbar.yml" to "enabled: false",
        "welcome-title.yml" to "enabled: false",
        "countdowns.yml" to """
            adHocRetention: 5t
            countdowns:
              race: {duration: 40t}
              event: {deadline: "1970-01-01T00:01:00Z"}
              home: {scope: player, duration: 10s}
        """.trimIndent(),
    )

    @Test
    fun `both aliases administer the same server timer and report its current reading`() {
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice", returning = true).apply { isOp = true }
                command("tm countdown start -silent race", alice)
                assertEquals(null, alice.nextMessage())
                advanceTo(10)
                command("tm cd status race", alice)
                val status = checkNotNull(alice.nextMessage())
                assertContains(status, "race")
                assertContains(status, "running")
                assertContains(status, "30t")
                command("tm cd start race", alice)
                assertContains(checkNotNull(alice.nextMessage()), "already active")
            }
        }
    }

    @Test
    fun `relative controls preserve the clock and reset to idle without activating`() {
        withScenarioFiles(files) { folder ->
            scenario("1.8.8", folder) {
                val alice = join("Alice", returning = true).apply { isOp = true }
                fun expect(request: String, vararg parts: String) {
                    command("tm cd $request", alice)
                    val response = checkNotNull(alice.nextMessage())
                    for (part in parts) assertContains(response, part, message = request)
                }
                expect("start race", "running", "40t")
                advanceTo(10)
                expect("pause race", "paused", "30t")
                advanceTo(20)
                expect("add race 5", "paused", "35t")
                expect("add race 2s", "tick durations")
                expect("subtract race 5x", "5x")
                expect("resume race", "running", "35t")
                advanceTo(25)
                expect("cancel race", "cancelled", "30t")
                expect("restart race", "running", "40t")
                expect("subtract race 50t", "completed", "0t")
                expect("reset race", "idle", "40t")
                advanceTo(100)
                expect("status race", "idle", "40t")
                assertEquals(0, packets("Alice").size)
            }
        }
    }

    @Test
    fun `absolute operations require a deadline with an explicit offset`() {
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice", returning = true).apply { isOp = true }
                for (request in listOf("pause event", "resume event", "add event 1s", "subtract event 5s")) {
                    command("tm cd $request", alice)
                    assertContains(checkNotNull(alice.nextMessage()), "relative")
                }
                command("tm cd setdeadline race 1970-01-01T00:01:00Z", alice)
                assertContains(checkNotNull(alice.nextMessage()), "absolute")
                for (value in listOf("1970-01-01T00:00:45", "later", "1970-01-01T00:00:30.0001Z")) {
                    command("tm cd setdeadline event $value", alice)
                    assertContains(checkNotNull(alice.nextMessage()), "offset")
                }
                command("tm cd status event", alice)
                assertContains(checkNotNull(alice.nextMessage()), "60000ms")
                command("tm cd setdeadline event 1970-01-01T01:00:15+01:00", alice)
                assertContains(checkNotNull(alice.nextMessage()), "15000ms")
                advanceTo(300)
                command("tm cd status event", alice)
                assertContains(checkNotNull(alice.nextMessage()), "completed")
            }
        }
    }

    @Test
    fun `personal control accepts exact online names and existing offline UUIDs only`() {
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice", returning = true).apply { isOp = true }
                val bob = join("Bob", returning = true)
                join("Bobby", returning = true)
                fun request(args: String): String {
                    command("tm cd $args", alice)
                    return checkNotNull(alice.nextMessage())
                }
                assertContains(request("start -player=Bob home"), "10000ms")
                assertContains(request("start -player=${alice.uniqueId} home"), "10000ms")
                advanceTo(20)
                command("tm cd add -player=Bob -silent home 1m5s", alice)
                assertEquals(null, alice.nextMessage())
                assertContains(request("status -player=Alice home"), "9000ms")
                assertContains(request("status -player=Bobby home"), "idle")
                disconnect("Bob")
                assertContains(request("pause -player=Bob home"), "online")
                assertContains(request("pause -player=${bob.uniqueId} home"), "74000ms")
                advanceTo(40)
                assertContains(request("status -player=${bob.uniqueId} home"), "paused")
                assertContains(request("status -player=Alice home"), "8000ms")
                assertContains(request("start home"), "-player")
            }
        }
    }

    @Test
    fun `invalid players and misplaced flags never affect global or personal runs`() {
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice", returning = true).apply { isOp = true }
                val bob = join("Bob", returning = true)
                join("Bobby", returning = true)
                command("tm cd start race")
                command("tm cd start -player=Alice home")
                command("tm cd start -player=Bob home")
                for (id in listOf("race", "home")) {
                    for (flag in listOf(
                        "-player", "-player=", "-pleyer=Bob", "-player=Bo", "-player=missing",
                        "-player=1-2-3-4-5", "-player=00000000-0000-0000-0000-000000000001",
                        "-player=Bob -player=Alice", "-world=world", "-silent=no",
                    )) {
                        command("tm cd cancel -silent $flag $id", alice)
                        checkNotNull(alice.nextMessage()) { flag }
                    }
                    command("tm cd cancel $id -player=Bob", alice)
                    assertContains(checkNotNull(alice.nextMessage()), "before")
                }
                command("tm cd cancel -player=Alice race", alice)
                assertContains(checkNotNull(alice.nextMessage()), "personal")
                command("tm cd start -player=Bob -silent home", alice)
                assertContains(checkNotNull(alice.nextMessage()), "already active")
                for (target in listOf("race", "-player=${bob.uniqueId} home", "-player=Alice home")) {
                    command("tm cd status $target", alice)
                    assertContains(checkNotNull(alice.nextMessage()), "running")
                }
                val carol = join("Carol", returning = true)
                command("tm cd status -player=Carol home")
                disconnect("Carol")
                command("tm cd start -player=${carol.uniqueId} home", alice)
                assertContains(checkNotNull(alice.nextMessage()), "offline")
            }
        }
    }

    @Test
    fun `ad hoc runs with the same id retain independent endings for the configured interval`() {
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice", returning = true).apply { isOp = true }
                val bob = join("Bob", returning = true)
                fun request(args: String): String {
                    command("tm cd $args", alice)
                    return checkNotNull(alice.nextMessage())
                }
                assertContains(request("start race 1s"), "unused")
                assertContains(request("start temp 1s5t"), "1s5t")
                assertContains(request("start temp 0"), "positive")
                assertContains(request("start temp 10t"), "10t")
                assertContains(request("start temp 20t"), "already active")
                assertContains(request("start -player=Bob temp 5s"), "5000ms")
                disconnect("Bob")
                advanceTo(5)
                assertContains(request("cancel -player=${bob.uniqueId} temp"), "cancelled")
                advanceTo(9)
                assertContains(request("status -player=${bob.uniqueId} temp"), "cancelled")
                advanceTo(10)
                assertContains(request("status -player=${bob.uniqueId} temp"), "offline")
                assertContains(request("status temp"), "completed")
                advanceTo(15)
                assertContains(request("status temp"), "Unknown")
                assertContains(request("start -player=${bob.uniqueId} temp 5s"), "online")
            }
        }
    }

    @Test
    fun `list and completion show addressable names without leaking private runs or creating timers`() {
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice", returning = true)
                val bob = join("Bob", returning = true)
                val root = checkNotNull(alice.server.getPluginCommand("titlemanager"))
                fun complete(vararg args: String) = root.tabComplete(alice, "tm", arrayOf("cd", *args))
                val names = listOf(
                    "start", "restart", "pause", "resume", "add", "subtract", "setdeadline",
                    "reset", "cancel", "status", "list",
                )
                for (operation in names) {
                    command("tm countdown $operation", alice)
                    assertContains(checkNotNull(alice.nextMessage()), "titlemanager.command.countdown.$operation")
                }
                updatePlayer("Alice", permissions = setOf("titlemanager.command.countdown.status"))
                assertEquals(listOf("status"), complete(""))
                assertEquals(emptyList(), complete("start", ""))
                assertEquals(listOf("-player=Bob"), complete("status", "-player=Bo"))
                assertEquals(listOf("-player", "-silent"), complete("status", "-"))
                assertEquals(listOf("-silent"), complete("status", "-player=Bob", "-"))
                assertEquals(emptyList(), complete("status", "-player=Bo", ""))
                alice.isOp = true
                assertEquals(names.sorted(), complete(""))
                command("tm cd start solo 5s")
                command("tm cd start -player=Bob secret 2m")
                assertEquals(listOf("event", "race", "solo"), complete("status", ""))
                assertEquals(listOf("home", "secret"), complete("status", "-player=Bob", ""))
                assertEquals(listOf("home"), complete("start", "-player=Alice", "h"))
                command("tm cd list", alice)
                assertContains(checkNotNull(alice.nextMessage()), "event, race, solo")
                command("tm cd list -player=Bob", alice)
                assertContains(checkNotNull(alice.nextMessage()), "home, secret")
                disconnect("Bob")
                assertEquals(listOf("secret"), complete("status", "-player=${bob.uniqueId}", ""))
                command("tm cd list -player=${bob.uniqueId}", alice)
                assertContains(checkNotNull(alice.nextMessage()), "secret")
                command("tm cd list -player=00000000-0000-0000-0000-000000000001", alice)
                assertContains(checkNotNull(alice.nextMessage()), "offline")
                assertEquals(emptyList(), complete("status", "race", "-"))
            }
        }
    }

    @Test
    fun `an existing offline ad hoc run can be replaced during retention but a new one cannot be created`() {
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice", returning = true).apply { isOp = true }
                val bob = join("Bob", returning = true)
                command("tm cd start -player=Bob jump 2t")
                disconnect("Bob")
                advanceTo(3)
                command("tm cd start -player=${bob.uniqueId} jump 40t", alice)
                assertContains(checkNotNull(alice.nextMessage()), "40t")
                command("tm cd start -player=${bob.uniqueId} new 40t", alice)
                assertContains(checkNotNull(alice.nextMessage()), "online")
                advanceTo(10)
                join("Bob", returning = true)
                command("tm cd status -player=Bob jump", alice)
                assertContains(checkNotNull(alice.nextMessage()), "33t")
            }
        }
    }
}
