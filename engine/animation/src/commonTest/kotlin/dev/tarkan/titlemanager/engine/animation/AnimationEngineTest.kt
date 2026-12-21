package dev.tarkan.titlemanager.engine.animation

import dev.tarkan.titlemanager.engine.text.RichText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

class AnimationEngineTest {
    @Test
    fun builtInAndExternalEffectsUseTheSameLookupAndPlayback() {
        val engine = AnimationEngine()
        engine.owner().effect("game:typewriter", AnimationEffect { content, step -> typewriter(content, step * 2) })
        fun sample(name: String) = engine.define(name, RichText("Read"), 50).frameAt(100).content.plainText()

        assertEquals("Re", sample("typewriter"))
        assertEquals("Re", sample("titlemanager:typewriter"))
        assertEquals("R", sample("game:typewriter"))
        engine.close()
    }

    @Test
    fun aliasesAreExplicitAndCollisionsRejectTheEntireRegistration() {
        val engine = AnimationEngine()
        val first = engine.owner()
        val original = AnimationEffect(::typewriter)
        first.effect("hud:wave", original, "wave")
        val second = engine.owner()
        val alternate = AnimationEffect { content, _ -> typewriter(content, 10) }
        second.effect("game:wave", alternate)
        for (alias in listOf("Wave", "typewriter", "hud:wave", "other:alias", "bad name")) {
            assertFailsWith<IllegalArgumentException> { second.effect("game:more", alternate, "new", alias) }
            assertNull(engine.effect("new"))
            assertNull(engine.effect("game:more"))
        }
        for (id in listOf("wave", "hud::wave", ":wave", "hud:", "HUD:wave")) {
            assertFailsWith<IllegalArgumentException> { second.effect(id, alternate) }
        }
        assertSame(original, engine.effect("wave"))
        assertSame(original, engine.effect("HUD:Wave"))
        assertSame(alternate, engine.effect("game:wave"))
        engine.close()
    }

    @Test
    fun releaseOnlyRemovesThatOwnersProvidersAndAliases() {
        val engine = AnimationEngine()
        val panels = ExtensionPoint<String>()
        val hud = engine.owner()
        val game = engine.owner()
        hud.effect("hud:name", AnimationEffect(::typewriter), "reveal")
        hud.register(panels, "hud:name", "Quest", "reveal")
        game.register(panels, "game:name", "Score")
        assertEquals("Quest", engine.find(panels, "reveal"))
        assertNull(engine.find(ExtensionPoint<String>(), "reveal"))

        hud.close()
        hud.close()
        assertNull(engine.effect("hud:name"))
        assertNull(engine.effect("reveal"))
        assertNull(engine.find(panels, "hud:name"))
        assertNull(engine.find(panels, "reveal"))
        assertEquals("Score", engine.find(panels, "game:name"))
        assertFailsWith<IllegalStateException> { hud.register(panels, "game:old", "Lost") }
        game.effect("hud:name", AnimationEffect(::typewriter), "reveal")
        hud.close()
        assertEquals("A", engine.define("reveal", RichText("AB"), 10).frameAt(10).content.plainText())

        engine.close()
        engine.close()
        assertFailsWith<IllegalStateException> { engine.owner() }
        assertFailsWith<IllegalStateException> { engine.find(panels, "game:name") }
        assertFailsWith<IllegalStateException> { game.register(panels, "game:new", "Lost") }
    }

    @Test
    fun twoPreviewsBorrowOneSchedulerAndSkipMissedFrames() {
        val clock = ManualAnimationScheduler()
        val left = AnimationEngine(clock)
        val right = AnimationEngine(clock)
        left.owner().effect("demo:wave", AnimationEffect { content, step -> typewriter(content, step * 2) })
        val owner = right.owner()
        owner.effect("demo:wave", AnimationEffect(::typewriter))
        val slow = mutableListOf<String>()
        val fast = mutableListOf<String>()
        left.play("demo:wave", RichText("Castle"), 50, 1000) { slow.add(it.plainText()) }
        right.play("demo:wave", RichText("Castle"), 50, 1000) { fast.add(it.plainText()) }
        assertEquals(2, clock.pendingCount)
        clock.advanceTo(1247)
        assertEquals(listOf("", "Ca"), slow)
        assertEquals(listOf("", "Cast"), fast)
        left.close()
        left.close()
        assertEquals(1, clock.pendingCount)
        clock.advanceTo(1250)
        assertEquals(listOf("", "Cast", "Castl"), fast)
        owner.close()
        assertEquals(0, clock.pendingCount)
        right.play("typewriter", RichText("!"), 50, 1250) { fast.add(it.plainText()) }
        clock.advanceTo(1300)
        assertEquals(0, clock.pendingCount)
        clock.advanceTo(1400)
        assertEquals(listOf("", "Cast", "Castl", "", "!"), fast)
        assertEquals(listOf("", "Ca"), slow)
        right.close()
        right.close()
        var delivered = false
        clock.schedule(1500) { delivered = true }
        clock.advanceTo(1500)
        assertEquals(true, delivered)
    }

    @Test
    fun aFaultyCancellationCannotStrandOtherWorkAtShutdown() {
        val clock = ManualAnimationScheduler()
        val engine = AnimationEngine { deadline, wake ->
            val scheduled = clock.schedule(deadline, wake)
            AutoCloseable {
                scheduled.close()
                error("host cancellation failed")
            }
        }
        repeat(2) { engine.play("typewriter", RichText("Hi"), 1, 0) {} }
        assertFailsWith<IllegalStateException> { engine.close() }
        assertEquals(0, clock.pendingCount)
        engine.close()
    }

    @Test
    fun aFailingPreviewDoesNotPreventTheOtherPreviewFromResuming() {
        val clock = ManualAnimationScheduler()
        val left = AnimationEngine(clock)
        val right = AnimationEngine(clock)
        left.play("typewriter", RichText("!"), 10, 0) { if (it.plainText() == "!") error("failed") }
        var delivered = ""
        right.play("typewriter", RichText("Hi"), 10, 0) { delivered = it.plainText() }
        assertFailsWith<IllegalStateException> { clock.advanceTo(10) }
        assertEquals("H", delivered)
        assertEquals(1, clock.pendingCount)
        left.close()
        right.close()
        assertEquals(0, clock.pendingCount)
    }

    @Test
    fun releaseDuringPreparationCannotStartAnOrphanedRun() {
        val clock = ManualAnimationScheduler()
        val engine = AnimationEngine(clock)
        val owner = engine.owner()
        owner.effect(
            "demo:temporary",
            AnimationEffect { content, step ->
                owner.close()
                typewriter(content, step)
            },
        )
        var delivered = 0
        assertFailsWith<IllegalStateException> {
            engine.play("demo:temporary", RichText("Hi"), 1, 0) { delivered++ }
        }
        assertEquals(0, delivered)
        assertEquals(0, clock.pendingCount)
        engine.close()
    }
}
