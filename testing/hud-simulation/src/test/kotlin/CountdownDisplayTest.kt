package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.CountdownAdjustEvent
import dev.tarkan.titlemanager.bukkit.api.CountdownCompleteEvent
import dev.tarkan.titlemanager.bukkit.api.CountdownEvent
import dev.tarkan.titlemanager.bukkit.api.CountdownPauseEvent
import dev.tarkan.titlemanager.bukkit.api.CountdownResumeEvent
import dev.tarkan.titlemanager.hud.PlayerListPacket
import dev.tarkan.titlemanager.hud.TitlePacket
import dev.tarkan.titlemanager.time.CountdownNotification
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.junit.jupiter.api.io.TempDir
import org.mockbukkit.mockbukkit.MockBukkit
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class CountdownDisplayTest {
    @Test
    fun `inline Countdown text keeps its source format beside an inherited Announcement`(@TempDir folder: File) {
        folder.configure(
            """
            event:
              duration: 8t
              start: automatic
              milestones: {5t: {reference: warning, subtitle: '<gold>Now</gold>'}}
              onComplete: {title: '<green>Done</green>'}
            """.trimIndent(),
        )
        folder.resolve("advanced.yml").writeText("usingConfig: true\ntextFormat: minimessage")
        folder.resolve("announcer.yml").writeText(
            """
            enabled: false
            textFormat: legacy
            messages: {warning: {title: '&cReady'}}
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            advanceTo(5)
            assertEquals("§cReady", client("Alice").title)
            assertEquals("§6Now", client("Alice").subtitle)
            advanceTo(10)
            assertEquals("§aDone", client("Alice").title)
        }
    }

    @Test
    fun `a personal Milestone delays its own copy of an Announcement without changing the schedule`(@TempDir folder: File) {
        folder.configure(
            """
            home:
              scope: player
              duration: 10t
              milestones: {5t: {reference: warning, subtitle: Private}}
            """.trimIndent(),
        )
        folder.resolve("announcer.yml").writeText(
            """
            enabled: true
            messages:
              warning: {title: "Hello %{name}", subtitle: Public, delay: 3t}
            schedules:
              notices: {initialDelay: 12t, interval: 1m, messages: [warning]}
            """.trimIndent(),
        )
        for (version in listOf("1.8.8", "1.20.4")) {
            scenario(version, folder) {
                val alice = join("Alice", returning = true)
                join("Bob", returning = true)
                checkNotNull(countdowns.personal("home", alice.uniqueId)).start()
                advanceTo(8)
                assertEquals(null, client("Alice").title)
                advanceTo(9)
                assertEquals("Hello Alice", client("Alice").title)
                assertEquals("Private", client("Alice").subtitle)
                assertEquals(0, packets("Bob").size)
                advanceTo(16)
                for (name in listOf("Alice", "Bob")) {
                    assertEquals("Hello $name", client(name).title)
                    assertEquals("Public", client(name).subtitle)
                }
            }
        }
    }

    @Test
    fun `a running server Countdown uses reloaded Announcements after lag for each ending`(@TempDir folder: File) {
        folder.configure(
            """
            event:
              duration: 12s
              start: automatic
              milestones: {10s: early, 5s: late}
              onComplete: finished
              onCancel: {reference: stopped, subtitle: Cancelled}
            """.trimIndent(),
        )
        fun messages(warning: String) = folder.resolve("announcer.yml").writeText(
            """
            enabled: false
            messages:
              early: {title: Obsolete}
              late: {title: "$warning"}
              finished: {title: Done}
              stopped: {title: Stopped}
            """.trimIndent(),
        )
        messages("Previous")
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            join("Bob", returning = true)
            advanceTo(20)
            messages("New")
            reload(ScenarioFiles(folder).read())
            timing(lagMillis = 7950)
            advanceTo(21)
            timing(lagMillis = 0)
            advanceTo(85)
            val timer = checkNotNull(countdowns.global("event"))
            timer.start()
            timer.cancel()
            advanceTo(88)
            for (name in listOf("Alice", "Bob")) {
                assertEquals(
                    listOf("New", "Done", "Stopped"),
                    decoded(name).filterIsInstance<TitlePacket.Title>().map { it.text }.filter(String::isNotEmpty),
                )
                assertEquals("Cancelled", client(name).subtitle)
            }
        }
    }

    @Test
    fun `a hundred personal warnings never broadcast or replay after the player leaves`(@TempDir folder: File) {
        folder.configure(
            (1..100).joinToString("\n") { id ->
                "home$id: {scope: player, duration: 10t, milestones: {9t: notice, 5t: notice}, onComplete: notice}"
            },
        )
        folder.resolve("announcer.yml").writeText("messages: {notice: {title: Private, delay: 2t}}")
        scenario("1.20.4", folder) {
            val alice = join("Alice", returning = true)
            join("Bob", returning = true)
            for (id in 1..100) checkNotNull(countdowns.personal("home$id", alice.uniqueId)).start()
            advanceTo(2)
            disconnect("Alice")
            advanceTo(11)
            join("Alice", returning = true)
            advanceTo(20)
            assertEquals(0, packets("Alice").size)
            assertEquals(0, packets("Bob").size)
        }
    }

    @Test
    fun `personal warnings and endings stay with their owner and reset sends nothing`(@TempDir folder: File) {
        folder.configure(
            """
            home:
              scope: player
              duration: 10t
              milestones: {5: {title: Soon}}
              onComplete: {title: Done}
              onCancel: {title: Stopped}
            """.trimIndent(),
        )
        for (version in listOf("1.8.8", "1.20.4")) {
            scenario(version, folder) {
                val alice = join("Alice", returning = true)
                join("Bob", returning = true)
                val timer = checkNotNull(countdowns.personal("home", alice.uniqueId))
                timer.start()
                advanceTo(7)
                assertEquals("Soon", client("Alice").title)
                timer.cancel()
                advanceTo(10)
                timer.start()
                timer.reset()
                timer.start()
                timer.subtract(TitleManagerDuration.ticks(100))
                advanceTo(15)
                timer.start()
                advanceTo(30)
                assertEquals(
                    listOf("Soon", "Stopped", "Done", "Soon", "Done"),
                    decoded("Alice").filterIsInstance<TitlePacket.Title>().map { it.text }.filter(String::isNotEmpty),
                )
                assertEquals(0, packets("Bob").size)
            }
        }
    }

    @Test
    fun `lag delivers only the latest warning to each player even with schedules disabled`(@TempDir folder: File) {
        folder.configure(
            """
            event:
              duration: 12s
              start: automatic
              milestones:
                5s:
                  title: Hello
                  subtitle: One
                  timings: {fadeIn: 0t, stay: 70t, fadeOut: 0t}
                  actionbar: {text: Ready, delay: 2t}
                10s: {title: Obsolete}
            """.trimIndent(),
        )
        folder.resolve("announcer.yml").writeText("enabled: false")
        scenario("1.20.4", folder) {
            val warnings = mutableListOf<Pair<TitleManagerDuration, Boolean>>()
            checkNotNull(countdowns.global("event")).observe {
                if (it is CountdownNotification.Milestone) warnings += it.threshold to it.missed
            }
            join("Alice", returning = true)
            join("Bob", returning = true)
            timing(lagMillis = 8950)
            advanceTo(1)
            assertEquals(listOf(TitleManagerDuration.seconds(10) to true, TitleManagerDuration.seconds(5) to false), warnings)
            timing(lagMillis = 0)
            advanceTo(5)
            val reference = checkNotNull(javaClass.getResource("/paper/1.20.4-api.hex")).readText()
                .lineSequence().take(4).map { it.substringAfter(' ') }.toList()
            for (name in listOf("Alice", "Bob")) {
                assertEquals("Hello", client(name).title)
                assertEquals("One", client(name).subtitle)
                assertEquals("Ready", client(name).actionbar)
                assertEquals(reference, packets(name).map { it.id.toString(16) + it.payload.toHexString() })
            }
        }
    }

    @Test
    fun `a late joiner reads every field at the shared deadline without shadowing a bare alias`(@TempDir folder: File) {
        folder.configure("Restart: {duration: 10m, start: automatic}")
        folder.resolve("placeholder.yml").writeText("aliases: {countdown: Lobby}")
        scenario("1.20.4", folder) {
            timing(lagMillis = 40950)
            advanceTo(7)
            val alice = join("Alice")
            api.actionbars.showPersistent(
                alice,
                "%{countdown} %{countdown:Restart} %{countdown:Restart:remaining} " +
                    "%{countdown:Restart:elapsed} %{countdown:Restart:percentage} %{countdown:Restart:seconds} " +
                    "%{countdown:Restart:state} %{countdown:Restart:HH:mm:ss}",
            )
            advanceTo(8)
            assertEquals("Lobby 04:32 04:32 05:28 45.33 272 running 00:04:32", client("Alice").actionbar)
        }
    }

    @Test
    fun `a visible message tracks controls and uses terminal text with zero numeric values`(@TempDir folder: File) {
        folder.configure("event: {duration: 10s, inactiveText: Waiting, completedText: Done}")
        scenario("1.20.4", folder) {
            val alice = join("Alice")
            val event = checkNotNull(countdowns.global("event"))
            api.actionbars.showPersistent(
                alice,
                "%{countdown:event:state} %{countdown:event} %{countdown:event:HH:mm:ss} " +
                    "%{countdown:event:seconds} %{countdown:event:percentage}",
            )
            fun checkAt(tick: Long, expected: String) {
                advanceTo(tick)
                assertEquals(expected, client("Alice").actionbar)
            }
            checkAt(1, "idle Waiting Waiting 0 0")
            event.start()
            advanceTo(101)
            event.pause()
            checkAt(105, "paused 00:05 00:00:05 5 50")
            event.add(TitleManagerDuration.seconds(5))
            checkAt(110, "paused 00:10 00:00:10 10 66.67")
            event.cancel()
            checkAt(115, "cancelled Waiting Waiting 0 0")
            event.start()
            checkAt(315, "completed Done Done 0 0")
        }
    }

    @Test
    fun `all displays refresh together and packet updates preserve the original expiry`(@TempDir folder: File) {
        folder.configure("event: {duration: 4s, start: automatic}")
        folder.resolve("scoreboard.yml").writeText("title: Time\nrows: ['%{countdown:event}']")
        folder.resolve("player-list.yml").writeText("header: '%{countdown:event}'\nfooter: '%{countdown:event:state}'")
        for (version in listOf("1.8.8", "1.20.4")) {
            scenario(version, folder) {
                fun watch(name: String) {
                    join(name, returning = true)
                    command("tm msg -fadein=0 -stay=50 -fadeout=0 $name %{countdown:event}<nl>%{countdown:event:seconds}")
                    command("tm amsg -duration=50t $name %{countdown:event}")
                }
                watch("Alice")
                watch("Bob")
                advanceTo(25)
                watch("Late")
                advanceTo(35)
                for (name in listOf("Alice", "Bob", "Late")) {
                    val screen = client(name).apply { playerListOpen = true }
                    assertEquals("00:03", screen.actionbar)
                    assertEquals("00:03", screen.sidebar!!.rows.single().text)
                    assertEquals("00:03", screen.playerList!!.header)
                    assertEquals("00:03", screen.title)
                    assertEquals("3", screen.subtitle)
                }
                advanceTo(51)
                assertEquals(null, client("Alice").title)
                assertEquals(null, client("Alice").actionbar)
                assertEquals("00:02", client("Late").title)
                advanceTo(100)
                assertEquals(
                    listOf("00:04", "00:03", "00:02"),
                    decoded("Alice").filterIsInstance<TitlePacket.Title>().map { it.text },
                )
                assertEquals(
                    listOf("00:04", "00:03", "00:02", "00:01", "00:00"),
                    decoded("Alice").filterIsInstance<PlayerListPacket.HeaderFooter>().map { it.header },
                )
            }
        }
    }

    @Test
    fun `a personal adjustment refreshes a Sidebar row without sending packets to the other player`(@TempDir folder: File) {
        folder.configure("home: {scope: player, duration: 10s, start: automatic}")
        folder.resolve("scoreboard.yml").writeText("title: Home\nrows: ['%{countdown:home}']")
        scenario("1.20.4", folder) {
            val alice = join("Alice", returning = true)
            join("Bob", returning = true)
            advanceTo(5)
            val before = packets("Bob").size
            checkNotNull(countdowns.personal("home", alice.uniqueId)).subtract(TitleManagerDuration.seconds(5))
            advanceTo(8)
            assertEquals("00:05", client("Alice").sidebar!!.rows.single().text)
            assertEquals("00:10", client("Bob").sidebar!!.rows.single().text)
            assertEquals(before, packets("Bob").size)
        }
    }

    @Test
    fun `native messages refresh until their initial expiry while the legacy animation counts in seconds`(@TempDir folder: File) {
        folder.configure("event: {duration: 500t, start: automatic}")
        scenario("1.20.4", folder) {
            timing(tps = 10)
            join("Alice", returning = true)
            join("Bob", returning = true)
            command("tm amsg Alice %{countdown:event:seconds}")
            command("tm amsg Bob \${countdown:10}")
            advanceTo(21)
            assertEquals("24", client("Alice").actionbar)
            assertEquals("8", client("Bob").actionbar)
            advanceTo(31)
            assertEquals(null, client("Alice").actionbar)
            advanceTo(91)
            assertEquals("1", client("Bob").actionbar)
            assertEquals((1L..91 step 10).toList(), packets("Bob").map { it.tick })
        }
    }

    @Test
    fun `a subsecond display reports the same reading in each slot at the end of a server tick`(@TempDir folder: File) {
        folder.configure("event: {duration: 40t, start: automatic}")
        folder.resolve("placeholder.yml").writeText("aliases: {left: '%{countdown:event:s.SSS}'}")
        folder.resolve("scoreboard.yml").writeText("title: '%{left}'\nrows: ['%{left}']")
        folder.resolve("player-list.yml").writeText("header: '%{left}'")
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            command("tm msg Alice %{left}")
            command("tm amsg Alice %{left}")
            advanceTo(12)
            val client = client("Alice").apply { playerListOpen = true }
            assertEquals("1.400", client.title)
            assertEquals(client.title, client.actionbar)
            assertEquals(client.title, client.playerList!!.header)
            assertEquals(client.title, client.sidebar!!.rows.single().text)
            assertEquals(client.title, client.sidebar!!.title)
        }
    }

    @Test
    fun `one changing display sends only new seconds despite a thousand idle timers and eight players`(@TempDir folder: File) {
        val idle = (1..1000).joinToString("\n") { "idle$it: {duration: 60s}" }
        folder.configure("event: {duration: 40s, start: automatic}\n$idle")
        folder.resolve("player-list.yml").writeText("header: '%{countdown:event:seconds}'\nfooter: ''")
        val version = "1.20.4"
        val names = (1..8).map { "Player$it" }
        // Independent Paper conversion of ten seconds of changes and an immediate completion.
        val expected = serverScenario(version) {
            val players = names.map { join(it) }
            for (second in 0..10) {
                advanceTo(maxOf(1L, second * 20L))
                players.forEach { it.setPlayerListHeaderFooter((40 - second).toString(), "") }
            }
            advanceTo(401)
            players.forEach { it.setPlayerListHeaderFooter("0", "") }
            advanceTo(600)
        }
        val actual = scenario(version, folder) {
            val observer = MockBukkit.createMockPlugin("Observer")
            val events = mutableListOf<CountdownEvent>()
            for (type in listOf(
                CountdownPauseEvent::class.java,
                CountdownAdjustEvent::class.java,
                CountdownResumeEvent::class.java,
                CountdownCompleteEvent::class.java,
            )) {
                observer.server.pluginManager.registerEvent(type, object : Listener {}, EventPriority.NORMAL, { _, event ->
                    events += event as CountdownEvent
                }, observer)
            }
            for (name in names) join(name, returning = true)
            advanceTo(200)
            command("tm cd pause event")
            advanceTo(400)
            assertEquals("30", client("Player1").apply { playerListOpen = true }.playerList!!.header)
            command("tm cd add event 5s")
            command("tm cd resume event")
            command("tm cd subtract event 35s")
            advanceTo(402)
            for (name in names) {
                assertEquals("0", client(name).apply { playerListOpen = true }.playerList!!.header)
                disconnect(name)
            }
            command("tm cd restart event")
            advanceTo(600)
            assertEquals(listOf(30000L, 35000L, 35000L, 0L, 0L), events.map { it.snapshot.remaining.quantity })
            assertEquals("event", events.filterIsInstance<CountdownCompleteEvent>().single().id)
        }
        for (name in names) {
            val packets = actual.packets.filter { it.recipient == name }
            actual.copy(packets = packets).assertMatches(
                expected.copy(
                    adapter = actual.adapter,
                    packets = expected.packets.filter { it.recipient == name },
                ),
            )
        }
    }

    private fun File.configure(definitions: String) {
        resolve("advanced.yml").writeText("usingConfig: true")
        for (feature in listOf("player-list", "scoreboard", "welcome-title", "welcome-actionbar", "actionbar")) {
            resolve("$feature.yml").writeText("enabled: false")
        }
        resolve("countdowns.yml").writeText("countdowns:\n" + definitions.prependIndent("  "))
    }
}
