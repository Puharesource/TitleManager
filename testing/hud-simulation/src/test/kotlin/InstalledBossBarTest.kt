package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.BossBarDisplay
import dev.tarkan.titlemanager.bukkit.api.BossBarOptions
import dev.tarkan.titlemanager.bukkit.api.CountdownCompleteEvent
import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.bukkit.api.bossBar
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import dev.tarkan.titlemanager.time.DisconnectPolicy
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.boss.BarColor
import org.bukkit.boss.BarStyle
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.mockbukkit.mockbukkit.MockBukkit
import java.util.concurrent.CompletableFuture
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InstalledBossBarTest {
    @Test
    fun `an early API request on reconnect never flashes a hidden optional bar`() {
        val trace = scenario("1.20.4") {
            val alice = join("Alice").apply { isOp = true }
            command("tm bossbar toggle", alice)
            disconnect("Alice")
            reload(mapOf("config.yml" to "schemaVersion: 1\nmode: api-only"))
            val owner = MockBukkit.createMockPlugin("Arena")
            val bars = TitleManagerServices.requireFor(owner).bossBars
            val visibleAtRequest = mutableListOf<String>()
            owner.server.pluginManager.registerEvent(
                PlayerJoinEvent::class.java,
                object : Listener {},
                EventPriority.LOWEST,
                { _, event ->
                    val player = (event as PlayerJoinEvent).player
                    val bar = bars.show(player, "round", BossBarOptions("Round"))
                    if (bar.isVisible(player)) visibleAtRequest += player.name
                },
                owner,
            )
            join("Alice")
            join("Bob")
            assertEquals(listOf("Bob"), visibleAtRequest)
            advanceTo(10)
            assertEquals(emptyList(), client("Alice").bossBars)
            assertEquals("Round", client("Bob").bossBars.single().text)
        }
        assertEquals(HudWork(), trace.work(0L..10, "Alice", Display.BOSS_BAR))
    }

    @Test
    fun `native bars coexist and release only their own player connection and owner`() {
        val trace = scenario("1.20.4") {
            val alice = join("Alice")
            val guide = MockBukkit.createMockPlugin("Guide")
            val first = TitleManagerServices.requireFor(guide).bossBars
            val second = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Arena")).bossBars
            val old = first.show(alice, BossBarDisplay("Guide"))
            val extra = first.show(alice, BossBarDisplay("Travel"))
            val current = second.show(alice, BossBarDisplay("Arena"))
            assertEquals(listOf("Guide", "Travel", "Arena"), client("Alice").bossBars.map { it.text })
            extra.close()
            alice.server.pluginManager.disablePlugin(guide)
            assertTrue(old.isClosed)
            old.update(BossBarDisplay("Stale"))
            old.close()
            current.update(BossBarDisplay("Arena", 50.0))
            current.update(BossBarDisplay("Arena", 50.0))
            advanceTo(200)
            assertEquals("Arena", client("Alice").bossBars.single().text)
            assertEquals(0.5f, client("Alice").bossBars.single().progress)
            assertEquals(6, packets("Alice").size)
            disconnect("Alice")
            assertTrue(current.isClosed)
            repeat(8) {
                val session = second.show(join("Alice"), BossBarDisplay("Round"))
                disconnect("Alice")
                assertTrue(session.isClosed)
            }
        }
        assertEquals(HudWork(), trace.work(1L..199))
    }

    @Test
    fun `a completion event can restart and bind a new bar without delivering the old completion`() {
        val trace = scenario("1.20.4") {
            val owner = MockBukkit.createMockPlugin("Arena")
            val manager = TitleManagerServices.requireFor(owner)
            val timer = manager.countdowns.serverWide("race", TitleManagerDuration.ticks(20))
            val alice = join("Alice")
            var calls = 0
            val subscription = timer.onComplete { calls++ }
            var restart = true
            owner.server.pluginManager.registerEvent(
                CountdownCompleteEvent::class.java,
                object : Listener {},
                EventPriority.NORMAL,
                { _, _ ->
                    if (restart) {
                        restart = false
                        subscription.close()
                        timer.start()
                        manager.bossBars.show(alice, "round", BossBarOptions("Final"), timer)
                    }
                },
                owner,
            )
            timer.start()
            advanceTo(20)
            assertEquals("Final", client("Alice").bossBars.single().text)
            assertEquals(0, calls)
            advanceTo(40)
            assertEquals(emptyList(), client("Alice").bossBars)
            advanceTo(80)
        }
        assertEquals(HudWork(), trace.work(41L..80))
    }

    @Test
    fun `one definition starts independent activations even without automatic displays`() {
        val trace = scenario("1.20.4") {
            val owner = MockBukkit.createMockPlugin("Arena")
            val bars = TitleManagerServices.requireFor(owner).bossBars
            val alice = join("Alice")
            val definition = BossBarOptions("Round")
            val shared = bars.broadcast("race", definition)
            val group = bars.broadcast(listOf(alice), "race", definition)
            group.setText("Team")
            val personal = bars.show(alice, "race", BossBarOptions("Solo", TitleManagerDuration.ticks(10)))
            assertEquals("Solo", client("Alice").bossBars.single().text)
            advanceTo(5)
            val bob = join("Bob")
            assertEquals("Round", client("Bob").bossBars.single().text)
            advanceTo(10)
            assertFalse(personal.isActive)
            assertEquals("Team", client("Alice").bossBars.single().text)
            disconnect("Alice")
            assertTrue(shared.isVisible(bob))
            val current = join("Alice")
            assertFalse(group.isVisible(alice))
            assertTrue(group.isVisible(current))
            assertFailsWith<IllegalArgumentException> { bars.show(alice, "race", definition) }
            assertFailsWith<IllegalArgumentException> { bars.broadcast(listOf(alice), "race", definition) }
            advanceTo(100)
            owner.server.pluginManager.disablePlugin(owner)
            assertFalse(shared.isActive)
            assertFalse(group.isActive)
            assertEquals(emptyList(), client("Bob").bossBars)
            assertEquals(emptyList(), client("Alice").bossBars)
        }
        assertEquals(HudWork(), trace.work(11L..99))
    }

    @Test
    fun `support distinguishes legacy rejection and linked effects from independent flags`() {
        for (version in listOf("1.8.8", "1.13", "1.13.2")) {
            scenario(version) {
                val bars = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Arena")).bossBars
                val alice = join("Alice")
                val definition = BossBarOptions("Quest", fog = true)
                val support = bars.support(alice)
                assertEquals(bars.support().level, support.level)
                if (version == "1.8.8") {
                    assertEquals(SupportLevel.UNAVAILABLE, support.level)
                    val error = assertFailsWith<UnsupportedOperationException> { bars.show(alice, "info", definition) }
                    assertContains(error.message.orEmpty(), support.reason)
                    assertEquals(emptyList(), packets("Alice"))
                } else {
                    val linked = version == "1.13"
                    assertEquals(if (linked) SupportLevel.DEGRADED else SupportLevel.FULL, support.level)
                    if (linked) assertContains(support.reason, "linked")
                    bars.show(alice, "info", definition)
                    assertTrue(client("Alice").bossBarEffects.fog)
                    assertEquals(linked, client("Alice").bossBarEffects.playMusic)
                }
                disconnect("Alice")
                join("Alice")
                assertEquals(SupportLevel.UNAVAILABLE, bars.support(alice).level)
            }
        }
    }

    @Test
    fun `one exact countdown updates progress and label once per second across both delivery routes`() {
        val expected = serverScenario("1.20.4") {
            val alice = join("Alice")
            val bar = alice.server.createBossBar("Round 2", BarColor.WHITE, BarStyle.SOLID)
            bar.addPlayer(alice)
            advanceTo(20)
            bar.setTitle("Round 1")
            bar.progress = 0.5
            advanceTo(40)
            bar.removePlayer(alice)
        }
        for (adapter in titleTarget("1.20.4").adapters) {
            val trace = scenario("1.20.4", adapter = adapter) {
                val alice = join("Alice")
                val manager = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Arena"))
                val timer = manager.countdowns.serverWide("race", TitleManagerDuration.ticks(40))
                timer.start()
                val bar = manager.bossBars.broadcast("race", BossBarOptions("Round {seconds}"), timer)
                assertEquals("Round 2", client("Alice").bossBars.single().text)
                advanceTo(20)
                assertEquals("Round 1", client("Alice").bossBars.single().text)
                assertEquals(0.5f, client("Alice").bossBars.single().progress)
                assertTrue(bar.isVisible(alice))
                advanceTo(40)
                assertFalse(bar.isActive)
                assertEquals(emptyList(), client("Alice").bossBars)
                advanceTo(100)
            }

            // Native bar UUIDs are random. Compare every other byte to direct Bukkit delivery.
            fun Trace.output() = packets.map { Triple(it.tick, it.id, it.payload.toHexString().drop(32)) }
            assertEquals(expected.output(), trace.output())
            assertEquals(expected.work().copy(renders = 2, conversions = 2, scheduled = 2), trace.work())
            assertEquals(listOf(20L, 40L), trace.operations.filter { it.kind == HudOperation.Kind.COUNTDOWN }.map { it.tick })
            assertEquals(HudWork(), trace.work(41L..100))
        }
    }

    @Test
    fun `closing or replacing a countdown releases only the bars following that handle`() {
        val trace = scenario("1.20.4") {
            val alice = join("Alice")
            val manager = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Arena"))
            val duration = TitleManagerDuration.ticks(100)
            val timer = manager.countdowns.serverWide("race", duration)
            val label = BossBarOptions("Round {seconds}")
            timer.start()
            val old = manager.bossBars.broadcast("race", label, timer)
            val other = manager.bossBars.broadcast(listOf(alice), "team", label, timer)
            val replacement = manager.bossBars.broadcast("race", BossBarOptions("Stand by"))
            old.close()
            advanceTo(5)
            val next = manager.countdowns.serverWide("race", duration)
            assertFalse(other.isActive)
            assertTrue(replacement.isVisible(alice))
            assertEquals("Stand by", client("Alice").bossBars.single().text)
            next.start()
            val second = manager.bossBars.show(alice, "race", label, next)
            assertEquals("Round 5", client("Alice").bossBars.single().text)
            next.close()
            assertFalse(second.isActive)
            assertTrue(replacement.isVisible(alice))
            advanceTo(200)
        }
        assertEquals(emptyList(), trace.operations.filter { it.kind == HudOperation.Kind.COUNTDOWN_PULSE })
        assertEquals(HudWork(), trace.work(6L..200))
    }

    @Test
    fun `a covered run keeps its clock and player edits through reload then ends without disturbing its replacement`() {
        val trace = scenario("1.20.4") {
            val alice = join("Alice")
            val manager = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Arena"))
            val duration = TitleManagerDuration.ticks(80)
            val timer = manager.countdowns.serverWide("race", duration)
            timer.start()
            val original = manager.bossBars.broadcast("race", BossBarOptions("Round {seconds}"), timer)
            val cover = manager.bossBars.show(alice, "race", BossBarOptions("Solo"))
            advanceTo(10)
            reload(mapOf("advanced.yml" to "usingConfig: false"))
            advanceTo(20)
            cover.close()
            assertEquals("Round 3", client("Alice").bossBars.single().text)
            assertEquals(0.75f, client("Alice").bossBars.single().progress)
            timer.pause()
            timer.subtract(TitleManagerDuration.ticks(4))
            assertEquals(56f / 76f, client("Alice").bossBars.single().progress)
            original.setText("Final")
            original.setProgress(25.0)
            timer.resume()
            advanceTo(45)
            assertEquals("Final", client("Alice").bossBars.single().text)
            assertEquals(0.25f, client("Alice").bossBars.single().progress)
            val current = manager.bossBars.broadcast("race", BossBarOptions("Ready"))
            original.close()
            advanceTo(80)
            assertTrue(current.isVisible(alice))
            assertEquals("Ready", client("Alice").bossBars.single().text)
        }
        assertEquals(HudWork(), trace.work(46L..80))
    }

    @Test
    fun `hiding one activation restores the persistent bar while limits and player preferences still apply`() {
        val files = mapOf(
            "advanced.yml" to "usingConfig: true",
            "welcome-title.yml" to "enabled: false",
            "welcome-actionbar.yml" to "enabled: false",
            "player-list.yml" to "enabled: false",
            "scoreboard.yml" to "enabled: false",
            "boss-bars.yml" to "enabled: true\nmaxVisibleBars: 1\nbars: {info: {text: Welcome}, offer: {type: controlled, order: -1, text: Sale}}",
        )
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice", returning = true).apply { isOp = true }
                val bob = join("Bob", returning = true)
                val bars = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Shop")).bossBars
                val sale = bars.broadcast("offer")
                assertTrue(sale.isVisible(alice))
                sale.hide(alice)
                assertEquals("Welcome", client("Alice").bossBars.single().text)
                assertTrue(sale.isVisible(bob))
                val next = bars.broadcast("offer")
                sale.close()
                assertTrue(next.isVisible(alice))
                command("tm bb toggle", alice)
                assertEquals(emptyList(), client("Alice").bossBars)
                val warning = bars.show(alice, "alert", bossBar("Stop", mandatory = true))
                assertEquals("Stop", client("Alice").bossBars.single().text)
                assertEquals("Sale", client("Bob").bossBars.single().text)
                warning.close()
                command("tm bb toggle", alice)
                assertTrue(next.isVisible(alice))
            }
        }
    }

    @Test
    fun `a hidden broadcast sleeps until a viewer joins and releases seconds updates when its last viewer leaves`() {
        val trace = scenario("1.20.4") {
            val manager = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Arena"))
            val timer = manager.countdowns.serverWide("race", TitleManagerDuration.ticks(100))
            timer.start()
            val bar = manager.bossBars.broadcast("race", bossBar("Round {seconds}"), timer)
            advanceTo(30)
            join("Alice")
            assertEquals("Round 4", client("Alice").bossBars.single().text)
            assertEquals(0.7f, client("Alice").bossBars.single().progress)
            val bob = join("Bob")
            disconnect("Alice")
            advanceTo(40)
            assertTrue(bar.isVisible(bob))
            assertEquals("Round 3", client("Bob").bossBars.single().text)
            disconnect("Bob")
            advanceTo(100)
            assertFalse(bar.isActive)
        }
        assertEquals(listOf(40L, 100L), trace.operations.filter { it.kind == HudOperation.Kind.COUNTDOWN_PULSE }.map { it.tick })
    }

    @Test
    fun `a personal clock cannot drive another owner or audience and stale requests never touch the replacement`() {
        scenario("1.20.4") {
            val alice = join("Alice")
            val bob = join("Bob")
            val owner = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Arena"))
            val other = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Shop"))
            val timer = owner.countdowns.personal(alice, "gate", TitleManagerDuration.seconds(5), DisconnectPolicy.CONTINUE)
            val label = bossBar("Gate {seconds}")
            timer.start()
            val active = owner.bossBars.show(alice, "gate", label, timer)
            assertFailsWith<IllegalArgumentException> { other.bossBars.show(alice, "gate", label, timer) }
            assertFailsWith<IllegalArgumentException> { owner.bossBars.show(bob, "gate", label, timer) }
            assertFailsWith<IllegalArgumentException> { owner.bossBars.broadcast(listOf(alice), "gate", label, timer) }
            timing(lagMillis = 2950)
            advanceTo(1)
            assertEquals("Gate 2", client("Alice").bossBars.single().text)
            assertEquals(0.4f, client("Alice").bossBars.single().progress)
            assertEquals(3, packets("Alice").size)
            assertEquals(emptyList(), packets("Bob"))
            disconnect("Alice")
            val returned = join("Alice")
            assertFailsWith<IllegalArgumentException> { active.hide(alice) }
            assertFailsWith<IllegalStateException> { api.bossBars.show(alice, BossBarDisplay("Old")) }
            assertTrue(active.isVisible(returned))
            timer.cancel()
            assertFalse(active.isActive)
            assertEquals(emptyList(), client("Alice").bossBars)
        }
    }

    @Test
    fun `the calling thread cannot mutate a hidden activation outside the server`() {
        scenario("1.20.4") {
            val bars = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Arena")).bossBars
            val waiting = bars.broadcast("race", bossBar("Soon"))
            val failure = CompletableFuture.supplyAsync { runCatching { waiting.setText("Unsafe") }.exceptionOrNull() }.join()
            assertTrue(failure is IllegalStateException)
            join("Alice")
            assertEquals("Soon", client("Alice").bossBars.single().text)
        }
    }
}
