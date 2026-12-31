package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.BossBarColor
import dev.tarkan.titlemanager.bukkit.api.BossBarDisplay
import dev.tarkan.titlemanager.bukkit.api.BossBarStyle
import dev.tarkan.titlemanager.hud.BossBarEffects
import org.bukkit.boss.BarColor
import org.bukkit.boss.BarStyle
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class BossBarDeliveryTest {
    @Test
    fun `1_8 reports unavailable Boss bars and still delivers Actionbars`() {
        for (version in listOf("1.8", "1.8.3", "1.8.8")) {
            scenario(version) {
                val alice = join("Alice").apply { isOp = true }
                assertFailsWith<UnsupportedOperationException> { api.bossBars.show(alice, BossBarDisplay("Quest")) }
                api.actionbars.send(alice, "Ready")
                advanceTo(2)
                assertEquals("Ready", client("Alice").actionbar)
                command("tm diagnostics", alice)
                advanceTo(4)
                assertContains(generateSequence { alice.nextMessage() }.joinToString(), "boss-bar=unavailable (requires Minecraft 1.9+")
            }
        }
    }

    // Standalone Spigot writers, see REFERENCES.md. Ignore only the randomly assigned UUID.
    private val quest = "00267b226578747261223a5b7b2274657874223a225175657374227d5d2c2274657874223a22227d3f800000060000"

    @Test
    fun `native Spigot creates a bar and detaches its viewer`() {
        for (version in listOf("1.9", "1.9.4", "1.10.2", "1.11.2", "1.12.2", "1.13", "1.13.2", "1.14.4", "1.15.2", "1.16.1", "1.16.3", "1.16.5")) {
            val trace = serverScenario(version) {
                val alice = join("Alice")
                val bar = alice.server.createBossBar("Quest", BarColor.WHITE, BarStyle.SOLID)
                bar.addPlayer(alice)
                bar.removePlayer(alice)
            }
            val id = if (version == "1.15.2") 0x0d else 0x0c
            assertEquals(listOf(id, id), trace.packets.map { it.id }, version)
            assertEquals(listOf(quest, "01"), trace.packets.map { it.payload.toHexString().drop(32) }, version)
            assertEquals(1, trace.packets.map { it.payload.toHexString().take(32) }.distinct().size)
        }
    }

    @Test
    fun `two bars on the same connection survive independent changes without static refreshes`() {
        val trace = scenario("1.9") {
            val alice = join("Alice")
            join("Bob")
            val initial = BossBarDisplay("Quest")
            val first = api.bossBars.show(alice, initial)
            val second = api.bossBars.show(alice, initial.copy(text = "Shop"))
            assertEquals(listOf("Quest", "Shop"), client("Alice").bossBars.map { it.text })
            first.update(initial.copy())
            advanceTo(200)
            first.update(initial.copy(progress = 75.0))
            assertEquals(listOf(0.75f, 1f), client("Alice").bossBars.map { it.progress })
            first.close()
            first.close()
            first.update(initial)
            assertEquals("Shop", client("Alice").bossBars.single().text)
            second.close()
            assertEquals(0, client("Alice").bossBars.size)
        }
        assertEquals(List(5) { "Alice" }, trace.packets.map { it.recipient })
        val payloads = trace.packets.map { it.payload.toHexString() }
        val ids = payloads.map { it.take(32) }
        assertEquals(2, ids.distinct().size)
        assertEquals(listOf(ids[0], ids[1], ids[0], ids[0], ids[1]), ids)
        assertEquals(quest, payloads.first().drop(32))
        assertEquals(listOf("023f400000", "01", "01"), payloads.drop(2).map { it.drop(32) })
    }

    @Test
    fun `native effects update in place and detaching releases only the departing bar's effects`() {
        for (version in listOf("1.9", "1.9.4", "1.10.2", "1.11.2", "1.12.2", "1.13", "1.13.2", "1.16.5")) {
            val linked = version !in listOf("1.13.2", "1.16.5")
            val trace = scenario(version) {
                val alice = join("Alice")
                val plain = BossBarDisplay("Quest")
                val bar = api.bossBars.show(alice, plain)
                assertEquals(BossBarEffects(), client("Alice").bossBarEffects)
                bar.update(plain.copy(darkenSky = true))
                assertEquals(BossBarEffects(darkenSky = true), client("Alice").bossBarEffects)
                bar.update(plain)
                bar.update(plain.copy(playMusic = true))
                assertEquals(BossBarEffects(playMusic = true, fog = linked), client("Alice").bossBarEffects)
                bar.update(plain)
                bar.update(plain.copy(fog = true))
                assertEquals(BossBarEffects(playMusic = linked, fog = true), client("Alice").bossBarEffects)
                bar.update(plain)
                val other = api.bossBars.show(alice, plain.copy(darkenSky = true))
                bar.update(plain.copy(fog = true))
                bar.close()
                assertEquals(BossBarEffects(darkenSky = true), client("Alice").bossBarEffects)
                other.close()
                assertEquals(BossBarEffects(), client("Alice").bossBarEffects)
            }
            val fog = if (linked) "0502" else "0504"
            assertEquals(
                listOf(quest, "0501", "0500", "0502", "0500", fog, "0500", quest.dropLast(1) + "1", fog, "01", "01"),
                trace.packets.map { it.payload.toHexString().drop(32) },
                version,
            )
        }
    }

    @Test
    fun `label and every native colour and style change independently while unrelated bars stay attached`() {
        val trace = scenario("1.11.2") {
            val alice = join("Alice").apply { isOp = true }
            alice.server.createBossBar("Outside", BarColor.RED, BarStyle.SOLID).addPlayer(alice)
            var display = BossBarDisplay("Quest")
            val bar = api.bossBars.show(alice, display)
            display = display.copy(text = "§aReady")
            bar.update(display)
            assertEquals("§aReady", client("Alice").bossBars.last().text)
            for (color in BossBarColor.entries) {
                display = display.copy(color = color)
                bar.update(display)
                assertEquals(color.name, client("Alice").bossBars.last().color)
            }
            for (style in BossBarStyle.entries) {
                display = display.copy(style = style)
                bar.update(display)
                assertEquals(style.name, client("Alice").bossBars.last().style)
            }
            bar.close()
            assertEquals("Outside", client("Alice").bossBars.single().text)
            command("tm diagnostics", alice)
            advanceTo(2)
            assertContains(generateSequence { alice.nextMessage() }.joinToString(), "fog and music are linked")
        }
        assertEquals(
            listOf("040000", "040100", "040200", "040300", "040400", "040500", "040600", "040601", "040602", "040603", "040604", "01"),
            trace.packets.drop(3).map { it.payload.toHexString().drop(32) },
        )
    }

    @Test
    fun `modern Boss bar effects match the independent Paper capture on both delivery paths`() {
        val add = "000a0900056578747261080000000100055175657374080004746578740000003f800000060000"
        for (adapter in titleTarget("1.20.4").adapters) {
            val trace = scenario("1.20.4", adapter = adapter) {
                val alice = join("Alice")
                val plain = BossBarDisplay("Quest")
                val session = api.bossBars.show(alice, plain)
                assertEquals("Quest", client("Alice").bossBars.single().text)
                session.update(plain.copy(darkenSky = true))
                session.update(plain)
                session.update(plain.copy(playMusic = true))
                assertEquals(BossBarEffects(playMusic = true), client("Alice").bossBarEffects)
                session.update(plain)
                session.update(plain.copy(fog = true))
                assertEquals(BossBarEffects(fog = true), client("Alice").bossBarEffects)
                session.update(plain)
                session.close()
            }
            assertEquals(List(8) { 0x0a }, trace.packets.map { it.id })
            assertEquals(
                listOf(add, "0501", "0500", "0502", "0500", "0504", "0500", "01"),
                trace.packets.map { it.payload.toHexString().drop(32) },
            )
        }
    }

    @Test
    fun `all supported targets update the same native bar and release it on disconnect`() {
        for (target in titleTargets.filter { it.release.protocol >= 107 }) {
            val trace = scenario(target.version) {
                val alice = join("Alice")
                val plain = BossBarDisplay("Quest")
                val bar = api.bossBars.show(alice, plain)
                val display = plain.copy(
                    text = "Done",
                    progress = 50.0,
                    color = BossBarColor.BLUE,
                    style = BossBarStyle.SEGMENTED_10,
                    darkenSky = true,
                )
                bar.update(display)
                bar.update(display)
                val visible = client("Alice").bossBars.single()
                assertEquals("Done", visible.text)
                assertEquals(0.5f, visible.progress)
                assertEquals("BLUE", visible.color)
                assertEquals("SEGMENTED_10", visible.style)
                assertEquals(BossBarEffects(darkenSky = true), visible.effects)
                disconnect("Alice")
                assertEquals(true, bar.isClosed)
                join("Alice")
                bar.update(plain)
                assertEquals(0, client("Alice").bossBars.size)
            }
            val id = when (target.version) {
                "1.15.2", "1.17.1", "1.18.2" -> 0x0d
                "1.20.1" -> 0x0b
                "1.19", "1.19.2", "1.19.3", "1.20.2", "1.20.4", "1.21.1", "1.21.3", "1.21.4" -> 0x0a
                "1.21.5", "1.21.9", "1.21.11", "26.1.2", "26.2", "26.3" -> 0x09
                else -> 0x0c
            }
            assertEquals(listOf(id), trace.packets.map { it.id }.distinct(), target.version)
            assertEquals(listOf(0, 3, 4, 4, 2, 5), trace.packets.take(6).map { it.payload[16].toInt() }, target.version)
        }
    }

    @Test
    fun `the shared legacy effect stays on while either flag is requested without a flicker or resend`() {
        val trace = scenario("1.9.4") {
            val plain = BossBarDisplay("Quest")
            val bar = api.bossBars.show(join("Alice"), plain)
            bar.update(plain.copy(playMusic = true))
            bar.update(plain.copy(fog = true))
            bar.update(plain.copy(fog = true, playMusic = true))
            bar.update(plain.copy(playMusic = true))
            assertEquals(BossBarEffects(playMusic = true, fog = true), client("Alice").bossBarEffects)
            bar.update(plain)
            assertEquals(BossBarEffects(), client("Alice").bossBarEffects)
            bar.close()
        }
        assertEquals(listOf(quest, "0502", "0500", "01"), trace.packets.map { it.payload.toHexString().drop(32) })
    }
}
