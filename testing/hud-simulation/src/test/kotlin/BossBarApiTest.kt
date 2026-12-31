package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.BossBarColor
import dev.tarkan.titlemanager.bukkit.api.BossBarOptions
import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.hud.BossBarEffects
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BossBarApiTest {
    private fun settings(bar: String = "progress: {type: controlled, text: Quest}") = mapOf(
        "advanced.yml" to "usingConfig: true",
        "welcome-title.yml" to "enabled: false\nfirstJoin: {enabled: false}\nworlds: {}",
        "welcome-actionbar.yml" to "enabled: false\nfirstJoin: {enabled: false}\nworlds: {}",
        "player-list.yml" to "enabled: false\nworlds: {}",
        "scoreboard.yml" to "enabled: false\nworlds: {}",
        "boss-bars.yml" to "enabled: true\nbars:\n  $bar",
    )

    @Test
    fun `a personal definition covers an active broadcast for just that viewer until closed`() {
        withScenarioFiles(settings()) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                val owner = MockBukkit.createMockPlugin("Quest")
                val service = TitleManagerServices.requireFor(owner)
                val broadcast = service.bossBars.broadcast("progress")
                val personal = service.bossBars.show(alice, "progress")
                val bob = join("Bob")
                assertTrue(broadcast.isActive)
                assertFalse(broadcast.isVisible(alice))
                assertTrue(broadcast.isVisible(bob))
                assertTrue(personal.isVisible(alice))
                assertFalse(personal.isVisible(bob))
                assertEquals("Quest", client("Alice").bossBars.single().text)
                personal.close()
                personal.close()
                assertFalse(personal.isActive)
                assertFalse(personal.isVisible(alice))
                assertTrue(broadcast.isVisible(alice))
                assertEquals("Quest", client("Bob").bossBars.single().text)
            }
        }
    }

    @Test
    fun `a programmatic personal timer reveals the controlled broadcast on its original clock`() {
        withScenarioFiles(settings()) { folder ->
            scenario("1.9", folder) {
                val alice = join("Alice")
                val owner = MockBukkit.createMockPlugin("Shop")
                val service = TitleManagerServices.requireFor(owner)
                val sale = service.bossBars.broadcast("progress", BossBarOptions("Sale", progress = 75.0))
                val offer = service.bossBars.show(
                    alice,
                    "progress",
                    BossBarOptions("Coupon", TitleManagerDuration.ticks(20), 30.0, BossBarColor.RED),
                )
                val coupon = client("Alice").bossBars.single()
                assertEquals("Coupon", coupon.text)
                assertEquals("RED", coupon.color)
                assertEquals(0.3f, coupon.progress)
                disconnect("Alice")
                advanceTo(19)
                val again = join("Alice")
                assertTrue(offer.isVisible(again))
                advanceTo(20)
                assertFalse(offer.isActive)
                assertTrue(sale.isVisible(again))
                assertEquals("Sale", client("Alice").bossBars.single().text)
                assertEquals(0.75f, client("Alice").bossBars.single().progress)
            }
        }
    }

    @Test
    fun `disabling one owner drops all its effects and sessions without disturbing the other owner`() {
        withScenarioFiles(settings()) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                val shop = MockBukkit.createMockPlugin("Shop")
                val shopService = TitleManagerServices.requireFor(shop)
                val guide = MockBukkit.createMockPlugin("Guide")
                val broadcast = shopService.bossBars.broadcast("progress", BossBarOptions("Sale", fog = true))
                val personal = shopService.bossBars.show(alice, "progress", BossBarOptions("Coupon", darkenSky = true))
                val quest = TitleManagerServices.requireFor(guide).bossBars.broadcast("progress", BossBarOptions("Quest", playMusic = true))
                val before = client("Alice").bossBars
                assertEquals(listOf("Coupon", "Quest"), before.map { it.text })
                assertEquals(BossBarEffects(darkenSky = true, playMusic = true), client("Alice").bossBarEffects)
                val count = packets("Alice").size
                alice.server.pluginManager.disablePlugin(shop)
                assertFalse(broadcast.isActive)
                assertFalse(personal.isActive)
                assertTrue(quest.isVisible(alice))
                assertEquals(before.last(), client("Alice").bossBars.single())
                assertEquals(BossBarEffects(playMusic = true), client("Alice").bossBarEffects)
                assertEquals(count + 1, packets("Alice").size)
                assertFailsWith<IllegalStateException> { shopService.bossBars.broadcast("progress") }
            }
        }
    }

    @Test
    fun `Java edits while covered survive until replacement and stale edits and closes are ignored`() {
        withScenarioFiles(settings()) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                val shop = MockBukkit.createMockPlugin("Shop")
                val shopService = TitleManagerServices.requireFor(shop)
                val old = JavaBossBarCaller.offer(shopService, alice)
                val sale = client("Alice").bossBars.single()
                assertEquals("Sale", sale.text)
                assertEquals("GREEN", sale.color)
                assertEquals(0.25f, sale.progress)
                val current = shopService.bossBars.broadcast("progress")
                current.setText("New")
                current.setColor(BossBarColor.YELLOW)
                current.setProgress(75.0)
                val count = packets("Alice").size
                current.setProgress(75.0)
                old.setText("Stale")
                old.setColor(BossBarColor.RED)
                old.setProgress(0.0)
                old.close()
                advanceTo(200)
                assertFalse(old.isActive)
                assertTrue(current.isVisible(alice))
                assertEquals(count, packets("Alice").size)
                assertEquals(
                    sale.copy(text = "New", color = "YELLOW", progress = 0.75f),
                    client("Alice").bossBars.single(),
                )
            }
        }
    }

    @Test
    fun `a Java personal bar accepts revised settings on reload while keeping its edits and original deadline`() {
        val definition = "progress: {type: timed, text: Hunt, duration: 1s, progress: remaining}"
        withScenarioFiles(settings(definition)) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                val guide = MockBukkit.createMockPlugin("Guide")
                val guideService = TitleManagerServices.requireFor(guide)
                val (group, personal) = JavaBossBarCaller.start(guideService, alice)
                advanceTo(10)
                reload(settings(definition.replace("Hunt", "Race").replace("1s", "2h")))
                join("Bob")
                val updated = client("Alice").bossBars.single()
                assertEquals("Race", updated.text)
                assertEquals("YELLOW", updated.color)
                assertEquals(0.5f, updated.progress)
                advanceTo(20)
                assertFalse(personal.isActive)
                assertTrue(group.isVisible(alice))
                assertEquals("Group", client("Alice").bossBars.single().text)
                assertEquals(emptyList(), client("Bob").bossBars)
                val named = guideService.bossBars.broadcast(listOf(alice), "progress")
                reload(settings("other: {type: controlled, text: Other}"))
                assertFalse(named.isActive)
                assertEquals(emptyList(), client("Alice").bossBars)
            }
        }
    }

    @Test
    fun `invalid requests never replace a valid bar or widen the audience`() {
        withScenarioFiles(settings()) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                join("Bob")
                val bars = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Guide")).bossBars
                val quest = bars.show(alice, "progress")
                assertFailsWith<IllegalArgumentException> { bars.broadcast(emptyList(), "progress") }
                assertFailsWith<IllegalArgumentException> { bars.broadcast(" ", BossBarOptions("Oops")) }
                assertFailsWith<IllegalArgumentException> { bars.show(alice, "missing") }
                assertFailsWith<IllegalArgumentException> { bars.show(alice, "progress", BossBarOptions("")) }
                assertFailsWith<IllegalArgumentException> { BossBarOptions("Oops", TitleManagerDuration.ticks(0)) }
                assertFailsWith<IllegalArgumentException> { quest.setProgress(Double.NaN) }
                assertTrue(quest.isVisible(alice))
                assertEquals("Quest", client("Alice").bossBars.single().text)
                assertEquals(emptyList(), client("Bob").bossBars)
            }
            scenario("1.8.8", folder) {
                val alice = join("Alice")
                val bars = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Guide")).bossBars
                assertFailsWith<UnsupportedOperationException> { bars.show(alice, "progress") }
                assertFailsWith<UnsupportedOperationException> {
                    bars.broadcast("progress", BossBarOptions("Quest"))
                }
                assertEquals(emptyList(), client("Alice").bossBars)
            }
        }
    }
}
