package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AnnouncementCommandTest {
    private val files = mapOf(
        "advanced.yml" to "usingConfig: true",
        "announcer.yml" to """
            enabled: false
            messages:
              event: {chat: ['Notice for %{name}']}
        """.trimIndent(),
    )

    private val scheduled = files + (
        "announcer.yml" to """
        enabled: true
        messages:
          event: {chat: ['Notice for %{name}']}
        schedules:
          reminders:
            initialDelay: 6t
            interval: 10t
            messages:
              - {reference: event, chat: ['Local %{name}'], delay: 2t}
              - {id: finale, chat: [Finale]}
          inactive: {enabled: false, interval: 1t, messages: [event]}
          elapsed: {interval: 1m, messages: [event]}
        """.trimIndent()
        )

    @Test
    fun `console sends a named notice to one exact player while automatic scheduling is off`() {
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val bob = join("Bob", returning = true)
                val bobby = join("Bobby", returning = true)
                command("tm announce send -silent Bob event")
                assertEquals("Notice for Bob", bob.nextMessage())
                command("tm ann send Bo event")
                assertNull(bob.nextMessage())
                assertNull(bobby.nextMessage())
            }
        }
    }

    @Test
    fun `world and spherical radius limit a broadcast while unscoped notices reach everyone`() {
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice", world = "arena").apply { isOp = true }
                val bob = join("Bob", world = "arena")
                bob.teleport(alice.location.add(4.0, 0.0, 4.0))
                val carol = join("Carol")
                command("tm ann broadcast -world=arena event")
                assertEquals("Notice for Alice", alice.nextMessage())
                assertEquals("Notice for Bob", bob.nextMessage())
                assertNull(carol.nextMessage())
                command("tm announce broadcast -silent -radius=5 event", alice)
                assertEquals("Notice for Alice", alice.nextMessage())
                assertNull(alice.nextMessage())
                assertNull(bob.nextMessage())
                assertNull(carol.nextMessage())
                command("tm ann broadcast event")
                assertEquals("Notice for Alice", alice.nextMessage())
                assertEquals("Notice for Bob", bob.nextMessage())
                assertEquals("Notice for Carol", carol.nextMessage())
            }
        }
    }

    @Test
    fun `invalid targets report an error and never turn into a broadcast`() {
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice").apply { isOp = true }
                val bob = join("Bob")
                for (target in listOf(
                    "-world", "-world=", "-world=missing", "-radius", "-radius=NaN", "-radius=0",
                    "-radius=-1", "-radius=Infinity", "-world=world -world=world", "-radius=1 -world=world",
                    "-wrold=world", "-silent=yes", "-stay=2",
                )) {
                    command("tm ann broadcast $target event", alice)
                    assertNull(bob.nextMessage(), target)
                    kotlin.test.assertNotEquals("Notice for Alice", checkNotNull(alice.nextMessage()), target)
                    assertNull(alice.nextMessage())
                }
                command("tm ann broadcast -radius=10 event")
                command("tm ann broadcast event -world=world")
                command("tm ann send -world=world Bob event")
                command("tm ann preview -world=world event", alice)
                assertContains(checkNotNull(alice.nextMessage()), "-world")
                assertNull(bob.nextMessage())
            }
        }
    }

    @Test
    fun `inspection and private previews preserve the schedule clock and next choice`() {
        withScenarioFiles(scheduled) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice").apply { isOp = true }
                val bob = join("Bob")
                advanceTo(2)
                command("tm ann list", alice)
                assertContains(checkNotNull(alice.nextMessage()), "event")
                command("tm ann preview -schedule=reminders -silent event", alice)
                assertNull(alice.nextMessage())
                command("tm ann preview event", alice)
                assertEquals("Notice for Alice", alice.nextMessage())
                command("tm ann send -silent Alice event")
                assertEquals("Notice for Alice", alice.nextMessage())
                command("tm ann schedules", alice)
                val report = checkNotNull(alice.nextMessage())
                assertContains(report, "reminders (next in 4t)")
                assertContains(report, "elapsed (next in 59900ms)")
                assertContains(report, "inactive (disabled)")
                advanceTo(4)
                assertEquals("Local Alice", alice.nextMessage())
                advanceTo(7)
                assertNull(bob.nextMessage())
                advanceTo(8)
                assertEquals("Local Bob", bob.nextMessage())
                advanceTo(16)
                assertEquals("Finale", bob.nextMessage())
            }
        }
    }

    @Test
    fun `manual advancement stays paused until resume then waits a full interval`() {
        withScenarioFiles(scheduled) { folder ->
            scenario("1.8.8", folder) {
                val alice = join("Alice").apply { isOp = true }
                val bob = join("Bob")
                advanceTo(1)
                command("tm ann pause -silent reminders", alice)
                assertNull(alice.nextMessage())
                command("tm ann next reminders")
                advanceTo(3)
                assertEquals("Local Bob", bob.nextMessage())
                advanceTo(23)
                assertNull(bob.nextMessage())
                command("tm ann schedules", alice)
                assertEquals("Local Alice", alice.nextMessage())
                assertContains(checkNotNull(alice.nextMessage()), "reminders (paused, 10t remaining)")
                command("tm announce resume reminders")
                advanceTo(32)
                assertNull(bob.nextMessage())
                advanceTo(33)
                assertEquals("Finale", bob.nextMessage())
            }
        }
    }

    @Test
    fun `cancel skips the pending part without rewinding and reset restores the first entry and initial delay`() {
        withScenarioFiles(scheduled) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice").apply { isOp = true }
                val bob = join("Bob")
                advanceTo(6)
                command("tm ann cancel reminders", alice)
                assertContains(checkNotNull(alice.nextMessage()), "reminders")
                command("tm ann cancel reminders", alice)
                assertContains(checkNotNull(alice.nextMessage()), "No active")
                advanceTo(15)
                assertNull(bob.nextMessage())
                advanceTo(16)
                assertEquals("Finale", bob.nextMessage())
                command("tm ann next reminders")
                advanceTo(18)
                assertEquals("Local Bob", bob.nextMessage())
                command("tm ann pause reminders")
                command("tm ann reset reminders")
                advanceTo(30)
                assertNull(bob.nextMessage())
                command("tm ann resume reminders")
                advanceTo(37)
                assertNull(bob.nextMessage())
                advanceTo(38)
                assertEquals("Local Bob", bob.nextMessage())
            }
        }
    }
}
