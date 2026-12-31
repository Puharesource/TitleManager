package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.configuration.BossBarDefinition
import dev.tarkan.titlemanager.bukkit.configuration.BossBarType
import dev.tarkan.titlemanager.bukkit.configuration.WorldBossBarConfiguration
import dev.tarkan.titlemanager.hud.BossBarEffects
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlin.test.Test
import kotlin.test.assertEquals

class BossBarVisibilityTest {
    private fun settings(bars: String) = mapOf(
        "advanced.yml" to "usingConfig: true",
        "welcome-title.yml" to "enabled: false\nfirstJoin: {enabled: false}\nworlds: {}",
        "welcome-actionbar.yml" to "enabled: false\nfirstJoin: {enabled: false}\nworlds: {}",
        "player-list.yml" to "enabled: false\nworlds: {}",
        "scoreboard.yml" to "enabled: false\nworlds: {}",
        "boss-bars.yml" to "enabled: true\nbars:\n" + bars.prependIndent("  "),
    )

    @Test
    fun `personal then newest targeted then server broadcasts reveal current underlying progress`() {
        val bars = "race: {type: timed, text: Race, duration: 100t, progress: remaining}"
        withScenarioFiles(settings(bars)) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                val bob = join("Bob")
                val server = bossBars.broadcast("race")
                advanceTo(10)
                val first = bossBars.broadcast("race", listOf(alice))
                advanceTo(20)
                val second = bossBars.broadcast("race", listOf(alice, bob))
                advanceTo(30)
                val personal = bossBars.show("race", alice)
                advanceTo(40)
                assertEquals(0.9f, client("Alice").bossBars.single().progress)
                assertEquals(0.8f, client("Bob").bossBars.single().progress)
                personal.close()
                assertEquals(0.8f, client("Alice").bossBars.single().progress)
                second.close()
                assertEquals(0.7f, client("Alice").bossBars.single().progress)
                assertEquals(0.6f, client("Bob").bossBars.single().progress)
                first.close()
                assertEquals(0.6f, client("Alice").bossBars.single().progress)
                server.close()
                assertEquals(emptyList(), client("Alice").bossBars)
            }
        }
    }

    @Test
    fun `mandatory bars reserve slots even below optional bars and may overflow the limit`() {
        val bars = """
            z: {text: Z}
            a: {text: A}
            urgent: {text: Urgent, type: controlled, order: -5}
            first: {text: First, order: 10, mandatory: true}
            second: {text: Second, order: 20, type: controlled, mandatory: true}
            third: {text: Third, order: 30, type: controlled, mandatory: true}
        """.trimIndent()
        val files = settings(bars)
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                join("Alice")
                val urgent = bossBars.broadcast("urgent")
                fun labels() = client("Alice").bossBars.map { it.text }
                assertEquals(listOf("Urgent", "Z", "A", "First"), labels())
                reload(files + ("boss-bars.yml" to "maxVisibleBars: 2\n" + files.getValue("boss-bars.yml")))
                assertEquals(listOf("Urgent", "First"), labels())
                val second = bossBars.broadcast("second")
                val third = bossBars.broadcast("third")
                assertEquals(listOf("First", "Second", "Third"), labels())
                third.close()
                second.close()
                assertEquals(listOf("Urgent", "First"), labels())
                urgent.close()
                assertEquals(listOf("Z", "First"), labels())
            }
        }
    }

    @Test
    fun `world changes replace only specified properties and remove only the hidden effects`() {
        val bars = """
            storm: {text: Storm, effects: {darkenSky: true}}
            greeting:
              text: Hello
              color: blue
              style: segmented-10
              effects: {fog: true, playMusic: true}
              progress: 50
              worlds:
                world_nether: {text: Nether, color: red, effects: {fog: false}}
                world_the_end: {enabled: false}
            event:
              text: Start
              type: timed
              duration: 20t
              progress: remaining
              worlds:
                world_the_end: {enabled: false}
                world_nether: {progress: 80}
        """.trimIndent()
        withScenarioFiles(settings(bars)) { folder ->
            scenario("1.20.4", folder) {
                join("Alice")
                join("Bob", world = "world_nether")
                val greeting = client("Alice").bossBars.last()
                assertEquals(BossBarEffects(true, true, true), client("Alice").bossBarEffects)
                changeWorld("Alice", "world_nether")
                assertEquals(
                    greeting.copy(text = "Nether", color = "RED", effects = BossBarEffects(playMusic = true)),
                    client("Alice").bossBars.last(),
                )
                changeWorld("Alice", "world")
                bossBars.broadcast("event")
                advanceTo(5)
                assertEquals(0.75f, client("Alice").bossBars.last().progress)
                assertEquals(0.8f, client("Bob").bossBars.last().progress)
                changeWorld("Alice", "world_the_end")
                assertEquals("Storm", client("Alice").bossBars.single().text)
                assertEquals(BossBarEffects(darkenSky = true), client("Alice").bossBarEffects)
                advanceTo(12)
                changeWorld("Alice", "world")
                assertEquals(0.4f, client("Alice").bossBars.last().progress)
                assertEquals(BossBarEffects(true, true, true), client("Alice").bossBarEffects)
                changeWorld("Alice", "world_the_end")
                advanceTo(20)
                changeWorld("Alice", "world")
                assertEquals(listOf("Storm", "Hello"), client("Alice").bossBars.map { it.text })
            }
        }
    }

    @Test
    fun `a temporary broadcast replaces the persistent effects until it expires`() {
        val bars = """
            storm: {text: Storm, effects: {darkenSky: true}}
            greeting: {text: Hello, effects: {fog: true}}
        """.trimIndent()
        withScenarioFiles(settings(bars)) { folder ->
            scenario("1.9", folder) {
                val alice = join("Alice")
                val bob = join("Bob")
                val before = client("Alice").bossBars
                assertEquals(BossBarEffects(true, true, true), client("Alice").bossBarEffects)
                bossBars.broadcast(
                    "greeting",
                    definition = BossBarDefinition(
                        type = BossBarType.TIMED,
                        text = "News",
                        duration = TitleManagerDuration.ticks(4),
                    ),
                )
                assertEquals(before.last().id, client("Alice").bossBars.last().id)
                assertEquals(listOf("Storm", "News"), client("Alice").bossBars.map { it.text })
                assertEquals(BossBarEffects(darkenSky = true), client("Alice").bossBarEffects)
                val target = BossBarDefinition(type = BossBarType.CONTROLLED, text = "Group")
                val group = bossBars.broadcast("greeting", listOf(alice, bob), definition = target)
                val newer = bossBars.broadcast(
                    "greeting",
                    listOf(alice),
                    definition = target.copy(
                        text = "Arena",
                        worlds = mapOf("lobby" to WorldBossBarConfiguration(enabled = false)),
                    ),
                )
                val personal = bossBars.show("greeting", alice, definition = target.copy(text = "Personal"))
                fun greeting() = client("Alice").bossBars.last().text
                assertEquals("Personal", greeting())
                personal.close()
                assertEquals("Arena", greeting())
                changeWorld("Alice", "lobby")
                assertEquals("Group", greeting())
                changeWorld("Alice", "world")
                assertEquals("Arena", greeting())
                newer.close()
                assertEquals("Group", greeting())
                group.close()
                assertEquals("News", greeting())
                advanceTo(4)
                assertEquals(before, client("Alice").bossBars)
                assertEquals(BossBarEffects(true, true, true), client("Alice").bossBarEffects)
            }
        }
    }

    @Test
    fun `a limit skips hidden frames then shows only the current frame of surviving timers`() {
        val bars = """
            first: {text: First, type: timed, duration: 4t}
            expired: {text: Expired, type: timed, duration: 4t, effects: {fog: true}}
            label: {text: '${'$'}{label}', type: timed, duration: 20t, progress: remaining}
        """.trimIndent()
        val files = settings(bars)
        withScenarioFiles(
            files + mapOf(
                "boss-bars.yml" to "maxVisibleBars: 1\n" + files.getValue("boss-bars.yml"),
                "animations/label.txt" to "[2]%{world|round:0}\n[2]Wait\n[2]Go",
            ),
        ) { folder ->
            scenario("1.20.4", folder) {
                join("Alice")
                bossBars.broadcast("first")
                bossBars.broadcast("expired")
                bossBars.broadcast("label")
                advanceTo(3)
                assertEquals(null, hudWarning)
                assertEquals(1, packets("Alice").size)
                advanceTo(4)
                val revealed = client("Alice").bossBars.single()
                assertEquals("Go", revealed.text)
                assertEquals(0.8f, revealed.progress)
                assertEquals(BossBarEffects(), client("Alice").bossBarEffects)
                // One add, one removal and one add. No stale fill or flash of the expired bar.
                assertEquals(3, packets("Alice").size)
            }
        }
    }

    @Test
    fun `hiding optional bars keeps mandatory effects and reveals animated bars on the current frame`() {
        val bars = """
            storm: {text: Storm, mandatory: true, effects: {darkenSky: true}}
            banner: {text: '${'$'}{label}', effects: {playMusic: true, fog: true}}
        """.trimIndent()
        val files = settings(bars) + ("animations/label.txt" to "[2]Ready\n[2]%{world|round:0}\n[2]Go")
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                val storm = client("Alice").bossBars.first()
                assertEquals(BossBarEffects(true, true, true), client("Alice").bossBarEffects)
                bossBars.setOptionalVisible(alice, false)
                advanceTo(100)
                assertEquals(null, hudWarning)
                assertEquals(3, packets("Alice").size)
                assertEquals(storm, client("Alice").bossBars.single())
                assertEquals(BossBarEffects(darkenSky = true), client("Alice").bossBarEffects)
                bossBars.setOptionalVisible(alice, true)
                assertEquals("Go", client("Alice").bossBars.last().text)
                assertEquals(BossBarEffects(true, true, true), client("Alice").bossBarEffects)
            }
        }
    }

    @Test
    fun `hiding the newest targeted activation reveals the next one until a replacement starts`() {
        val bars = "race: {type: timed, text: Race, duration: 100t, progress: remaining}"
        withScenarioFiles(settings(bars)) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                val bob = join("Bob")
                bossBars.broadcast("race", listOf(alice, bob))
                advanceTo(10)
                val latest = bossBars.broadcast("race", listOf(alice))
                advanceTo(20)
                assertEquals(0.9f, client("Alice").bossBars.single().progress)
                latest.hide(alice)
                assertEquals(0.8f, client("Alice").bossBars.single().progress)
                disconnect("Alice")
                advanceTo(30)
                val back = join("Alice")
                assertEquals(0.7f, client("Alice").bossBars.single().progress)
                bossBars.broadcast("race", listOf(back))
                assertEquals(1f, client("Alice").bossBars.single().progress)
                assertEquals(0.7f, client("Bob").bossBars.single().progress)
            }
        }
    }

    @Test
    fun `an invalid frame on reveal keeps the last valid fill for this player`() {
        val bars = "load: {text: Load, progress: '${'$'}{fill}', worlds: {arena: {enabled: false}}}"
        val files = settings(bars) + ("animations/fill.txt" to "[2]75\n[2]%{world}\n[2]20")
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                join("Alice")
                assertEquals(0.75f, client("Alice").bossBars.single().progress)
                changeWorld("Alice", "arena")
                advanceTo(2)
                changeWorld("Alice", "world")
                assertEquals(0.75f, client("Alice").bossBars.single().progress)
                advanceTo(4)
                assertEquals(0.2f, client("Alice").bossBars.single().progress)
            }
        }
    }

    @Test
    fun `a world can enable a mandatory notice even when optional bars have no slots`() {
        val bars = """
            info: {text: Info}
            notice:
              enabled: false
              text: Stop
              worlds:
                arena: {enabled: true, mandatory: true}
        """.trimIndent()
        val files = settings(bars)
        withScenarioFiles(files + ("boss-bars.yml" to "maxVisibleBars: 0\n" + files.getValue("boss-bars.yml"))) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                assertEquals(emptyList(), client("Alice").bossBars)
                changeWorld("Alice", "arena")
                assertEquals("Stop", client("Alice").bossBars.single().text)
                bossBars.setOptionalVisible(alice, false)
                assertEquals("Stop", client("Alice").bossBars.single().text)
                changeWorld("Alice", "world")
                assertEquals(emptyList(), client("Alice").bossBars)
            }
        }
    }
}
