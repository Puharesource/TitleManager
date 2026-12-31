package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.hud.ActionbarPacket
import dev.tarkan.titlemanager.hud.Packet
import dev.tarkan.titlemanager.time.Timing
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.junit.jupiter.api.io.TempDir
import org.mockbukkit.mockbukkit.MockBukkit
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class ActionbarDeliveryTest {
    @Test
    fun `installed timed playback skips a suspended stall and keeps the original tick deadline`(@TempDir folder: File) {
        folder.configureBackground(
            """
            enabled: true
            text: Hello
            messages:
              reward: {text: '${'$'}{reward}', duration: 25t, animationMode: hold}
            """,
        )
        folder.resolve("animations").mkdir()
        folder.resolve("animations/reward.txt").writeText("[0;20;0]Hello\n[0;20;0]Skip\n[0;20;0]&a&lHello")
        for ((version, adapter, _, hello, styled) in references) {
            val trace = scenario(version, folder, adapter = adapter.takeIf { it == "nms-v1_20_R3" }) {
                val alice = join("Alice")
                val bars = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Quest")).actionbars
                bars.show(alice, "reward")
                advanceTo(1)
                val suspended = bars.suspendFor(alice)
                timing(lagMillis = 3200)
                advanceTo(2)
                timing(lagMillis = 0)
                assertEquals(null, client("Alice").actionbar)
                suspended.close()
                assertEquals("§a§lHello", client("Alice").actionbar)
                advanceTo(25)
                assertEquals("§a§lHello", client("Alice").actionbar)
                advanceTo(26)
                assertEquals("Hello", client("Alice").actionbar)
            }
            val frames = listOf(packet(1, hello), packet(2, styled), packet(22, styled), packet(26, hello))
            trace.assertMatches(Trace(version, adapter, frames, 26, tickDurations = mapOf(1L to 3250L, 2L to 50L)))
            assertEquals(HudWork(scheduled = 23, packets = 1, bytes = styled.length / 2L), trace.work(3L..25, "Alice", Display.ACTIONBAR))
        }
    }

    @Test
    fun `installed disable restores only the background when its own named message was suspended`(@TempDir folder: File) {
        folder.configureBackground("enabled: true\ntext: Lobby\nmessages: {reward: {text: Bonus, persistent: true}}")
        scenario("1.20.4", folder) {
            val alice = join("Alice")
            val guide = MockBukkit.createMockPlugin("Guide")
            val bars = TitleManagerServices.requireFor(guide).actionbars
            val suspended = bars.suspendFor(alice)
            val message = bars.show(alice, "reward")
            advanceTo(10)
            assertEquals(emptyList(), packets("Alice"))
            alice.server.pluginManager.disablePlugin(guide)
            suspended.close()
            assertTrue(message.isClosed)
            assertEquals("Lobby", client("Alice").actionbar)
            assertEquals(listOf(10L), packets("Alice").map { it.tick })
            assertFailsWith<IllegalStateException> { bars.show(alice, "reward") }
        }
    }

    @Test
    fun `installed suspension cannot renew a native foreground when returning control`(@TempDir folder: File) {
        folder.configureBackground("enabled: true\ntext: '&a&lHello'")
        for ((version, adapter, _, hello, styled) in references) {
            val trace = scenario(version, folder, adapter = adapter.takeIf { it == "nms-v1_20_R3" }) {
                val alice = join("Alice")
                val guide = MockBukkit.createMockPlugin("Guide")
                val bars = TitleManagerServices.requireFor(guide).actionbars
                bars.send(alice, "Hello")
                advanceTo(1)
                val suspended = bars.suspendFor(alice)
                advanceTo(31)
                suspended.close()
                advanceTo(60)
                assertEquals("Hello", client("Alice").actionbar)
                advanceTo(61)
                assertEquals("§a§lHello", client("Alice").actionbar)
            }
            trace.assertMatches(Trace(version, adapter, listOf(packet(1, hello), packet(31, hello), packet(61, styled))))
        }
    }

    @Test
    fun `installed owners replace immediately and restore the current background on disable`(@TempDir folder: File) {
        folder.configureBackground("enabled: true\ntext: Lobby\nworlds: {arena: {text: Arena}}")
        scenario("1.20.4", folder) {
            val alice = join("Alice")
            val quest = MockBukkit.createMockPlugin("Quest")
            val combat = MockBukkit.createMockPlugin("Combat")
            val first = TitleManagerServices.requireFor(quest).actionbars
            val second = TitleManagerServices.requireFor(combat).actionbars
            val old = first.send(alice, "Quest", TitleManagerDuration.ticks(5))
            advanceTo(1)
            assertEquals("Quest", client("Alice").actionbar)
            val warning = second.showPersistent(alice, "Combat")
            advanceTo(2)
            assertTrue(old.isClosed)
            old.text = "Too late"
            old.close()
            alice.server.pluginManager.disablePlugin(quest)
            changeWorld("Alice", "arena")
            advanceTo(6)
            assertEquals("Combat", client("Alice").actionbar)
            warning.text = "Danger"
            advanceTo(7)
            assertEquals("Danger", client("Alice").actionbar)
            alice.server.pluginManager.disablePlugin(combat)
            advanceTo(8)
            assertTrue(warning.isClosed)
            assertEquals("Arena", client("Alice").actionbar)
            assertEquals(listOf(1L, 2L, 6L, 7L), packets("Alice").map { it.tick })
        }
    }

    @Test
    fun `Countdown fallbacks use the display format and send only changed frames before keepalive`(@TempDir folder: File) {
        folder.configureBackground(
            """
            enabled: true
            textFormat: minimessage
            text: "%{countdown:event}"
        """,
        )
        folder.resolve("countdowns.yml").writeText(
            """
            countdowns:
              event:
                duration: 1t
                inactiveText: Hello
                completedText: "<green><bold>Hello</bold></green>"
            """.trimIndent(),
        )
        for ((version, adapter, _, hello, styled) in references) {
            val trace = scenario(version, folder, adapter = adapter.takeIf { it == "nms-v1_20_R3" }) {
                join("Alice", returning = true)
                advanceTo(5)
                checkNotNull(countdowns.global("event")).start()
                advanceTo(15)
                assertEquals("§a§lHello", client("Alice").actionbar)
            }
            trace.assertMatches(Trace(version, adapter, listOf(packet(1, hello), packet(6, styled)), 15))
        }
    }

    @Test
    fun `a foreground keeps its live values through reload until the destination Welcome is due`(@TempDir folder: File) {
        folder.configureBackground("enabled: true\ntext: Lobby\nworlds: {arena: {text: Arena}}")
        folder.resolve("welcome-actionbar.yml").writeText(
            """
            enabled: false
            worlds:
              arena: {enabled: true, title: Welcome, delayMilliseconds: 500, duration: 5t}
            """.trimIndent(),
        )
        fun balance(value: Double) = IntegrationResponses(balances = mapOf("Alice" to value))
        scenario("1.20.4", folder, integrations = balance(10.0)) {
            val alice = join("Alice", returning = true)
            api.actionbars.showPersistent(alice, "Balance %{balance|fixed:0}")
            advanceTo(1)
            assertEquals("Balance 10", client("Alice").actionbar)
            changeWorld("Alice", "arena")
            advanceTo(4)
            command("tm reload")
            integrations(balance(20.0))
            advanceTo(11)
            assertEquals("Balance 20", client("Alice").actionbar)
            advanceTo(12)
            assertEquals("Welcome", client("Alice").actionbar)
            advanceTo(17)
            assertEquals("Arena", client("Alice").actionbar)
            assertEquals(listOf(1L, 5L, 12L, 17L), packets("Alice").map { it.tick })
        }
    }

    @Test
    fun `reload during elapsed display and fade preserves the last packet deadline`(@TempDir folder: File) {
        folder.configureBackground("enabled: false")
        for ((version, adapter, _, hello, styled) in references) {
            val trace = scenario(version, folder, adapter = adapter.takeIf { it == "nms-v1_20_R3" }) {
                timing(tps = 10)
                join("Alice")
                command("tm amsg -duration=2s -expiration=fade Alice Hello")
                advanceTo(6)
                command("tm reload")
                advanceTo(36)
                assertEquals(0.5, client("Alice").actionbarOpacity)
                reload(ScenarioFiles(folder).read() + ("actionbar.yml" to "enabled: true\ntext: '&a&lHello'"))
                advanceTo(40)
                assertEquals("Hello", client("Alice").actionbar)
                advanceTo(41)
                assertEquals("§a§lHello", client("Alice").actionbar)
            }
            trace.assertMatches(
                Trace(
                    version,
                    adapter,
                    listOf(
                        packet(1, hello),
                        packet(11, hello),
                        packet(41, styled),
                    ),
                    41,
                    tickDurations = mapOf(0L to 100L),
                ),
            )
        }
    }

    @Test
    fun `disconnect after reload discards delayed Welcomes handles and suspension before the same UUID rejoins`(@TempDir folder: File) {
        folder.configureBackground("enabled: true\ntext: Lobby\nworlds: {arena: {text: Arena}}")
        folder.resolve("welcome-actionbar.yml").writeText(
            """
            title: Returning
            delayMilliseconds: 500
            duration: 5t
            worlds:
              arena: {title: Old, delayMilliseconds: 250, duration: 5t}
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            val guide = MockBukkit.createMockPlugin("Guide")
            val alice = join("Alice", returning = true, world = "arena")
            val stale = TitleManagerServices.requireFor(guide).actionbars.suspendFor(alice)
            val old = api.actionbars.showPersistent(alice, "First")
            advanceTo(1)
            command("tm reload")
            disconnect("Alice")
            val again = join("Alice")
            assertEquals(alice.uniqueId, again.uniqueId)
            advanceTo(2)
            assertEquals("Lobby", client("Alice").actionbar)
            api.actionbars.showPersistent(again, "Current")
            advanceTo(3)
            stale.close()
            old.text = "Late"
            old.close()
            again.server.pluginManager.disablePlugin(guide)
            advanceTo(11)
            assertEquals("Current", client("Alice").actionbar)
            advanceTo(12)
            assertEquals("Returning", client("Alice").actionbar)
            advanceTo(17)
            assertEquals("Lobby", client("Alice").actionbar)
            assertEquals(listOf(2L, 3L, 12L, 17L), packets("Alice").map { it.tick })
        }
    }

    @Test
    fun `a rejected reload keeps the timed message and its hidden destination background`(@TempDir folder: File) {
        folder.configureBackground(
            """
            enabled: true
            text: Lobby
            worlds:
              arena: {text: Arena}
        """,
        )
        scenario("1.20.4", folder) {
            timing(tps = 10)
            val alice = join("Alice")
            api.actionbars.send(alice, "Reward", 2.seconds)
            advanceTo(4)
            changeWorld("Alice", "arena")
            val files = ScenarioFiles(folder).read()
            val failure = assertFailsWith<ConfigurationException> {
                reload(files + ("actionbar.yml" to "enabled: true\ntext: '%{balance}'"))
            }
            assertContains(failure.message.orEmpty(), "actionbar.yml")
            assertContains(failure.message.orEmpty(), "Vault")
            val animation = assertFailsWith<ConfigurationException> {
                reload(files + ("actionbar.yml" to "enabled: true\ntext: '\${gradient:[missing]Alert}'"))
            }
            assertContains(animation.message.orEmpty(), "actionbar.yml")
            advanceTo(11)
            assertEquals("Reward", client("Alice").actionbar)
            assertEquals(listOf(1L, 11L), packets("Alice").map { it.tick })
            advanceTo(21)
            assertEquals("Arena", client("Alice").actionbar)
            command("tm a msg -persistent Alice Replacement")
            advanceTo(22)
            assertEquals("Replacement", client("Alice").actionbar)
        }
    }

    @Test
    fun `reload keeps owner suspensions and existing API references on the same connection`(@TempDir folder: File) {
        folder.configureBackground("enabled: true\ntext: Lobby")
        scenario("1.20.4", folder) {
            val alice = join("Alice")
            val original = api
            val guide = MockBukkit.createMockPlugin("Guide")
            val shop = MockBukkit.createMockPlugin("Shop")
            val stale = TitleManagerServices.requireFor(guide).actionbars.suspendFor(alice)
            val second = TitleManagerServices.requireFor(shop).actionbars.suspendFor(alice)
            val old = original.actionbars.showPersistent(alice, "First")
            advanceTo(4)
            reload(ScenarioFiles(folder).read() + ("actionbar.yml" to "enabled: true\ntext: New"))
            alice.server.pluginManager.disablePlugin(guide)
            old.text = "Edit"
            val current = original.actionbars.showPersistent(alice, "Replacement")
            advanceTo(40)
            assertEquals(emptyList(), packets("Alice"))
            second.close()
            assertEquals("Replacement", client("Alice").actionbar)
            stale.close()
            old.close()
            command("tm reload")
            advanceTo(60)
            assertEquals("Replacement", client("Alice").actionbar)
            current.text = "Updated"
            assertEquals("Updated", client("Alice").actionbar)
            current.close()
            assertEquals("New", client("Alice").actionbar)
            assertEquals(listOf(40L, 60L, 60L, 60L), packets("Alice").map { it.tick })
        }
    }

    @Test
    fun `a split Welcome keeps its tick delay through a slow reload and then expires by elapsed time`(@TempDir folder: File) {
        folder.configureBackground("enabled: true\ntext: Lobby")
        folder.resolve("welcome-actionbar.yml").writeText("title: Hello\ndelay: 20t\nduration: 1s")
        scenario("1.20.4", folder) {
            timing(tps = 10)
            val files = ScenarioFiles(folder).read()
            join("Alice", returning = true)
            advanceTo(5)
            reload(files + ("welcome-actionbar.yml" to "title: Later\ndelayMilliseconds: 10"))
            advanceTo(19)
            assertEquals("Lobby", client("Alice").actionbar)
            advanceTo(21)
            assertEquals("Hello", client("Alice").actionbar)
            advanceTo(31)
            assertEquals("Lobby", client("Alice").actionbar)
        }
    }

    @Test
    fun `reload applies the new background during delay and preserves both Welcome deadlines`(@TempDir folder: File) {
        folder.configureBackground("enabled: true\ntext: Lobby")
        folder.resolve("welcome-actionbar.yml").writeText("title: Hello\ndelayMilliseconds: 500\nduration: 10t")
        scenario("1.20.4", folder) {
            val files = ScenarioFiles(folder).read()
            join("Alice", returning = true)
            advanceTo(5)
            reload(
                files + mapOf(
                    "actionbar.yml" to "enabled: true\ntext: Plaza",
                    "welcome-actionbar.yml" to "title: Later\ndelayMilliseconds: 2000\nduration: 5s",
                ),
            )
            advanceTo(10)
            assertEquals("Plaza", client("Alice").actionbar)
            advanceTo(11)
            assertEquals("Hello", client("Alice").actionbar)
            advanceTo(15)
            reload(files)
            advanceTo(20)
            assertEquals("Hello", client("Alice").actionbar)
            advanceTo(21)
            assertEquals("Lobby", client("Alice").actionbar)
            assertEquals(listOf(1L, 6L, 11L, 21L), packets("Alice").map { it.tick })
        }
    }

    @Test
    fun `API release immediately after a text edit sends only the replacement once`() {
        val trace = scenario("1.20.4") {
            val alice = join("Alice")
            val suspension = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Guide")).actionbars.suspendFor(alice)
            val session = api.actionbars.showPersistent(alice, "First")
            advanceTo(10)
            session.text = "Hello"
            suspension.close()
            advanceTo(12)
        }
        trace.assertMatches(Trace("1.20.4", "bukkit-api", listOf(packet(10, apiHello)), 12))
    }

    @Test
    fun `API release and stale edits during fade preserve the last packet deadline`(@TempDir folder: File) {
        folder.configureBackground(
            """
            enabled: true
            text: Lobby
            messages:
              reward: {text: Hello, duration: 5t, expiration: fade}
        """,
        )
        scenario("1.20.4", folder) {
            val alice = join("Alice")
            val reward = api.actionbars.show(alice, "reward")
            advanceTo(1)
            val suspension = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Shop")).actionbars.suspendFor(alice)
            advanceTo(10)
            suspension.close()
            reward.text = "Late"
            advanceTo(60)
            assertEquals(listOf(1L), packets("Alice").map { it.tick })
            advanceTo(61)
            assertEquals("Lobby", client("Alice").actionbar)
        }
    }

    @Test
    fun `API suspension reports delayed Welcomes and respects independent preferences at release`(@TempDir folder: File) {
        folder.configureBackground("enabled: true\ntext: Lobby")
        folder.resolve("welcome-actionbar.yml").writeText(
            """
            title: Returning
            delayMilliseconds: 200
            duration: 10t
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            timing(tps = 10)
            val shop = MockBukkit.createMockPlugin("Shop")
            val shopService = TitleManagerServices.requireFor(shop)
            val alice = join("Alice", returning = true).apply { isOp = true }
            val bob = join("Bob", returning = true).apply { isOp = true }
            val first = shopService.actionbars.suspendFor(alice)
            val second = shopService.actionbars.suspendFor(bob)
            advanceTo(1)
            command("tm a toggle persistent", alice)
            command("tm a toggle welcome", bob)
            advanceTo(12)
            command("tm a active Alice", bob)
            val status = generateSequence { bob.nextMessage() }.last()
            assertContains(status, "suspended")
            assertContains(status, "Returning")
            assertContains(status, "1t")
            assertEquals(emptyList(), packets("Alice"))
            assertEquals(emptyList(), packets("Bob"))
            first.close()
            second.close()
            assertEquals("Returning", client("Alice").actionbar)
            assertEquals("Lobby", client("Bob").actionbar)
            advanceTo(13)
            assertEquals(null, client("Alice").actionbar)
        }
    }

    @Test
    fun `API suspended playback advances from the first due tick without hidden balance lookups`(@TempDir folder: File) {
        folder.configureBackground("enabled: false")
        folder.resolve("animations").mkdir()
        folder.resolve("animations/balance.txt").writeText("[0;20;0]A %{balance|fixed:0}\n[0;20;0]B %{balance|fixed:0}")
        fun balance(value: Double) = IntegrationResponses(balances = mapOf("Alice" to value))
        scenario("1.20.4", folder, integrations = balance(10.0)) {
            val alice = join("Alice")
            val suspension = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Shop")).actionbars.suspendFor(alice)
            api.actionbars.showPersistent(alice, "${'$'}{balance}")
            advanceTo(100)
            assertEquals(0, balanceRequests)
            integrations(balance(20.0))
            suspension.close()
            assertEquals("A 20", client("Alice").actionbar)
            assertEquals(1, balanceRequests)
            advanceTo(101)
            assertEquals("B 20", client("Alice").actionbar)
        }
    }

    @Test
    fun `API owner disable releases its requests only and leaves other players independent`() {
        scenario("1.20.4") {
            val alice = join("Alice")
            val bob = join("Bob")
            val shop = MockBukkit.createMockPlugin("Shop")
            val shopService = TitleManagerServices.requireFor(shop)
            val guide = MockBukkit.createMockPlugin("Guide")
            val guideService = TitleManagerServices.requireFor(guide)
            val stale = shopService.actionbars.suspendFor(alice)
            shopService.actionbars.suspendFor(alice)
            val first = guideService.actionbars.suspendFor(alice)
            val second = guideService.actionbars.suspendFor(alice)
            val old = api.actionbars.showPersistent(alice, "First")
            api.actionbars.send(bob, "Independent")
            advanceTo(1)
            assertEquals("Independent", client("Bob").actionbar)
            old.close()
            val current = api.actionbars.showPersistent(alice, "Replacement")
            advanceTo(2)
            alice.server.pluginManager.disablePlugin(shop)
            first.close()
            first.close()
            old.text = "Stale"
            old.close()
            current.text = "Updated"
            advanceTo(40)
            assertEquals(emptyList(), packets("Alice"))
            second.close()
            stale.close()
            assertEquals("Updated", client("Alice").actionbar)
            assertEquals(listOf(40L), packets("Alice").map { it.tick })
        }
    }

    @Test
    fun `API suspension silences all packets including clears and drops a five second notification`(@TempDir folder: File) {
        folder.configureBackground(
            """
            enabled: true
            text: "&a&lHello"
        """,
        )
        for ((version, adapter, _, _, styled) in references) {
            val trace = scenario(version, folder, adapter = adapter.takeIf { it == "nms-v1_20_R3" }) {
                val alice = join("Alice")
                val first = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Shop")).actionbars.suspendFor(alice)
                val second = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Guide")).actionbars.suspendFor(alice)
                advanceTo(1)
                api.actionbars.send(alice, "Hello", 5.seconds)
                advanceTo(60)
                first.close()
                first.close()
                advanceTo(201)
                assertEquals(emptyList(), packets("Alice"))
                second.close()
                assertEquals("§a§lHello", client("Alice").actionbar)
            }
            trace.assertMatches(Trace(version, adapter, listOf(packet(201, styled))))
        }
    }

    @Test
    fun `API named sessions use their definition and ignore edits once replaced`(@TempDir folder: File) {
        folder.configureBackground(
            """
            enabled: false
            messages:
              reward: {text: 'For %{name}', duration: 5t}
              notice: {text: Ready}
        """,
        )
        scenario("1.20.4", folder) {
            val alice = join("Alice")
            val reward = api.actionbars.show(alice, "reward")
            assertEquals("For %{name}", reward.text)
            advanceTo(1)
            assertEquals("For Alice", client("Alice").actionbar)
            assertFailsWith<IllegalArgumentException> { api.actionbars.show(alice, "missing") }
            reward.text = "Thanks"
            advanceTo(5)
            assertEquals("Thanks", client("Alice").actionbar)
            advanceTo(6)
            assertEquals(null, client("Alice").actionbar)

            val notice = api.actionbars.show(alice, "notice")
            advanceTo(7)
            notice.text = "Changed"
            advanceTo(8)
            assertEquals("Changed", client("Alice").actionbar)
            command("tm a msg -persistent Alice Replacement")
            notice.text = "Stale"
            notice.close()
            advanceTo(80)
            assertEquals("Replacement", client("Alice").actionbar)
        }
    }

    @Test
    fun `API text edits preserve the chosen deadline during lag`() {
        scenario("1.20.4") {
            timing(tps = 10)
            val alice = join("Alice")
            val elapsed = api.actionbars.send(alice, "First", 1.seconds)
            val ticks = api.actionbars.send(join("Bob"), "First", TitleManagerDuration.ticks(20))
            advanceTo(5)
            elapsed.text = "Updated"
            ticks.text = "Updated"
            assertFailsWith<IllegalArgumentException> { api.actionbars.send(alice, "Invalid", TitleManagerDuration.ticks(0)) }
            advanceTo(10)
            assertEquals("Updated", client("Alice").actionbar)
            advanceTo(11)
            assertEquals(null, client("Alice").actionbar)
            assertEquals("Updated", client("Bob").actionbar)
            elapsed.text = "Expired"
            advanceTo(21)
            assertEquals(null, client("Alice").actionbar)
            assertEquals(null, client("Bob").actionbar)
        }
    }

    @Test
    fun `named Actionbars respect world targeting and can switch between timed and persistent`(@TempDir folder: File) {
        folder.configureBackground(
            """
            messages:
              reward: {text: 'Thanks %{name}', duration: 1t, expiration: fade}
              maintenance: {text: Closed, persistent: true}
        """,
        )
        scenario("1.20.4", folder) {
            join("Alice", world = "arena")
            join("Bob")
            command("tm actionbar broadcast -world=arena -persistent -message=reward")
            advanceTo(65)
            assertEquals("Thanks Alice", client("Alice").actionbar)
            assertEquals(emptyList(), packets("Bob"))
            command("tm a show -duration=2t Alice maintenance")
            advanceTo(66)
            assertEquals("Closed", client("Alice").actionbar)
            advanceTo(68)
            assertEquals(null, client("Alice").actionbar)
            command("tm a msg -message=reward -expiration=clear Bob")
            advanceTo(69)
            assertEquals("Thanks Bob", client("Bob").actionbar)
            advanceTo(70)
            assertEquals(null, client("Bob").actionbar)
        }
    }

    @Test
    fun `named Actionbar inspection reports available ids and remaining time without changing delivery`(@TempDir folder: File) {
        folder.configureBackground(
            """
            enabled: true
            text: Default
            messages:
              reward: {text: 'Thanks %{name}', duration: 10t}
              maintenance: {text: Closed, persistent: true}
        """,
        )
        scenario("1.20.4", folder) {
            timing(tps = 10)
            val alice = join("Alice").apply { isOp = true }
            fun inspect(request: String, vararg details: String) {
                command("tm a $request", alice)
                val response = checkNotNull(alice.nextMessage())
                details.forEach { assertContains(response, it) }
            }
            advanceTo(1)
            inspect("list", "reward", "maintenance")
            command("tm a show Alice reward")
            advanceTo(5)
            inspect("active Alice", "reward", "Thanks Alice", "7t", "hidden")
            command("tm a msg -duration=2s Alice Ready")
            advanceTo(10)
            inspect("active Alice", "Ready", "1600ms")
            command("tm a show Alice maintenance")
            advanceTo(11)
            inspect("active Alice", "maintenance", "persistent")
            command("tm a clear Alice")
            advanceTo(12)
            inspect("active Alice", "none", "visible")
        }
    }

    @Test
    fun `named Actionbar clears restore each player's current background preference`(@TempDir folder: File) {
        folder.configureBackground(
            """
            enabled: true
            text: "Ready %{name}"
            messages:
              maintenance:
                text: Maintenance
                persistent: true
        """,
        )
        scenario("1.20.4", folder) {
            join("Alice")
            val bob = join("Bob").apply { isOp = true }
            advanceTo(1)
            command("tm a toggle persistent", bob)
            command("tm a broadcast -message=maintenance")
            advanceTo(3)
            assertEquals("Maintenance", client("Alice").actionbar)
            assertEquals("Maintenance", client("Bob").actionbar)
            command("tm a clear Alice")
            advanceTo(4)
            assertEquals("Ready Alice", client("Alice").actionbar)
            assertEquals("Maintenance", client("Bob").actionbar)
            command("tm a clearall")
            advanceTo(6)
            assertEquals("Ready Alice", client("Alice").actionbar)
            assertEquals(null, client("Bob").actionbar)
            assertEquals(listOf(1L, 2L, 3L), packets("Alice").map { it.tick })
        }
    }

    @Test
    fun `named Actionbar mistakes leave the current foreground intact and flags after text stay literal`(@TempDir folder: File) {
        folder.configureBackground("messages: {reward: {text: Hi, duration: 1s}}")
        scenario("1.20.4", folder) {
            val alice = join("Alice").apply { isOp = true }
            command("tm amsg -persistent Alice -message=reward -duration=invalid")
            advanceTo(1)
            for ((args, expected) in mapOf(
                "show Alice missing" to "missing",
                "bc -message" to "-message",
                "bc -message=" to "-message",
                "msg -message=reward Alice extra" to "-message",
                "bc -message=reward -persistent -duration=20t" to "-persistent",
                "bc -message=reward -expiration=gone" to "-expiration",
                "bc -message=reward -duration=bad -duration=1s" to "-duration",
            )) {
                command("tm actionbar $args", alice)
                assertContains(checkNotNull(alice.nextMessage()), expected)
            }
            advanceTo(25)
            assertEquals("-message=reward -duration=invalid", client("Alice").actionbar)
            assertEquals(listOf(1L, 21L), packets("Alice").map { it.tick })
            command("tm title msg Alice -message=reward")
            advanceTo(27)
            assertEquals("-message=reward", client("Alice").title)
        }
    }

    @Test
    fun `named Actionbar broadcast overrides apply once and show uses the original lifetime`(@TempDir folder: File) {
        folder.configureBackground(
            """
            enabled: false
            messages:
              reward:
                text: Hello
                duration: 5t
                expiration: clear
        """,
        )
        for ((version, adapter, _, hello, _, clear) in references) {
            val trace = scenario(version, folder, adapter = adapter.takeIf { it == "nms-v1_20_R3" }) {
                join("Alice")
                command("tm abc -message=reward -duration=2s -animationMode=hold")
                advanceTo(40)
                assertEquals("Hello", client("Alice").actionbar)
                advanceTo(41)
                assertEquals(null, client("Alice").actionbar)
                command("tm actionbar show Alice reward")
                advanceTo(46)
                assertEquals("Hello", client("Alice").actionbar)
                advanceTo(47)
                assertEquals(null, client("Alice").actionbar)
            }
            trace.assertMatches(
                Trace(
                    version,
                    adapter,
                    listOf(
                        packet(1, hello),
                        packet(21, hello),
                        packet(41, clear),
                        packet(42, hello),
                        packet(47, clear),
                    ),
                ),
            )
        }
    }

    @Test
    fun `Spigot diagnostics identify the actionbar fallback after delivery`() {
        scenario("1.17.1") {
            val alice = join("Alice").apply { isOp = true }
            api.actionbars.send(alice, "Hello")
            advanceTo(2)
            assertEquals("Hello", client("Alice").actionbar)
            command("tm diagnostics", alice)
            advanceTo(4)
            val diagnostics = generateSequence { alice.nextMessage() }.joinToString()
            assertContains(diagnostics, "actionbar=available (Spigot ChatMessageType API)")
        }
    }

    // Independent CraftPlayer.sendActionBar(String) captures, see REFERENCES.md.
    private val apiHello = "4a0a09000565787472610800000001000548656c6c6f08000474657874000000"
    private val apiReset = "4a0a09000565787472610a000000010100066974616c69630001000a756e6465726c696e656400" +
        "010004626f6c640001000a6f6266757363617465640001000d737472696b657468726f756768000800047465787400000008000474657874000000"

    private fun packet(tick: Long, hex: String) = Packet(tick, "Alice", hex.take(2).toInt(16), hex.drop(2).hexToByteArray())

    @Test
    fun `Paper string conversion skips empty messages but sends an empty component for a formatting reset`() {
        assertEquals("git-Paper-499", System.getProperty("hud.build.1.20.4"))
        val trace = serverScenario("1.20.4") {
            val alice = join("Alice")
            alice.sendActionBar("Hello")
            alice.sendActionBar("")
            alice.sendActionBar("§r")
        }
        trace.assertMatches(Trace("1.20.4", "server", listOf(packet(0, apiHello), packet(0, apiReset))))
    }

    @Test
    fun `closing the current actionbar session immediately clears the player's screen`() {
        val trace = scenario("1.20.4") {
            val session = api.actionbars.send(join("Alice"), "Hello")
            advanceTo(1)
            assertEquals("Hello", client("Alice").actionbar)
            session.close()
        }
        trace.assertMatches(Trace("1.20.4", "bukkit-api", listOf(packet(1, apiHello), packet(1, apiReset))))
        assertEquals(null, trace.client("Alice").actionbar)
    }

    private val references = listOf(
        Reference(
            "1.8.8",
            "legacy-direct-nms-v1_8_R3",
            "git-Spigot-e4d4710-e1ebe52",
            "02072248656c6c6f2202",
            "020d22c2a761c2a76c48656c6c6f2202",
            "0202222202",
        ),
        Reference(
            "1.20.4",
            "bukkit-api",
            "git-Paper-499",
            apiHello,
            "4a0a09000565787472610a000000010100066974616c69630001000a756e6465726c696e656400010004626f6c6401" +
                "080005636f6c6f720005677265656e01000a6f6266757363617465640001000d737472696b657468726f7567680008000474657874000548656c6c6f0008000474657874000000",
            apiReset,
        ),
        Reference(
            "1.20.4",
            "nms-v1_20_R3",
            "git-Paper-499",
            "4a08000548656c6c6f",
            "4a0a010004626f6c6401080005636f6c6f720005677265656e08000474657874000548656c6c6f00",
            "4a080000",
        ),
    )

    @Test
    fun `a formatted command replaces the message and closing a stale session leaves the replacement visible`() {
        for (reference in references) {
            val (version, adapter, build, hello, styled, clear) = reference
            assertEquals(build, System.getProperty("hud.build.$version"))
            val trace = scenario(version, adapter = adapter.takeIf { it == "nms-v1_20_R3" }) {
                val alice = join("Alice")
                join("Bob")
                val first = api.actionbars.send(alice, "Hello")
                advanceTo(1)
                command("/tm actionbar msg Alice &a&lHello")
                advanceTo(2)
                first.close()
                assertEquals("§a§lHello", client("Alice").actionbar)
                val latest = api.actionbars.send(alice, "Hello")
                advanceTo(3)
                latest.close()
                assertEquals(null, client("Alice").actionbar)
            }
            trace.assertMatches(Trace(version, adapter, listOf(packet(1, hello), packet(2, styled), packet(3, hello), packet(3, clear))))
        }
    }

    @Test
    fun `an actionbar refresh restarts its fade without interrupting the title`() {
        for (version in listOf("1.8.8", "1.20.4")) {
            scenario(version) {
                val alice = join("Alice")
                api.titles.show(alice, "Quest", "Active", Timing.createStatic(6000u))
                api.actionbars.send(alice, "Ready")
                advanceTo(51)
                assertEquals(0.5, client("Alice").actionbarOpacity)
                api.actionbars.send(alice, "Ready")
                advanceTo(52)
                val message = ActionbarPacket("Ready", if (version == "1.8.8") 2 else null)
                assertEquals(listOf(message, message), decoded("Alice").filterIsInstance<ActionbarPacket>())
                assertEquals(1.0, client("Alice").actionbarOpacity)
                advanceTo(111)
                assertEquals("Ready", client("Alice").actionbar)
                advanceTo(112)
                val display = client("Alice")
                assertEquals(null, display.actionbar)
                assertEquals("Quest", display.title)
                assertEquals("Active", display.subtitle)
                assertEquals(1.0, display.opacity)
            }
        }
    }

    @Test
    fun `persistent messages refresh once a second until cleared on legacy and Paper`() {
        for ((version, adapter, build, hello, _, reset) in references) {
            assertEquals(build, System.getProperty("hud.build.$version"))
            val trace = scenario(version, adapter = adapter.takeIf { it == "nms-v1_20_R3" }) {
                join("Alice")
                command("tm actionbar msg -persistent Alice Hello")
                advanceTo(96)
                assertEquals("Hello", client("Alice").actionbar)
                assertEquals(1.0, client("Alice").actionbarOpacity)
                command("tm a clear Alice")
                command("tm a clear Alice")
                advanceTo(161)
                assertEquals(null, client("Alice").actionbar)
            }
            val refreshes = listOf(1L, 21L, 41L, 61L, 81L).map { packet(it, hello) }
            trace.assertMatches(Trace(version, adapter, refreshes + packet(96, reset), 161))
        }
    }

    @Test
    fun `fade stops at the deadline and releases the message three seconds after the last packet`() {
        for (version in listOf("1.8.8", "1.20.4")) {
            scenario(version) {
                timing(tps = 10)
                val alice = join("Alice")
                command("tm actionbar bc -duration=4s -expiration=fade Hello")
                advanceTo(41)
                assertEquals("Hello", client("Alice").actionbar)
                assertEquals(1.0, client("Alice").actionbarOpacity)
                advanceTo(56)
                assertEquals(0.5, client("Alice").actionbarOpacity)
                advanceTo(61)
                assertEquals(null, client("Alice").actionbar)
                assertEquals(listOf(1L, 11L, 21L, 31L), packets("Alice").map { it.tick })
            }
        }
    }

    @Test
    fun `invalid lifetimes report the offending flag and leave the current message intact`() {
        scenario("1.20.4") {
            val alice = join("Alice").apply { isOp = true }
            command("tm abc -persistent Maintenance")
            advanceTo(1)
            for ((flags, expected) in mapOf(
                "-duration=20t -persistent" to "-persistent",
                "-persistent=false" to "-persistent",
                "-expiration=fade" to "-duration",
                "-persistent -expiration=clear" to "-expiration",
                "-duration=5s -expiration=" to "-expiration",
                "-duration=5s -expiration=unknown" to "-expiration",
                "-animationMode=hold" to "-duration",
                "-persistent -animationMode=invalid" to "-animationMode",
            )) {
                command("tm actionbar bc $flags Invalid", alice)
                assertContains(checkNotNull(alice.nextMessage()), expected)
            }
            advanceTo(65)
            assertEquals("Maintenance", client("Alice").actionbar)
            assertEquals(listOf(1L, 21L, 41L, 61L), packets("Alice").map { it.tick })
        }
    }

    @Test
    fun `a two second animation repeats throughout ten seconds but native sends end after one pass`(@TempDir folder: File) {
        folder.resolve("animations").mkdir()
        folder.resolve("animations/notice.txt").writeText("[0;20;0]Hello\n[0;20;0]&a&lHello")
        for ((version, adapter, _, hello, styled, clear) in references) {
            val trace = scenario(version, folder, adapter = adapter.takeIf { it == "nms-v1_20_R3" }) {
                val alice = join("Alice")
                command("tm amsg -duration=10s Alice \${notice}")
                advanceTo(41)
                assertEquals("Hello", client("Alice").actionbar)
                advanceTo(200)
                assertEquals("§a§lHello", client("Alice").actionbar)
                advanceTo(201)
                assertEquals(null, client("Alice").actionbar)
                api.actionbars.send(alice, "\${notice}")
                advanceTo(282)
                assertEquals(null, client("Alice").actionbar)
            }
            val loops = listOf(1L, 41L, 81L, 121L, 161L).flatMap {
                listOf(packet(it, hello), packet(it + 20, styled))
            }
            trace.assertMatches(
                Trace(
                    version,
                    adapter,
                    loops + listOf(
                        packet(201, clear),
                        packet(202, hello),
                        packet(222, styled),
                    ),
                    282,
                ),
            )
        }
    }

    @Test
    fun `a held final frame keeps its live values through ten seconds`(@TempDir folder: File) {
        folder.resolve("animations").mkdir()
        folder.resolve("animations/notice.txt").writeText("[0;20;0]Ready\n[0;20;0]Go %{ping}")
        scenario("1.20.4", folder) {
            join("Alice")
            command("tm abc -duration=10s -animationMode=hold \${notice}")
            advanceTo(41)
            assertEquals("Go 0", client("Alice").actionbar)
            updatePlayer("Alice", ping = 70)
            advanceTo(42)
            assertEquals("Go 70", client("Alice").actionbar)
            advanceTo(200)
            assertEquals("Go 70", client("Alice").actionbar)
            assertEquals(1.0, client("Alice").actionbarOpacity)
            advanceTo(201)
            assertEquals(null, client("Alice").actionbar)
        }
    }

    @Test
    fun `held messages suppress duplicate frames and clear without interrupting Titles`(@TempDir folder: File) {
        folder.resolve("animations").mkdir()
        folder.resolve("animations/ready.txt").writeText("[0;5;0]Ready\n[0;5;0]Ready\n[0;5;0]Go")
        for (version in listOf("1.8.8", "1.20.4")) {
            scenario(version, folder) {
                val alice = join("Alice")
                api.titles.show(alice, "Quest", "Active", Timing.createStatic(6000u))
                command("tm amsg -duration=5s -animationMode=hold Alice \${ready}")
                advanceTo(6)
                assertEquals("Ready", client("Alice").actionbar)
                advanceTo(100)
                assertEquals("Go", client("Alice").actionbar)
                assertEquals(1.0, client("Alice").actionbarOpacity)
                advanceTo(101)
                assertEquals(null, client("Alice").actionbar)
                assertEquals("Quest", client("Alice").title)
                assertEquals("Active", client("Alice").subtitle)
                val events = packets("Alice").zip(decoded("Alice")).filter { it.second is ActionbarPacket }
                assertEquals(listOf(1L, 11L, 31L, 51L, 71L, 91L, 101L), events.map { it.first.tick })
            }
        }
    }

    private fun File.configureBackground(yaml: String) {
        resolve("advanced.yml").writeText("usingConfig: true")
        resolve("welcome-title.yml").writeText("enabled: false\nfirstJoin: {enabled: false}\nworlds: {}")
        resolve("welcome-actionbar.yml").writeText("enabled: false\nfirstJoin: {enabled: false}\nworlds: {}")
        resolve("player-list.yml").writeText("enabled: false\nworlds: {}")
        resolve("scoreboard.yml").writeText("enabled: false\nworlds: {}")
        resolve("actionbar.yml").writeText(yaml.trimIndent())
    }

    @Test
    fun `a returning Welcome keeps its five seconds after the two second delay`(@TempDir folder: File) {
        folder.configureBackground(
            """
            enabled: true
            text: "&a&lHello"
        """,
        )
        folder.resolve("welcome-actionbar.yml").writeText(
            """
            title: Hello
            delayMilliseconds: 2000
            duration: 5s
            """.trimIndent(),
        )
        for ((version, adapter, _, hello, styled) in references) {
            val trace = scenario(version, folder, adapter = adapter.takeIf { it == "nms-v1_20_R3" }) {
                join("Alice", returning = true)
                advanceTo(40)
                assertEquals("§a§lHello", client("Alice").actionbar)
                advanceTo(41)
                assertEquals("Hello", client("Alice").actionbar)
                advanceTo(140)
                assertEquals("Hello", client("Alice").actionbar)
                assertEquals(1.0, client("Alice").actionbarOpacity)
                advanceTo(141)
                assertEquals("§a§lHello", client("Alice").actionbar)
            }
            val welcome = listOf(41L, 61L, 81L, 101L, 121L).map { packet(it, hello) }
            trace.assertMatches(Trace(version, adapter, listOf(packet(1, styled), packet(21, styled)) + welcome + packet(141, styled)))
        }
    }

    @Test
    fun `Welcome and background preferences are independent across reconnects`(@TempDir folder: File) {
        folder.configureBackground(
            """
            enabled: true
            text: "Ping %{ping}"
        """,
        )
        folder.resolve("welcome-actionbar.yml").writeText(
            """
            title: Returning
            delayMilliseconds: 200
            duration: 10t
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            fun reconnect() = join("Alice", returning = true).apply { isOp = true }
            val alice = reconnect()
            advanceTo(1)
            assertEquals("Ping 0", client("Alice").actionbar)
            command("tm actionbar toggle persistent", alice)
            advanceTo(2)
            assertEquals(null, client("Alice").actionbar)
            advanceTo(5)
            assertEquals("Returning", client("Alice").actionbar)
            disconnect("Alice")

            val again = reconnect()
            advanceTo(9)
            assertEquals(null, client("Alice").actionbar)
            advanceTo(10)
            assertEquals("Returning", client("Alice").actionbar)
            command("tm actionbar toggle persistent", again)
            updatePlayer("Alice", ping = 33)
            advanceTo(19)
            assertEquals("Returning", client("Alice").actionbar)
            advanceTo(20)
            assertEquals("Ping 33", client("Alice").actionbar)
            command("tm actionbar toggle", again)
            disconnect("Alice")

            val optedOut = reconnect()
            advanceTo(26)
            assertEquals("Ping 0", client("Alice").actionbar)
            command("tm actionbar toggle welcome", optedOut)
            disconnect("Alice")
            reconnect()
            advanceTo(32)
            assertEquals("Returning", client("Alice").actionbar)
        }
    }

    @Test
    fun `opting out of Welcomes cancels only the pending or visible greeting`(@TempDir folder: File) {
        folder.configureBackground("enabled: true\ntext: Lobby")
        folder.resolve("welcome-actionbar.yml").writeText(
            """
            title: Returning
            delayMilliseconds: 200
            duration: 5s
            worlds:
              arena: {title: Arena, delayMilliseconds: 0, duration: 100t}
            """.trimIndent(),
        )
        scenario("1.20.4", folder) {
            val alice = join("Alice", returning = true).apply { isOp = true }
            advanceTo(1)
            command("tm actionbar toggle", alice)
            advanceTo(6)
            assertEquals("Lobby", client("Alice").actionbar)
            command("tm actionbar toggle welcome", alice)
            changeWorld("Alice", "arena")
            advanceTo(7)
            assertEquals("Arena", client("Alice").actionbar)
            command("tm actionbar toggle welcome", alice)
            advanceTo(8)
            assertEquals("Lobby", client("Alice").actionbar)
            command("tm actionbar toggle", alice)
            command("tm amsg -persistent Alice Reward")
            advanceTo(9)
            command("tm actionbar toggle", alice)
            advanceTo(10)
            assertEquals("Reward", client("Alice").actionbar)
        }
    }

    @Test
    fun `a world can enable the inherited background on join and leaving clears it`(@TempDir folder: File) {
        folder.configureBackground(
            """
            enabled: false
            textFormat: minimessage
            text: <green><bold>Hello</bold></green>
            worlds:
              arena:
                enabled: true
        """,
        )
        for ((version, adapter, _, _, styled, clear) in references) {
            val trace = scenario(version, folder, adapter = adapter.takeIf { it == "nms-v1_20_R3" }) {
                join("Alice", world = "arena")
                join("Bob")
                advanceTo(64)
                assertEquals("§a§lHello", client("Alice").actionbar)
                assertEquals(null, client("Bob").actionbar)
                changeWorld("Alice", "world")
                advanceTo(65)
                assertEquals(null, client("Alice").actionbar)
            }
            val refreshes = listOf(1L, 21L, 41L, 61L).map { packet(it, styled) }
            trace.assertMatches(Trace(version, adapter, refreshes + packet(64, clear), 65))
        }
    }

    @Test
    fun `worlds inherit or override the live update interval and can opt out`(@TempDir folder: File) {
        folder.configureBackground(
            """
            enabled: true
            updateIntervalMilliseconds: 2000
            text: "&b%{name} %{ping}"
            worlds:
              arena:
                text: "&aArena %{ping}"
              fast:
                updateIntervalMilliseconds: 50
              quiet:
                enabled: false
        """,
        )
        scenario("1.20.4", folder) {
            join("Alice", world = "arena")
            join("Bob", world = "fast")
            join("Carol", world = "quiet")
            advanceTo(3)
            assertEquals("§aArena 0", client("Alice").actionbar)
            updatePlayer("Alice", ping = 70)
            updatePlayer("Bob", ping = 80)
            advanceTo(28)
            assertEquals("§aArena 0", client("Alice").actionbar)
            assertEquals("§bBob 80", client("Bob").actionbar)
            advanceTo(45)
            assertEquals("§aArena 70", client("Alice").actionbar)
            assertEquals(emptyList(), packets("Carol"))
        }
    }

    @Test
    fun `native messages remain available with the background disabled and world animations still play`(@TempDir folder: File) {
        folder.configureBackground(
            """
            enabled: false
            worlds:
              arena:
                enabled: true
                text: '${'$'}{arena}'
        """,
        )
        folder.resolve("animations").mkdirs()
        folder.resolve("animations/arena.txt").writeText("[0;5;0]&aReady\n[0;5;0]&bGo")
        scenario("1.20.4", folder) {
            val alice = join("Alice")
            join("Bob")
            advanceTo(1)
            assertEquals(emptyList(), packets("Alice"))
            api.actionbars.send(alice, "&aLegacy")
            advanceTo(2)
            assertEquals("§aLegacy", client("Alice").actionbar)
            command("tm amsg Alice &bCommand")
            changeWorld("Bob", "arena")
            advanceTo(4)
            assertEquals("§bCommand", client("Alice").actionbar)
            assertEquals("§aReady", client("Bob").actionbar)
            advanceTo(9)
            assertEquals("§bGo", client("Bob").actionbar)
            advanceTo(64)
            assertEquals(null, client("Alice").actionbar)
        }
    }

    @Test
    fun `a stalled tick skips past frames and fades from the last packet independently of tick expiry`(@TempDir folder: File) {
        folder.resolve("animations").mkdir()
        folder.resolve("animations/notice.txt").writeText("[0;20;0]First\n[0;20;0]Last")
        scenario("1.20.4", folder) {
            join("Alice")
            join("Bob")
            command("tm amsg -duration=3900ms -expiration=fade Alice \${notice}")
            command("tm amsg -duration=4t Bob \${notice}")
            advanceTo(1)
            timing(lagMillis = 3200)
            advanceTo(2)
            timing(lagMillis = 0)
            assertEquals("Last", client("Alice").actionbar)
            assertEquals("Last", client("Bob").actionbar)
            advanceTo(5)
            assertEquals(null, client("Bob").actionbar)
            advanceTo(52)
            assertEquals(0.5, client("Alice").actionbarOpacity)
            advanceTo(62)
            assertEquals(null, client("Alice").actionbar)
            assertEquals(listOf(1L, 2L), packets("Alice").map { it.tick })
            assertEquals(listOf(1L, 2L, 5L), packets("Bob").map { it.tick })
        }
    }

    @Test
    fun `persistent gradient animations change colour on their configured interval`(@TempDir folder: File) {
        folder.configureBackground("enabled: false\nupdateIntervalMilliseconds: 200")
        scenario("1.20.4", folder) {
            join("Alice")
            command("tm abc -persistent \${cycle:sunset}A \${gradient:[sunset]B} \${cgradient:[sunset]C}")
            advanceTo(5)
            val frames = decoded("Alice").filterIsInstance<ActionbarPacket>()
            assertEquals(listOf(1L, 5L), packets("Alice").map { it.tick })
            assertEquals(2, frames.distinct().size)
        }
    }

    @Test
    fun `a hidden destination background can inherit hold or override it to loop`(@TempDir folder: File) {
        folder.configureBackground(
            """
            enabled: false
            text: '${'$'}{zone}'
            animationMode: hold
            worlds:
              arena:
                enabled: true
              lobby:
                enabled: true
                animationMode: loop
        """,
        )
        folder.resolve("animations").mkdir()
        folder.resolve("animations/zone.txt").writeText("[0;20;0]First\n[0;20;0]Last")
        scenario("1.20.4", folder) {
            join("Alice")
            join("Bob")
            command("tm abc -duration=50t Reward")
            advanceTo(6)
            changeWorld("Alice", "arena")
            changeWorld("Bob", "lobby")
            advanceTo(51)
            assertEquals("Last", client("Alice").actionbar)
            assertEquals("First", client("Bob").actionbar)
            advanceTo(66)
            assertEquals("Last", client("Bob").actionbar)
        }
    }

    @Test
    fun `ten second packet and lookup budgets cover animated static and hidden Actionbars through cleanup`(@TempDir folder: File) {
        folder.configureBackground(
            """
            enabled: true
            updateIntervalMilliseconds: 250
            text: '%{balance|fixed:0}'
        """,
        )
        folder.resolve("animations").mkdir()
        folder.resolve("animations/pulse.txt").writeText("[0;5;0]Hello\n[0;5;0]&a&lHello")
        val values = IntegrationResponses(balances = mapOf("Alice" to 10.0))
        for ((version, adapter, build, hello, styled) in references) {
            assertEquals(build, System.getProperty("hud.build.$version"))
            val trace = scenario(version, folder, integrations = values, adapter = adapter.takeIf { it == "nms-v1_20_R3" }) {
                val alice = join("Alice")
                val pulse = api.actionbars.showPersistent(alice, "\${pulse}")
                advanceTo(200)
                assertEquals(40, packets("Alice").size)
                api.actionbars.showPersistent(alice, "Hello")
                advanceTo(201)
                pulse.text = "Late"
                pulse.close()
                advanceTo(400)
                assertEquals(50, packets("Alice").size)
                val guide = MockBukkit.createMockPlugin("Guide")
                TitleManagerServices.requireFor(guide).actionbars.suspendFor(alice)
                advanceTo(600)
                assertEquals(50, packets("Alice").size)
                assertEquals(0, balanceRequests)
                alice.server.pluginManager.disablePlugin(guide)
                assertEquals("Hello", client("Alice").actionbar)
                disconnect("Alice")
                advanceTo(800)
                assertEquals(0, balanceRequests)
            }
            val animated = (1L..200L step 10).flatMap { listOf(packet(it, hello), packet(it + 5, styled)) }
            val static = (201L..400L step 20).map { packet(it, hello) }
            trace.assertMatches(Trace(version, adapter, animated + static + packet(600, hello), 800))
        }
    }

    @Test
    fun `hidden background skips balance lookups and resumes on the current frame at the deadline`(@TempDir folder: File) {
        folder.configureBackground(
            """
            enabled: true
            updateIntervalMilliseconds: 200
            text: '${'$'}{balance}'
        """,
        )
        folder.resolve("animations").mkdir()
        folder.resolve("animations/balance.txt").writeText("[0;20;0]A %{balance|fixed:0}\n[0;20;0]B %{balance|fixed:0}")
        fun balance(value: Double) = IntegrationResponses(balances = mapOf("Alice" to value))
        scenario("1.20.4", folder, integrations = balance(10.0)) {
            join("Alice")
            advanceTo(10)
            assertEquals("A 10", client("Alice").actionbar)
            assertEquals(3, balanceRequests)
            command("tm amsg -duration=100t Alice Reward")
            advanceTo(110)
            integrations(balance(20.0))
            assertEquals("Reward", client("Alice").actionbar)
            assertEquals(3, balanceRequests)
            advanceTo(111)
            assertEquals("B 20", client("Alice").actionbar)
            assertEquals(4, balanceRequests)
            assertEquals(listOf(1L, 11L, 31L, 51L, 71L, 91L, 111L), packets("Alice").map { it.tick })
            advanceTo(123)
            assertEquals("A 20", client("Alice").actionbar)
        }
    }

    @Test
    fun `clearing maintenance restores the current balance without replaying the reward or clearing first`(@TempDir folder: File) {
        folder.configureBackground(
            """
            enabled: true
            text: "Balance %{balance|fixed:0}"
        """,
        )
        fun balance(value: Double) = IntegrationResponses(balances = mapOf("Alice" to value))
        scenario("1.20.4", folder, integrations = balance(10.0)) {
            val alice = join("Alice")
            advanceTo(1)
            assertEquals("Balance 10", client("Alice").actionbar)
            command("tm amsg -duration=10t Alice Reward")
            advanceTo(2)
            integrations(balance(20.0))
            val maintenance = api.actionbars.showPersistent(alice, "Maintenance")
            advanceTo(13)
            assertEquals("Maintenance", client("Alice").actionbar)
            integrations(balance(30.0))
            maintenance.close()
            assertEquals("Balance 30", client("Alice").actionbar)
            maintenance.close()
            advanceTo(15)
            assertEquals("Balance 30", client("Alice").actionbar)
            assertEquals(
                listOf("Balance 10", "Reward", "Maintenance", "Balance 30"),
                decoded("Alice").filterIsInstance<ActionbarPacket>().map { it.text },
            )
        }
    }

    @Test
    fun `a clear deadline switches directly to the destination background or clears once`(@TempDir folder: File) {
        folder.configureBackground(
            """
            enabled: false
            text: "&a&lHello"
            worlds:
              arena:
                enabled: true
        """,
        )
        for ((version, adapter, _, hello, styled, clear) in references) {
            val trace = scenario(version, folder, adapter = adapter.takeIf { it == "nms-v1_20_R3" }) {
                val alice = join("Alice")
                command("tm amsg -duration=5t Alice Hello")
                advanceTo(4)
                changeWorld("Alice", "arena")
                advanceTo(5)
                assertEquals("Hello", client("Alice").actionbar)
                advanceTo(6)
                assertEquals("§a§lHello", client("Alice").actionbar)
                command("tm amsg -duration=5t Alice Hello")
                advanceTo(8)
                changeWorld("Alice", "world")
                advanceTo(12)
                assertEquals(null, client("Alice").actionbar)
            }
            trace.assertMatches(Trace(version, adapter, listOf(packet(1, hello), packet(6, styled), packet(7, hello), packet(12, clear))))
        }
    }

    @Test
    fun `fade restores the background three elapsed seconds after the last refresh unless replaced`(@TempDir folder: File) {
        folder.configureBackground(
            """
            enabled: true
            text: "&a&lHello"
        """,
        )
        for ((version, adapter, _, hello, styled) in references) {
            val trace = scenario(version, folder, adapter = adapter.takeIf { it == "nms-v1_20_R3" }) {
                timing(tps = 10)
                join("Alice")
                command("tm amsg -duration=2s -expiration=fade Alice Hello")
                advanceTo(36)
                assertEquals(0.5, client("Alice").actionbarOpacity)
                advanceTo(40)
                assertEquals("Hello", client("Alice").actionbar)
                advanceTo(41)
                assertEquals("§a§lHello", client("Alice").actionbar)
                command("tm amsg -duration=1s -expiration=fade Alice Hello")
                advanceTo(67)
                assertEquals(0.5, client("Alice").actionbarOpacity)
                command("tm amsg -persistent Alice Hello")
                advanceTo(74)
                assertEquals("Hello", client("Alice").actionbar)
                assertEquals(1.0, client("Alice").actionbarOpacity)
            }
            trace.assertMatches(
                Trace(
                    version,
                    adapter,
                    listOf(
                        packet(1, hello),
                        packet(11, hello),
                        packet(41, styled),
                        packet(42, hello),
                        packet(68, hello),
                    ),
                    74,
                    tickDurations = mapOf(0L to 100L),
                ),
            )
        }
    }

    @Test
    fun `native expiry follows the final packet and stale closes cannot clear the replacement or background`(@TempDir folder: File) {
        folder.configureBackground(
            """
            enabled: true
            text: "&a&lHello"
        """,
        )
        folder.resolve("animations").mkdirs()
        folder.resolve("animations/notice.txt").writeText("[0;5;0]Hello\n[0;5;0]Hello")
        for ((version, adapter, _, hello, styled) in references) {
            val trace = scenario(version, folder, adapter = adapter.takeIf { it == "nms-v1_20_R3" }) {
                val alice = join("Alice")
                val first = api.actionbars.send(alice, "Hello")
                advanceTo(51)
                val latest = api.actionbars.send(alice, "\${notice}")
                advanceTo(53)
                first.close()
                advanceTo(107)
                assertEquals(0.5, client("Alice").actionbarOpacity)
                advanceTo(116)
                assertEquals("Hello", client("Alice").actionbar)
                advanceTo(117)
                assertEquals("§a§lHello", client("Alice").actionbar)
                latest.close()
                advanceTo(118)
                assertEquals("§a§lHello", client("Alice").actionbar)
                val current = api.actionbars.send(alice, "Hello")
                advanceTo(119)
                current.close()
                current.close()
                assertEquals("§a§lHello", client("Alice").actionbar)
            }
            trace.assertMatches(
                Trace(
                    version,
                    adapter,
                    listOf(
                        packet(1, hello),
                        packet(52, hello),
                        packet(57, hello),
                        packet(117, styled),
                        packet(119, hello),
                        packet(119, styled),
                    ),
                ),
            )
        }
    }

    @Test
    fun `long native frames leave room for the background between packets and after the final packet`(@TempDir folder: File) {
        folder.configureBackground(
            """
            enabled: true
            text: Current
        """,
        )
        folder.resolve("animations").mkdirs()
        folder.resolve("animations/slow.txt").writeText("[0;80;0]First\n[0;100;0]Last")
        scenario("1.20.4", folder) {
            api.actionbars.send(join("Alice"), "\${slow}")
            advanceTo(60)
            assertEquals("First", client("Alice").actionbar)
            advanceTo(61)
            assertEquals("Current", client("Alice").actionbar)
            advanceTo(82)
            assertEquals("Last", client("Alice").actionbar)
            advanceTo(141)
            assertEquals("Current", client("Alice").actionbar)
        }
    }

    private data class Reference(
        val version: String,
        val adapter: String,
        val build: String,
        val hello: String,
        val styled: String,
        val clear: String,
    )
}
