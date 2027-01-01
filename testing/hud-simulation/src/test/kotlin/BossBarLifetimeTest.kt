package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class BossBarLifetimeTest {
    private fun settings(bars: String) = mapOf(
        "advanced.yml" to "usingConfig: true",
        "welcome-title.yml" to "enabled: false\nfirstJoin: {enabled: false}\nworlds: {}",
        "welcome-actionbar.yml" to "enabled: false\nfirstJoin: {enabled: false}\nworlds: {}",
        "player-list.yml" to "enabled: false\nworlds: {}",
        "scoreboard.yml" to "enabled: false\nworlds: {}",
        "boss-bars.yml" to "enabled: true\nbars:\n" + bars.prependIndent("  "),
    )

    @Test
    fun `a player arriving seven minutes into a ten minute event sees three minutes left`() {
        withScenarioFiles(settings("xp: {type: timed, text: Double, duration: 10m, progress: remaining}")) { folder ->
            scenario("1.20.4", folder) {
                timing(tps = 1)
                join("Alice")
                val event = bossBars.broadcast("xp")
                advanceTo(420)
                join("Bob")
                assertEquals(TitleManagerDuration.minutes(3), event.remaining)
                for (name in listOf("Alice", "Bob")) assertEquals(0.3f, client(name).bossBars.single().progress)
                advanceTo(599)
                assertEquals(TitleManagerDuration.seconds(1), event.remaining)
                advanceTo(600)
                assertFalse(event.isActive)
                for (name in listOf("Alice", "Bob")) assertEquals(emptyList(), client(name).bossBars)
            }
        }
    }

    @Test
    fun `personal bars resume on reconnect and tick deadlines continue offline during lag`() {
        val bars = settings("race: {type: timed, text: Race, duration: 20t, progress: remaining}")
        withScenarioFiles(bars) { folder ->
            scenario("1.9", folder) {
                timing(tps = 10)
                val alice = join("Alice")
                join("Bob")
                val race = bossBars.show("race", alice)
                disconnect("Alice")
                advanceTo(15)
                join("Alice")
                assertEquals(TitleManagerDuration.ticks(5), race.remaining)
                assertEquals(0.25f, client("Alice").bossBars.single().progress)
                disconnect("Alice")
                advanceTo(20)
                join("Alice")
                assertFalse(race.isActive)
                assertEquals(emptyList(), client("Alice").bossBars)
                assertEquals(emptyList(), packets("Bob"))
            }
        }
    }

    @Test
    fun `a controlled world broadcast captures its audience until explicitly closed`() {
        withScenarioFiles(settings("alert: {type: controlled, text: Repair, progress: 75}")) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice", world = "arena")
                join("Bob")
                val server = alice.server
                val initialTasks = server.scheduler.pendingTasks.map { it.taskId }.toSet()
                val notice = bossBars.broadcast("alert", alice.world.players)
                changeWorld("Alice", "world")
                changeWorld("Bob", "arena")
                join("Carol", world = "arena")
                advanceTo(600)
                assertEquals(0.75f, client("Alice").bossBars.single().progress)
                assertEquals(1, packets("Alice").size)
                assertEquals(emptyList(), server.scheduler.pendingTasks.filter { it.taskId !in initialTasks })
                disconnect("Alice")
                join("Alice")
                assertEquals("Repair", client("Alice").bossBars.single().text)
                assertEquals(null, notice.remaining)
                notice.close()
                assertFalse(notice.isActive)
                assertEquals(emptyList(), client("Alice").bossBars)
                for (name in listOf("Bob", "Carol")) assertEquals(emptyList(), packets(name))
            }
        }
    }

    @Test
    fun `replacement reuses the visible bar and survives the old handle and deadline`() {
        withScenarioFiles(settings("race: {type: timed, text: Race, duration: 500ms, progress: remaining}")) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                val first = bossBars.show("race", alice)
                val original = client("Alice").bossBars.single()
                advanceTo(9)
                val replacement = bossBars.show("race", alice)
                assertFalse(first.isActive)
                assertEquals(original, client("Alice").bossBars.single())
                first.close()
                advanceTo(10)
                assertEquals(0.9f, client("Alice").bossBars.single().progress)
                advanceTo(18)
                assertEquals(TitleManagerDuration.milliseconds(50), replacement.remaining)
                advanceTo(19)
                assertFalse(replacement.isActive)
                assertEquals(emptyList(), client("Alice").bossBars)
            }
        }
    }

    @Test
    fun `controlled replacement and cancellation are local to the same owner and audience`() {
        withScenarioFiles(settings("alert: {type: controlled, text: Repair}")) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                val bob = join("Bob")
                val guide = org.mockbukkit.mockbukkit.MockBukkit.createMockPlugin("Guide")
                val first = bossBars.show("alert", alice)
                val bobNotice = bossBars.show("alert", bob)
                val independent = bossBars.show("alert", alice, owner = guide)
                val before = client("Alice").bossBars
                assertEquals(2, before.size)
                val replacement = bossBars.show("alert", alice)
                first.close()
                assertEquals(before, client("Alice").bossBars)
                replacement.close()
                assertEquals(before.last(), client("Alice").bossBars.single())
                assertEquals("Repair", client("Bob").bossBars.single().text)
                independent.close()
                bobNotice.close()
                for (name in listOf("Alice", "Bob")) assertEquals(emptyList(), client(name).bossBars)
            }
        }
    }

    @Test
    fun `only a valid reload edits running bars and preserves the original deadline`() {
        val bars = """
            xp: {type: timed, text: Double, duration: 1s, progress: remaining}
            alert: {type: controlled, text: Repair}
            news: {type: controlled, text: Notice}
        """.trimIndent()
        withScenarioFiles(settings(bars)) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                val event = bossBars.broadcast("xp")
                val notice = bossBars.show("alert", alice)
                val news = bossBars.broadcast("news")
                advanceTo(10)
                val visible = client("Alice").bossBars
                assertFailsWith<ConfigurationException> { reload(settings(bars.replace("1s", "0s"))) }
                assertEquals(visible, client("Alice").bossBars)
                reload(
                    settings(
                        bars.substringBefore("news:").replace("1s", "2h")
                            .replace("Double", "Triple").replace("Repair", "Restart"),
                    ),
                )
                val updated = client("Alice").bossBars
                assertEquals(listOf("Triple", "Restart"), updated.map { it.text })
                assertEquals(visible.take(2).map { it.id }, updated.map { it.id })
                assertEquals(0.5f, updated.first().progress)
                assertFalse(news.isActive)
                advanceTo(20)
                assertFalse(event.isActive)
                assertEquals("Restart", client("Alice").bossBars.single().text)
                notice.close()
                assertEquals(emptyList(), client("Alice").bossBars)
            }
        }
    }

    @Test
    fun `1_8 reports unavailable support before activating a broadcast`() {
        withScenarioFiles(settings("alert: {type: controlled, text: Repair}")) { folder ->
            scenario("1.8.8", folder) {
                join("Alice")
                val failure = assertFailsWith<UnsupportedOperationException> { bossBars.broadcast("alert") }
                kotlin.test.assertContains(failure.message.orEmpty(), "requires Minecraft 1.9+")
                assertEquals(emptyList(), client("Alice").bossBars)
            }
        }
    }

    @Test
    fun `a restart discards temporary bars even when their definitions still exist`() {
        val bars = settings("a: {type: timed, text: Quest, duration: 1h, progress: 50}\nb: {type: controlled, text: News}")
        withScenarioFiles(bars) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                bossBars.show("a", alice)
                bossBars.broadcast("b")
                advanceTo(100)
                assertEquals(listOf(0.5f, 1f), client("Alice").bossBars.map { it.progress })
                assertEquals(2, packets("Alice").size)
            }
            scenario("1.20.4", folder) {
                join("Alice")
                assertEquals(emptyList(), client("Alice").bossBars)
            }
        }
    }
}
