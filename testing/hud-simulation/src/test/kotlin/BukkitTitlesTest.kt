@file:OptIn(dev.tarkan.titlemanager.ExperimentalTitleManagerApi::class)

package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.titles.BukkitTitles
import dev.tarkan.titlemanager.engine.text.InlineElement
import dev.tarkan.titlemanager.engine.text.richText
import dev.tarkan.titlemanager.minecraft.formatting.MinecraftText
import dev.tarkan.titlemanager.minecraft.hud.title.Title
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import dev.tarkan.titlemanager.testing.platform.TitleView
import dev.tarkan.titlemanager.testing.platform.verifyTitles
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class BukkitTitlesTest {
    @Test
    fun `native Titles conform through the timed Client`() {
        serverScenario("1.20.4") {
            BukkitTitles(join("Alice")).use { binding ->
                verifyTitles(binding.platform, binding.connection, "Player.sendTitle") { player, tick ->
                    assertEquals(binding.connection, player)
                    advanceTo(tick)
                    val hud = client("Alice")
                    hud.title?.takeIf { it.isNotEmpty() }?.let { TitleView(it, hud.subtitle?.ifEmpty { null }) }
                }
            }
        }
    }

    @Test
    fun `portable Titles use the verified writer on automatic and forced routes`() {
        val hello = Title(richText("Hello"), null, 0, 70, 0)
        for (reference in helloReferences) {
            val trace = scenario(reference.version, adapter = reference.adapter.takeIf { it.startsWith("nms-") }) {
                val alice = join("Alice")
                advanceTo(1)
                api.titles.show(alice, hello)
            }
            trace.assertHello()
        }
    }

    @Test
    fun `a newer subtitle survives closing a previous handle on a mixed adapter`() {
        scenario("1.15.2") {
            val alice = join("Alice")
            val previous = api.titles.show(alice, Title(richText("First"), richText("Before"), 1, 10, 2))
            command("tm msg Alice <nl>After")
            advanceTo(4)
            assertEquals("After", client("Alice").subtitle)
            val sent = packets("Alice")
            previous.close()
            assertEquals(sent, packets("Alice"))
            assertEquals("After", client("Alice").subtitle)
        }
    }

    @Test
    fun `each recipient learns which Title transport ran and what it lost`() {
        val title = Title(MinecraftText.parse("<#fe5555>Hi"), richText("Now"), 0, 4, 0)
        for ((version, mechanism) in listOf("1.8.8" to "NMS", "1.15.2" to "Bukkit", "1.20.4" to "Bukkit")) {
            scenario(version) {
                for (name in listOf("Alice", "Bob")) {
                    val result = api.titles.show(join(name), title).support
                    assertContains(result.reason, mechanism)
                    assertEquals("Now", client(name).subtitle)
                    if (version == "1.20.4") {
                        assertEquals(SupportLevel.FULL, result.level)
                    } else {
                        assertEquals(SupportLevel.DEGRADED, result.level)
                        assertContains(result.reason, "RGB")
                        assertEquals("§cHi", client(name).title)
                    }
                }
            }
        }
    }

    @Test
    fun `native Title bindings isolate connections and need no installed plugin`() {
        serverScenario("1.20.4") {
            val alice = join("Alice")
            val title = Title(MinecraftText.parse("<gold>First"), richText("Before"), 2, 4, 2)
            val previous = BukkitTitles(alice)
            assertEquals(SupportLevel.FULL, previous.show(title, 0).level)
            advanceTo(1)
            assertEquals("§6First", client("Alice").title)
            assertEquals("Before", client("Alice").subtitle)
            assertEquals(0.5, client("Alice").opacity)
            disconnect("Alice")
            val current = BukkitTitles(join("Alice"))
            current.show(Title(richText("New")), 1)
            val sent = packets("Alice")
            assertEquals(SupportLevel.UNAVAILABLE, previous.clear().level)
            assertEquals(SupportLevel.UNAVAILABLE, current.platform.titles.clear(previous.connection).level)
            previous.close()
            assertEquals(SupportLevel.UNAVAILABLE, previous.show(title, 1).level)
            assertEquals(sent, packets("Alice"))
            current.clear()
            assertEquals(null, client("Alice").title)
            assertEquals("", client("Alice").subtitle)
            current.close()
        }
    }

    @Test
    fun `a live Title compares shadow changes after conversion and preserves expiry`() {
        val files = mapOf(
            "advanced.yml" to "usingConfig: true\ntextFormat: minimessage",
            "scoreboard.yml" to "enabled: false",
            "player-list.yml" to "enabled: false",
            "animations/shade.txt" to "[2]<shadow:red>Go</shadow>\n[2]<shadow:blue>Go</shadow>",
            "welcome.yml" to "timings: {fadeIn: 0t, stay: 8t, fadeOut: 0t}\nvariants: {start: {title: '\${shade}', subtitle: Now}}",
        )
        withScenarioFiles(files) { folder ->
            for ((version, packets) in listOf("1.21.3" to 3, "1.21.4" to 6)) {
                val trace = scenario(version, folder) {
                    join("Alice")
                    advanceTo(8)
                    assertEquals("Go", client("Alice").title)
                    assertEquals("Now", client("Alice").subtitle)
                    advanceTo(9)
                    assertEquals(null, client("Alice").title)
                    assertEquals(packets, packets("Alice").size)
                    advanceTo(1200)
                }
                assertEquals(HudWork(), trace.work(201L..1200))
            }
        }
    }

    @Test
    fun `a stale Bukkit player cannot replace or clear the current session`() {
        for (version in listOf("1.8.8", "1.20.4")) {
            scenario(version) {
                val alice = join("Alice")
                val title = Title(richText("Go"), richText("Now"), 1, 10, 2)
                val first = api.titles.show(alice, title)
                disconnect("Alice")
                val back = join("Alice")
                val previous = api.titles.show(back, title)
                val latest = api.titles.show(back, Title(richText("New")))
                val sent = packets("Alice")
                assertFailsWith<IllegalStateException> { api.titles.show(alice, title) }
                first.close()
                previous.close()
                advanceTo(2)
                assertEquals(sent, packets("Alice"))
                assertEquals("New", client("Alice").title)
                assertEquals("", client("Alice").subtitle)
                latest.close()
                latest.close()
                assertEquals("", client("Alice").title)
                assertEquals(if (version == "1.8.8") 2 else 3, packets("Alice").size - sent.size)
            }
        }
    }

    @Test
    fun `a live subtitle updates only the necessary lines on each route`() {
        val files = mapOf(
            "advanced.yml" to "usingConfig: true",
            "scoreboard.yml" to "enabled: false",
            "player-list.yml" to "enabled: false",
            "animations/step.txt" to "[2]One\n[2]Two",
            "welcome.yml" to "timings: {fadeIn: 0t, stay: 8t, fadeOut: 0t}\nvariants: {start: {title: Go, subtitle: '\${step}'}}",
        )
        withScenarioFiles(files) { folder ->
            for ((version, adapter, count) in listOf(
                Triple("1.8.8", null, 5),
                Triple("1.15.2", null, 6),
                Triple("1.20.4", null, 6),
                Triple("1.20.2", "nms-v1_20_R2", 5),
                Triple("1.20.4", "nms-v1_20_R3", 5),
            )) {
                scenario(version, folder, adapter = adapter) {
                    join("Alice")
                    advanceTo(1)
                    assertEquals("One", client("Alice").subtitle)
                    advanceTo(8)
                    assertEquals("Go", client("Alice").title)
                    assertEquals("Two", client("Alice").subtitle)
                    assertEquals(count, packets("Alice").size)
                    advanceTo(9)
                    assertEquals(null, client("Alice").title)
                }
            }
        }
    }

    @Test
    fun `a custom element uses a reported alternative or rejects the replacement before writing`() {
        scenario("1.20.4") {
            val alice = join("Alice")
            fun message(label: String?) = Title(
                richText(
                    element = object : InlineElement {
                        override val fallback = label
                    },
                ),
            )
            val active = api.titles.show(alice, message("Key"))
            assertEquals("Key", client("Alice").title)
            assertEquals(SupportLevel.DEGRADED, active.support.level)
            assertContains(active.support.reason, "fallback")
            val sent = packets("Alice")
            assertFailsWith<IllegalArgumentException> { api.titles.show(alice, message(null)) }
            assertEquals(sent, packets("Alice"))
            active.close()
            assertEquals("", client("Alice").title)
        }
    }
}
