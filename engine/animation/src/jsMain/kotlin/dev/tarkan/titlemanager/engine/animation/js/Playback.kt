@file:OptIn(ExperimentalJsExport::class)

package dev.tarkan.titlemanager.engine.animation.js

import dev.tarkan.titlemanager.engine.animation.AnimationDefinition
import dev.tarkan.titlemanager.engine.animation.AnimationFrame
import dev.tarkan.titlemanager.engine.animation.AnimationInstance
import dev.tarkan.titlemanager.engine.text.RichText
import dev.tarkan.titlemanager.engine.animation.typewriter as defineTypewriter

private fun Double.millis(): Long {
    require(js("Number").isSafeInteger(this) as Boolean) { "Use safe integer milliseconds." }
    return toLong()
}

@JsExport
fun typewriter(content: RichText, stepMillis: Double): Animation = Animation(defineTypewriter(content, stepMillis.millis()))

@JsExport
class Animation internal constructor(private val definition: AnimationDefinition) {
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
class Frame internal constructor(frame: AnimationFrame) {
    val content = frame.content
    val remainingMillis = frame.remainingMillis?.toDouble()
}
