@file:OptIn(ExperimentalJsExport::class)

package dev.tarkan.titlemanager.animation

import dev.tarkan.titlemanager.api.NamedGradient
import dev.tarkan.titlemanager.engine.animation.js.Animation
import dev.tarkan.titlemanager.engine.animation.js.AnimationEngine
import dev.tarkan.titlemanager.engine.placeholder.Evaluation
import dev.tarkan.titlemanager.minecraft.expressions.MinecraftGrammar
import dev.tarkan.titlemanager.minecraft.formatting.TextMode

@JsExport
@JsName("MinecraftAnimations")
class BrowserMinecraftAnimations(
    mode: TextMode,
    engine: AnimationEngine = AnimationEngine(),
    maxEffectFrames: Double = DEFAULT_MAX_EFFECT_FRAMES.toDouble(),
) {
    init {
        require(maxEffectFrames == maxEffectFrames.toInt().toDouble()) { "Use a whole number of frames in the Int range." }
    }

    private val animations = MinecraftAnimations(mode, engine.engine, maxEffectFrames.toInt())

    fun gradient(name: String, colors: NamedGradient, precision: Int) = animations.gradient(name, colors, precision)

    fun file(name: String, source: String, qualified: Boolean = false) = animations.file(name, source, grammar(qualified))

    fun compile(source: String, loop: Boolean, inputs: Evaluation? = null, qualified: Boolean = false): Animation = Animation(animations.compile(source, loop, inputs, grammar(qualified)))

    private fun grammar(qualified: Boolean) = if (qualified) MinecraftGrammar.QUALIFIED else MinecraftGrammar.LEGACY
}
