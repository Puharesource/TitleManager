@file:JvmName("Animations")

package dev.tarkan.titlemanager.engine.animation

import dev.tarkan.titlemanager.engine.text.RichText
import kotlin.jvm.JvmName

/** Reveal literal text, including any apparent markup. */
fun typewriter(text: String, stepMillis: Long): AnimationDefinition = typewriter(RichText(text), stepMillis)

/** Reveal one whole grapheme or inline element per step, then keep the complete text visible. */
fun typewriter(content: RichText, stepMillis: Long): AnimationDefinition {
    require(stepMillis > 0) { "A typewriter step must be positive." }
    return AnimationDefinition {
        val units = content.graphemes()
        val complete = AnimationFrame(content, null)
        PreparedAnimation { elapsedMillis ->
            require(elapsedMillis >= 0) { "Elapsed time must be nonnegative." }
            val count = elapsedMillis / stepMillis
            if (count >= units.size) {
                complete
            } else {
                val prefix = RichText(children = units.subList(0, count.toInt()))
                AnimationFrame(prefix, stepMillis - elapsedMillis % stepMillis)
            }
        }
    }
}
