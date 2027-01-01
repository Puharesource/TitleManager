package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class BossBarCommandTest {
    private fun settings(bars: String) = mapOf(
        "advanced.yml" to "usingConfig: true",
        "welcome-title.yml" to "enabled: false\nfirstJoin: {enabled: false}\nworlds: {}",
        "welcome-actionbar.yml" to "enabled: false\nfirstJoin: {enabled: false}\nworlds: {}",
        "player-list.yml" to "enabled: false\nworlds: {}",
        "scoreboard.yml" to "enabled: false\nworlds: {}",
        "boss-bars.yml" to "enabled: true\nbars:\n" + bars.prependIndent("  "),
    )

    @Test
    fun `personal aliases start the same timed bar and broadcast aliases share one server activation`() {
        withScenarioFiles(settings("race: {type: timed, text: Race, duration: 10t, progress: remaining}")) { folder ->
            scenario("1.20.4", folder) {
                join("Alice")
                join("Bob")
                var tick = 0L
                for (request in listOf("bossbar send -bar=race Alice", "bossbar show Alice race", "bb message -bar=race Alice", "bb msg -bar=race Alice")) {
                    command("tm $request")
                    assertEquals(1f, client("Alice").bossBars.single().progress)
                    assertEquals(emptyList(), packets("Bob"))
                    tick += 2
                    advanceTo(tick)
                }
                command("tm bossbar broadcast -bar=race")
                assertEquals(1f, client("Bob").bossBars.single().progress)
                advanceTo(tick + 3)
                command("tm bb bc -bar=race")
                assertEquals(1f, client("Bob").bossBars.single().progress)
                advanceTo(tick + 9)
                join("Carol")
                for (name in listOf("Alice", "Bob", "Carol")) assertEquals(0.4f, client(name).bossBars.single().progress)
            }
        }
    }

    @Test
    fun `unnamed timed messages are independent and controlled messages require an id`() {
        withScenarioFiles(settings("alert: {type: controlled, text: Repair}")) { folder ->
            scenario("1.9", folder) {
                val alice = join("Alice").apply { isOp = true }
                command("tm bb msg -duration=10t -color=green -progress=remaining Alice Hi %{name}", alice)
                val first = checkNotNull(alice.nextMessage())
                command("tm bb msg -duration=10t -progress=25 Alice Second", alice)
                kotlin.test.assertNotEquals(first, alice.nextMessage())
                advanceTo(5)
                val bars = client("Alice").bossBars
                assertEquals(listOf("Hi Alice", "Second"), bars.map { it.text })
                assertEquals("GREEN", bars.first().color)
                assertEquals(listOf(0.5f, 0.25f), bars.map { it.progress })
                command("tm bb bc Missing ID", alice)
                assertContains(checkNotNull(alice.nextMessage()), "-id")
                command("tm bb bc -silent -id=repair -mandatory -color=red Down for repairs", alice)
                assertEquals(null, alice.nextMessage())
                advanceTo(100)
                assertEquals("Down for repairs", client("Alice").bossBars.single().text)
                assertEquals("RED", client("Alice").bossBars.single().color)
                val before = packets("Alice").size
                advanceTo(600)
                assertEquals(before, packets("Alice").size)
            }
        }
    }

    @Test
    fun `world and spherical radius select recipients only at activation`() {
        withScenarioFiles(settings("alert: {type: controlled, text: Repair}")) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice", world = "arena").apply { isOp = true }
                val bob = join("Bob", world = "arena")
                bob.teleport(alice.location.add(4.0, 0.0, 4.0))
                join("Carol")
                command("tm bb bc -world=arena -bar=alert")
                command("tm bb broadcast -id=near -radius=5 Near", alice)
                changeWorld("Alice", "world")
                changeWorld("Carol", "arena")
                bob.teleport(bob.world.spawnLocation)
                join("Dave", world = "arena")
                assertEquals(setOf("Repair", "Near"), client("Alice").bossBars.map { it.text }.toSet())
                assertEquals("Repair", client("Bob").bossBars.single().text)
                for (name in listOf("Carol", "Dave")) assertEquals(emptyList(), packets(name))
            }
        }
    }

    @Test
    fun `invalid or incomplete targets never fall back to a wider audience`() {
        withScenarioFiles(settings("alert: {type: controlled, text: Repair}")) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice").apply { isOp = true }
                join("Bob", world = "other")
                for (target in listOf(
                    "-world", "-world=", "-world=missing", "-radius", "-radius=", "-radius=NaN",
                    "-radius=-1", "-radius=Infinity", "-radius=0", "-world=world -world=other",
                    "-radius=20 -world=world", "-wrold=world",
                )) {
                    command("tm bb bc -duration=5s $target Danger", alice)
                    assertEquals(emptyList(), packets("Alice"), target)
                }
                command("tm bb bc -radius=50 -bar=alert")
                command("tm bb bc -duration=10s Danger -world=missing")
                command("tm bb msg -bar=alert Al")
                command("tm bb msg -world=other -bar=alert Alice")
                command("tm bb bc -bar=alert Extra text")
                command("tm bb bc -progress=101 -duration=1s Invalid")
                command("tm bb bc -color=orange -duration=1s Invalid")
                command("tm bb bc -duration=0s Invalid")
                join("Carol")
                for (name in listOf("Alice", "Bob", "Carol")) assertEquals(emptyList(), packets(name))
            }
        }
    }

    @Test
    fun `a player saves optional visibility through reconnect and reload without suppressing mandatory notices`() {
        val files = settings("intro: {text: Welcome}\nalert: {text: Repair, mandatory: true}")
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                join("Bob")
                command("tm toggle bossbar", alice)
                command("tm bb bc -mandatory -id=critical Maintenance")
                assertEquals(setOf("Repair", "Maintenance"), client("Alice").bossBars.map { it.text }.toSet())
                disconnect("Alice")
                val returning = join("Alice")
                reload(files)
                assertEquals(setOf("Repair", "Maintenance"), client("Alice").bossBars.map { it.text }.toSet())
                assertEquals(3, client("Bob").bossBars.size)
                command("tm bossbar toggle", returning)
                assertEquals(3, client("Alice").bossBars.size)
            }
        }
    }

    @Test
    fun `inspect named and running bars with current deadlines without delivering extra packets`() {
        withScenarioFiles(settings("alert: {type: controlled, text: Repair}\nintro: {text: Welcome}")) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice").apply { isOp = true }
                join("Bob")
                command("tm bb list", alice)
                assertContains(checkNotNull(alice.nextMessage()), "alert")
                command("tm bb msg -id=alice -duration=20t Alice Hi")
                command("tm bb bc -id=event -duration=1s Hello")
                advanceTo(5)
                val before = packets("Bob").size to packets("Alice").size
                for (target in listOf("", " Alice", " Bob")) {
                    command("tm bb active$target", alice)
                    val status = checkNotNull(alice.nextMessage())
                    assertContains(status, "intro")
                    assertContains(status, "event")
                    assertContains(status, "750ms")
                    assertEquals(target != " Bob", "alice" in status && "15t" in status)
                }
                assertEquals(before, packets("Bob").size to packets("Alice").size)
            }
        }
    }

    @Test
    fun `hide excludes just the current activation and remove ends just the broadcast`() {
        withScenarioFiles(settings("alert: {type: controlled, text: Repair}")) { folder ->
            scenario("1.20.4", folder) {
                join("Alice")
                join("Bob")
                command("tm bb bc -bar=alert")
                command("tm bb msg -id=alert Alice Personal")
                command("tm bb hide Alice alert")
                assertEquals("Repair", client("Alice").bossBars.single().text)
                command("tm bb hide Alice alert")
                disconnect("Alice")
                join("Alice")
                assertEquals(emptyList(), client("Alice").bossBars)
                assertEquals("Repair", client("Bob").bossBars.single().text)
                command("tm bb bc -bar=alert")
                assertEquals("Repair", client("Alice").bossBars.single().text)
                command("tm bb msg -id=alert Bob Private")
                command("tm bb remove alert")
                assertEquals(emptyList(), client("Alice").bossBars)
                assertEquals("Private", client("Bob").bossBars.single().text)
            }
        }
    }

    @Test
    fun `clears preserve other owners and persistent bars without flashing covered broadcasts`() {
        withScenarioFiles(settings("intro: {text: Welcome}\nnotice: {type: controlled, text: Guide}")) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                join("Bob")
                val guide = org.mockbukkit.mockbukkit.MockBukkit.createMockPlugin("Guide")
                val external = bossBars.show("notice", alice, owner = guide)
                command("tm bb msg -id=notice Alice Personal")
                command("tm bb bc -id=notice News")
                val before = packets("Alice").size
                command("tm bb clear Alice")
                assertEquals(setOf("Welcome", "Guide"), client("Alice").bossBars.map { it.text }.toSet())
                assertEquals(before + 1, packets("Alice").size)
                assertEquals(setOf("Welcome", "News"), client("Bob").bossBars.map { it.text }.toSet())
                disconnect("Alice")
                join("Alice")
                assertEquals(2, client("Alice").bossBars.size)
                command("tm bb msg -duration=10s Bob Trial")
                disconnect("Bob")
                command("tm bb clearall")
                join("Bob")
                assertEquals("Welcome", client("Bob").bossBars.single().text)
                assertEquals(setOf("Welcome", "Guide"), client("Alice").bossBars.map { it.text }.toSet())
                external.close()
                assertEquals("Welcome", client("Alice").bossBars.single().text)
            }
        }
    }

    @Test
    fun `operation permissions guard execution and completion including aliases and supported flags`() {
        withScenarioFiles(settings("intro: {text: Welcome}\nalert: {type: controlled, text: Repair}")) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                join("Bob")
                val root = checkNotNull(alice.server.getPluginCommand("titlemanager"))
                fun complete(vararg args: String) = root.tabComplete(alice, "tm", arrayOf("bb", *args))
                alice.addAttachment(root.plugin, "titlemanager.command.bossbar.toggle", false)
                val names = listOf("message", "broadcast", "show", "hide", "remove", "active", "list", "toggle", "clear", "clearall")
                for (operation in names) {
                    command("tm bb $operation", alice)
                    assertContains(checkNotNull(alice.nextMessage()), "titlemanager.command.bossbar.$operation")
                }
                updatePlayer("Alice", permissions = setOf("titlemanager.command.bossbar.message"))
                assertEquals(listOf("send"), complete(""))
                assertEquals(emptyList(), complete("bc", "-"))
                assertEquals(listOf("-bar=alert"), complete("msg", "-bar="))
                assertEquals(listOf("Bob"), complete("msg", "-bar=alert", "Bo"))
                assertEquals(emptyList(), complete("msg", "-w"))
                assertEquals(emptyList(), complete("msg", "Bob", "-"))
                alice.isOp = true
                assertEquals(listOf("alert"), complete("show", "Alice", ""))
                assertEquals(listOf("-world=world"), complete("bc", "-world=w"))
                assertEquals(listOf("-color=green"), complete("bc", "-color=g"))
                assertEquals(
                    setOf("-bar", "-id", "-duration", "-color", "-mandatory", "-progress", "-silent", "-world", "-radius"),
                    complete("broadcast", "-").toSet(),
                )
                command("tm bb bc -id=repair News")
                assertEquals(listOf("repair"), complete("remove", "re"))
                assertEquals(listOf("repair"), complete("hide", "Bob", "re"))
                assertEquals(listOf("Bob"), complete("active", "B"))
                assertEquals(listOf("Bob"), complete("clear", "B"))
            }
        }
    }

    @Test
    fun `one named broadcast can override its id timing and appearance while tracking reloads`() {
        val bars = "alert: {type: controlled, text: Repair, color: blue}"
        withScenarioFiles(settings(bars)) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice").apply { isOp = true }
                command("tm bb toggle", alice)
                command("tm bb bc -bar=alert -id=short -duration=10t -color=yellow -progress=elapsed -mandatory")
                command("tm bb show Alice alert")
                advanceTo(5)
                reload(settings(bars.replace("Repair", "Maintenance")))
                val bar = client("Alice").bossBars.single()
                assertEquals("Maintenance", bar.text)
                assertEquals("YELLOW", bar.color)
                assertEquals(0.5f, bar.progress)
                advanceTo(10)
                assertEquals(emptyList(), client("Alice").bossBars)
                command("tm bb toggle", alice)
                assertEquals("BLUE", client("Alice").bossBars.single().color)
                command("tm bb bc -bar=alert -id=another")
                reload(settings("intro: {text: Welcome}"))
                assertEquals("Welcome", client("Alice").bossBars.single().text)
            }
        }
    }

    @Test
    fun `a target on an unscoped control cannot end a broadcast`() {
        withScenarioFiles(settings("alert: {type: controlled, text: Repair}")) { folder ->
            scenario("1.20.4", folder) {
                join("Alice")
                command("tm bb bc -bar=alert")
                command("tm bb remove -world=other alert")
                command("tm bb clearall -radius=10")
                assertEquals("Repair", client("Alice").bossBars.single().text)
            }
        }
    }

    @Test
    fun `1_8 reports unavailable Boss bars for commands without impacting other displays`() {
        withScenarioFiles(settings("alert: {type: controlled, text: Repair}")) { folder ->
            scenario("1.8.8", folder) {
                val alice = join("Alice").apply { isOp = true }
                val root = checkNotNull(alice.server.getPluginCommand("titlemanager"))
                assertFalse("bossbar" in root.tabComplete(alice, "tm", arrayOf("toggle", "")))
                assertFalse("bossbar" in commandWithFeedback("tm toggle", "Alice").message.orEmpty())
                for (request in listOf("bc -bar=alert", "toggle", "clearall", "active")) {
                    command("tm bb $request", alice)
                    assertContains(checkNotNull(alice.nextMessage()), "requires Minecraft 1.9+")
                }
                command("tm amsg Alice Ready")
                advanceTo(1)
                assertEquals("Ready", client("Alice").actionbar)
                assertEquals(emptyList(), client("Alice").bossBars)
            }
        }
    }
}
