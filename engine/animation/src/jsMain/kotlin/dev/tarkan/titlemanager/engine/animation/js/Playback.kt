@file:OptIn(ExperimentalJsExport::class)

package dev.tarkan.titlemanager.engine.animation.js

import dev.tarkan.titlemanager.engine.animation.AnimationDefinition
import dev.tarkan.titlemanager.engine.animation.AnimationEffect
import dev.tarkan.titlemanager.engine.animation.AnimationFrame
import dev.tarkan.titlemanager.engine.animation.AnimationInstance
import dev.tarkan.titlemanager.engine.animation.ExtensionPoint
import dev.tarkan.titlemanager.engine.animation.PreparedAnimation
import dev.tarkan.titlemanager.engine.text.RichStyle
import dev.tarkan.titlemanager.engine.text.RichText
import dev.tarkan.titlemanager.engine.animation.AnimationEngine as Engine
import dev.tarkan.titlemanager.engine.animation.gradient as defineGradient
import dev.tarkan.titlemanager.engine.animation.marquee as defineMarquee
import dev.tarkan.titlemanager.engine.animation.shine as defineShine
import dev.tarkan.titlemanager.engine.animation.typewriter as defineTypewriter

private fun Double.millis(): Long {
    require(js("Number").isSafeInteger(this) as Boolean) { "Use safe integer milliseconds." }
    return toLong()
}

@JsExport
fun typewriter(content: RichText, stepMillis: Double): Animation = Animation(defineTypewriter(content, stepMillis.millis()))

@JsExport
fun marquee(content: RichText, stepMillis: Double, width: Double): Animation {
    require(width == width.toInt().toDouble()) { "Use a whole 32-bit width." }
    return Animation(defineMarquee(content, stepMillis.millis(), width.toInt()))
}

@JsExport
fun shine(content: RichText, stepMillis: Double, base: RichStyle, highlight: RichStyle): Animation = Animation(defineShine(content, stepMillis.millis(), base, highlight))

@JsExport
fun gradient(content: RichText, stepMillis: Double, colors: Array<String>): Animation = Animation(defineGradient(content, stepMillis.millis(), colors))

@JsExport
class Animation @JsExport.Ignore constructor(private val definition: AnimationDefinition) {
    /** Prepare immediately. This same animation can be reused for subsequent runs. */
    fun prepare(): Animation {
        definition.prepare()
        return this
    }

    fun frameAt(elapsedMillis: Double): Frame = Frame(definition.frameAt(elapsedMillis.millis()))

    fun startAt(startMillis: Double): Playback = Playback(definition.startAt(startMillis.millis()))
}

@JsExport
class Playback internal constructor(private val instance: AnimationInstance) {
    fun frameAt(nowMillis: Double): Frame = Frame(instance.frameAt(nowMillis.millis()))

    fun close() = instance.close()
}

@JsExport
class Frame(val content: RichText, val remainingMillis: Double?) {
    internal constructor(frame: AnimationFrame) : this(frame.content, frame.remainingMillis?.toDouble())
}

/** Register effects for explicit sampling on a browser or Node clock. */
@JsExport
class AnimationEngine {
    @JsExport.Ignore
    val engine = Engine()

    fun owner(): AnimationOwner = AnimationOwner(engine.owner())

    fun define(name: String, content: RichText, stepMillis: Double): Animation = Animation(engine.define(name, content, stepMillis.millis()))

    fun <T : Any> find(point: ExtensionPoint<T>, name: String): T? = engine.find(point, name)

    fun close() = engine.close()
}

@JsExport
class AnimationOwner internal constructor(private val owner: Engine.Owner) {
    fun effect(
        id: String,
        prepare: (RichText, Double) -> (Double) -> Frame,
        aliases: Array<String> = emptyArray(),
    ) {
        val effect = AnimationEffect { content, step ->
            AnimationDefinition {
                val sample = prepare(content, step.toDouble())
                PreparedAnimation { elapsed ->
                    val frame = sample(elapsed.toDouble())
                    AnimationFrame(frame.content, frame.remainingMillis?.millis())
                }
            }
        }
        owner.effect(id, effect, *aliases)
    }

    fun <T : Any> register(point: ExtensionPoint<T>, id: String, provider: T, aliases: Array<String> = emptyArray()) {
        owner.register(point, id, provider, *aliases)
    }

    fun close() = owner.close()
}
