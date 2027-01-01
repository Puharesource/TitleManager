package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlin.test.Test
import kotlin.test.assertEquals

class CountdownBossBarTest {
    private fun settings(bars: String, timer: String = "duration: 10s") = mapOf(
        "advanced.yml" to "usingConfig: true",
        "welcome-title.yml" to "enabled: false",
        "welcome-actionbar.yml" to "enabled: false",
        "player-list.yml" to "enabled: false",
        "scoreboard.yml" to "enabled: false",
        "countdowns.yml" to "countdowns: {event: {$timer}}",
        "boss-bars.yml" to "enabled: true\nbars:\n" + bars.trimIndent().prependIndent("  "),
    )

    @Test
    fun `a manual show cannot outlive or start the Countdown it follows`() {
        withScenarioFiles(
            settings(
                """
            time: {type: controlled, text: Time, progress: {countdown: event, follow: true}}
        """,
            ),
        ) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice", returning = true)
                command("tm bb show Alice time")
                advanceTo(1)
                assertEquals(emptyList(), client("Alice").bossBars)
                val event = checkNotNull(countdowns.global("event"))
                event.start()
                advanceTo(2)
                val override = bossBars.show("time", alice)
                override.setText("Personal")
                assertEquals("Personal", client("Alice").bossBars.single().text)
                event.restart()
                advanceTo(3)
                assertEquals(false, override.isActive)
                assertEquals("Time", client("Alice").bossBars.single().text)
                event.cancel()
                advanceTo(4)
                assertEquals(emptyList(), client("Alice").bossBars)
            }
        }
    }

    @Test
    fun `hiding survives reload and reconnect but not a new run between consecutive ticks`() {
        val config = settings(
            """
            time: {type: controlled, text: Time, progress: {countdown: event, follow: true}}
        """,
            "duration: 100t, start: automatic",
        )
        withScenarioFiles(config) { folder ->
            scenario("1.20.4", folder) {
                join("Alice", returning = true)
                join("Bob", returning = true)
                val event = checkNotNull(countdowns.global("event"))
                advanceTo(10)
                command("tm bb hide Alice time")
                disconnect("Alice")
                reload(config)
                join("Alice", returning = true)
                advanceTo(20)
                assertEquals(emptyList(), client("Alice").bossBars)
                assertEquals(0.8f, client("Bob").bossBars.single().progress)
                event.cancel()
                event.start()
                advanceTo(21)
                assertEquals(0.99f, client("Alice").bossBars.single().progress)
                event.reset()
                advanceTo(22)
                for (name in listOf("Alice", "Bob")) assertEquals(emptyList(), client(name).bossBars)
            }
        }
    }

    @Test
    fun `personal Countdown bars keep each player on their own timeline across a reconnect`() {
        withScenarioFiles(
            settings(
                """
            time: {type: controlled, text: Time, progress: {countdown: event, follow: true}}
            value: {text: Value, progress: {countdown: event}}
        """,
                "scope: player, duration: 100t, start: automatic, onDisconnect: pause",
            ),
        ) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice", returning = true)
                advanceTo(10)
                join("Bob", returning = true)
                advanceTo(20)
                assertEquals(listOf(0.8f, 0.8f), client("Alice").bossBars.map { it.progress })
                assertEquals(listOf(0.9f, 0.9f), client("Bob").bossBars.map { it.progress })
                disconnect("Alice")
                advanceTo(50)
                join("Alice", returning = true)
                assertEquals(listOf(0.8f, 0.8f), client("Alice").bossBars.map { it.progress })
                checkNotNull(countdowns.personal("event", alice.uniqueId)).cancel()
                advanceTo(51)
                assertEquals(0f, client("Alice").bossBars.single().progress)
                assertEquals(listOf(0.59f, 0.59f), client("Bob").bossBars.map { it.progress })
            }
        }
    }

    @Test
    fun `a stale handle or earlier Countdown cannot stop a replacement or rewind a reconnect`() {
        withScenarioFiles(
            settings(
                """
            time: {type: controlled, text: Time, progress: {countdown: event, follow: true}}
        """,
                "duration: 100t, start: automatic",
            ),
        ) { folder ->
            scenario("1.9", folder) {
                val alice = join("Alice", returning = true)
                timing(tps = 10)
                val event = checkNotNull(countdowns.global("event"))
                advanceTo(20)
                val first = bossBars.broadcast("time")
                advanceTo(30)
                val replacement = bossBars.broadcast("time")
                first.close()
                assertEquals(0.7f, client("Alice").bossBars.single().progress)
                disconnect(alice.name)
                advanceTo(60)
                join("Alice", returning = true)
                assertEquals(0.4f, client("Alice").bossBars.single().progress)
                event.cancel()
                advanceTo(61)
                assertEquals(false, replacement.isActive)
                assertEquals(emptyList(), client("Alice").bossBars)
                event.start()
                advanceTo(71)
                replacement.close()
                assertEquals(0.9f, client("Alice").bossBars.single().progress)
                command("tm bb bc -id=time Independent")
                event.cancel()
                advanceTo(72)
                assertEquals("Independent", client("Alice").bossBars.single().text)
            }
        }
    }

    @Test
    fun `a controlled bar follows start pause extension resume and completion without redundant packets`() {
        withScenarioFiles(
            settings(
                """
            time: {type: controlled, text: '%{countdown:event}', progress: {countdown: event, follow: true}}
        """,
            ),
        ) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice", returning = true)
                api.actionbars.showPersistent(alice, "%{countdown:event}")
                val event = checkNotNull(countdowns.global("event"))
                advanceTo(1)
                assertEquals(emptyList(), client("Alice").bossBars)
                event.start()
                timing(tps = 10)
                advanceTo(51)
                event.pause()
                advanceTo(52)
                val half = client("Alice").bossBars.single()
                assertEquals("00:05", half.text)
                assertEquals(0.5f, half.progress)
                val count = packets("Alice").size
                advanceTo(60)
                assertEquals(count, packets("Alice").size)
                event.add(TitleManagerDuration.seconds(5))
                advanceTo(61)
                assertEquals("00:10", client("Alice").bossBars.single().text)
                assertEquals(2f / 3, client("Alice").bossBars.single().progress)
                event.resume()
                advanceTo(131)
                join("Late", returning = true)
                for (name in listOf("Alice", "Late")) {
                    val bar = client(name).bossBars.single()
                    assertEquals(0.2f, bar.progress)
                    assertEquals("00:03", bar.text)
                    assertEquals(client("Alice").actionbar, bar.text)
                }
                advanceTo(161)
                for (name in listOf("Alice", "Late")) assertEquals(emptyList(), client(name).bossBars)
            }
        }
    }

    @Test
    fun `reading progress leaves the bar lifetime independent and agrees with text after lag`() {
        withScenarioFiles(
            settings(
                """
            time: {text: '%{countdown:event}', progress: {countdown: event}}
            elapsed: {type: controlled, text: Elapsed, progress: {countdown: event, inverted: true}}
        """,
            ),
        ) { folder ->
            scenario("1.20.4", folder) {
                join("Alice", returning = true)
                val event = checkNotNull(countdowns.global("event"))
                assertEquals(0f, client("Alice").bossBars.single().progress)
                event.start()
                timing(lagMillis = 6950)
                advanceTo(1)
                assertEquals("00:03", client("Alice").bossBars.single().text)
                bossBars.broadcast("elapsed")
                join("Late", returning = true)
                for (name in listOf("Alice", "Late")) {
                    assertEquals(listOf(0.3f, 0.7f), client(name).bossBars.map { it.progress })
                    assertEquals("00:03", client(name).bossBars.first().text)
                }
                advanceTo(2)
                assertEquals(listOf(0f, 1f), client("Alice").bossBars.map { it.progress })
            }
        }
    }
}
