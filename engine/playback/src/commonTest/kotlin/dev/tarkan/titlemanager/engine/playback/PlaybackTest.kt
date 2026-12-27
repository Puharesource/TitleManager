package dev.tarkan.titlemanager.engine.playback

import dev.tarkan.titlemanager.engine.animation.AnimationDefinition
import dev.tarkan.titlemanager.engine.animation.AnimationFrame
import dev.tarkan.titlemanager.engine.animation.PreparedAnimation
import dev.tarkan.titlemanager.engine.animation.typewriter
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.engine.placeholder.Request
import dev.tarkan.titlemanager.engine.placeholder.placeholder
import dev.tarkan.titlemanager.engine.text.RichText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaybackTest {
    @Test
    fun onlyDependentRowsOfOneViewerRefresh() {
        val balances = mutableMapOf("Alice" to 125, "Bob" to 200)
        val reads = mutableListOf<String>()
        val registry = Placeholders<String>()
            .provider("balance") { name, wallet ->
                reads.add("$name/$wallet")
                balances[name]
            }
            .alias("coins", placeholder("balance", "main"))
        val coins = placeholder("coins").map { (it as Int) * 2 }
        val row = Content { _, inputs -> AnimationFrame(inputs.display(coins)!!, null) }
        val explicit = row.frameAt(0, registry.evaluate("Alice"))
        val live = Playback(registry)
        val output = mutableListOf<String>()
        live.watch("Alice", row) { output.add("A${it.plainText()}") }
        live.watch("Bob", row) { output.add("B${it.plainText()}") }
        assertEquals(listOf("A${explicit.content.text}", "B400"), output)
        reads.clear()
        balances["Alice"] = 150
        live.changed("Alice", Request("balance", "other"))
        live.changed("Bob", Request("rank"))
        live.changed("Alice", Request("balance", "main"))
        assertEquals(listOf("A250", "B400", "A300"), output)
        assertEquals(listOf("Alice/main"), reads)
        assertNull(live.nextWakeMillis)
    }

    @Test
    fun synchronizedInstancesSkipStaleFramesAndKeepIndependentStarts() {
        var preparations = 0
        val samples = mutableListOf<Long>()
        val definition = AnimationDefinition {
            preparations++
            val reveal = typewriter("Quest", 50).prepare()
            PreparedAnimation { elapsed ->
                samples.add(elapsed)
                reveal.frameAt(elapsed)
            }
        }
        val row = Content { elapsed, _ -> definition.frameAt(elapsed) }
        val live = Playback(Placeholders<String>())
        val output = mutableListOf<String>()
        val alice = live.watch("Alice", row) { output.add("A${it.plainText()}") }
        live.watch("Bob", row) { output.add("B${it.plainText()}") }
        live.advanceTo(25)
        live.watch("Cal", row) { output.add("C${it.plainText()}") }
        assertEquals(50L, live.nextWakeMillis)
        live.advanceTo(165)
        assertEquals(listOf("A", "B", "C", "AQue", "BQue", "CQu"), output)
        assertEquals(1, preparations)
        assertEquals(listOf(0L, 0L, 165L, 140L), samples)
        assertEquals(175L, live.nextWakeMillis)
        alice.close()
        live.advanceTo(300)
        assertEquals(listOf("BQuest", "CQuest"), output.takeLast(2))
        assertNull(live.nextWakeMillis)
        live.advanceTo(3_000)
        assertEquals(6, samples.size)
    }

    @Test
    fun oneFreshValueServesActiveRowsUntilTheirLastSubscriberLeaves() {
        var balance: Int? = null
        var reads = 0
        var renders = 0
        var names = 0
        val registry = Placeholders<String>()
            .provider("external") { _, _ ->
                reads++
                balance
            }
            .provider("name") { name, _ ->
                names++
                name
            }
        val live = Playback(registry) { _, request -> if (request.name == "external") 100L else null }
        val row = Content { _, inputs ->
            renders++
            val name = inputs.value(placeholder("name"))
            val value = inputs.value(placeholder("external"))
            AnimationFrame(RichText("$name ${value ?: "-"}"), null)
        }
        val output = mutableListOf<String>()
        val first = live.watch("Alice", row) { output.add(it.text) }
        val second = live.watch("Alice", row) { output.add(it.text) }
        assertEquals(1, reads)
        assertEquals(100L, live.nextWakeMillis)
        live.advanceTo(120)
        assertEquals(2, reads)
        assertEquals(2, renders)
        first.close()
        balance = 12
        live.advanceTo(550)
        assertEquals(listOf("Alice -", "Alice -", "Alice 12"), output)
        assertEquals(3, reads)
        assertEquals(1, names)
        second.close()
        assertNull(live.nextWakeMillis)
        balance = 45
        live.watch("Alice", row) { output.add(it.text) }
        assertEquals("Alice 45", output.last())
        assertEquals(4, reads)
    }

    @Test
    fun changingWorldReplacesSubscriptionsAndDisconnectDropsCachedInputs() {
        var world = "hub"
        val reads = mutableListOf<String>()
        val registry = Placeholders<String>()
            .provider("world") { _, _ -> world }
            .provider("players") { _, scope ->
                reads.add(checkNotNull(scope))
                if (scope == "hub") 3 else 7
            }
        val live = Playback(registry) { _, request -> if (request.name == "players") 500L else null }
        val row = Content { _, inputs ->
            val scope = inputs.value(placeholder("world")) as String
            AnimationFrame(inputs.display(placeholder("players", scope))!!, null)
        }
        val output = mutableListOf<String>()
        repeat(30) {
            world = "hub"
            live.watch("Alice", row) { output.add(it.text) }
            world = "mine"
            live.changed("Alice", Request("world"))
            live.changed("Alice", Request("players", "hub"))
            live.disconnect("Alice")
            live.disconnect("Alice")
            assertNull(live.nextWakeMillis)
        }
        assertEquals(List(30) { listOf("hub", "mine") }.flatten(), reads)
        assertEquals(List(30) { listOf("3", "7") }.flatten(), output)
    }

    @Test
    fun failedDeliveryDropsOnlyTheFailedSubscription() {
        var balance = 10
        val registry = Placeholders<String>().provider("coins") { _, _ -> balance }
        val live = Playback(registry)
        val coins = placeholder("coins")
        val field = Content { _, inputs -> AnimationFrame(inputs.display(coins)!!, null) }
        val output = mutableListOf<String>()
        live.watch("Alice", field) { check(it.text == "10") }
        live.watch("Alice", field) { output.add(it.text) }
        balance++
        kotlin.test.assertFailsWith<IllegalStateException> { live.changed("Alice", Request("coins")) }
        balance++
        live.changed("Alice", Request("coins"))
        assertEquals(listOf("10", "11", "12"), output)
    }
}
