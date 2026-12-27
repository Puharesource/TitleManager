@file:OptIn(ExperimentalJsExport::class)

package dev.tarkan.titlemanager.engine.playback

import dev.tarkan.titlemanager.engine.animation.AnimationFrame
import dev.tarkan.titlemanager.engine.placeholder.BrowserPlaceholders
import dev.tarkan.titlemanager.engine.placeholder.Evaluation
import dev.tarkan.titlemanager.engine.placeholder.Request
import dev.tarkan.titlemanager.engine.text.RichText

private fun Double.millis(): Long {
    require(js("Number").isSafeInteger(this) as Boolean) { "Use safe integer milliseconds." }
    return toLong()
}

@JsExport
external interface Sample {
    val content: RichText
    val remainingMillis: Double?
}

@JsExport
@JsName("Content")
class BrowserContent(val frameAt: (Double, Evaluation) -> Sample) {
    @JsExport.Ignore
    val definition = Content { time, inputs ->
        val sample = frameAt(time.toDouble(), inputs)
        AnimationFrame(sample.content, sample.remainingMillis?.millis())
    }
}

@JsExport
class Subscription internal constructor(private val watch: AutoCloseable) {
    fun close() = watch.close()
}

@JsExport
class ReactivePlayback<C : Any>(registry: BrowserPlaceholders<C>, freshness: (C, Request) -> Double?) {
    @JsExport.Ignore
    val playback = Playback(registry.registry) { recipient, request -> freshness(recipient, request)?.millis() }

    val nextWakeMillis: Double? get() = playback.nextWakeMillis?.toDouble()

    fun watch(recipient: C, content: BrowserContent, observer: (RichText) -> Unit): Subscription = Subscription(playback.watch(recipient, content.definition, observer))

    fun changed(recipient: C, request: Request) = playback.changed(recipient, request)

    fun advanceTo(nowMillis: Double) = playback.advanceTo(nowMillis.millis())

    fun disconnect(recipient: C) = playback.disconnect(recipient)
}
