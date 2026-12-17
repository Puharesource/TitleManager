package dev.tarkan.titlemanager.animation

import dev.tarkan.titlemanager.animation.TextWriteAnimation.Companion.DEFAULT_DELAY
import dev.tarkan.titlemanager.time.TimedItem
import dev.tarkan.titlemanager.time.Timing

/**
 * Represents an animation that writes a string character by character over time,
 * creating a "text write" effect.
 *
 * @param TContext The type of context required to execute the animation.
 * @property text The text to be gradually written.
 * @property delay The delay (in milliseconds) between each character being written. Defaults to [DEFAULT_DELAY].
 */
class TextWriteAnimation<TContext>(private val text: String, private val delay: Long = DEFAULT_DELAY) :
    TextEffect<TContext> {
    private companion object {
        /**
         * Default delay time between writing each character, measured in milliseconds.
         */
        private const val DEFAULT_DELAY = 1000L
    }

    private val characters = LegacyCharacters(text)

    override fun cycle(): List<TimedItem<String>> {
        if (text.isEmpty()) {
            return emptyList()
        }

        return (0..characters.size).map { i ->
            TimedItem(Timing.createStatic(delay.toUInt()), characters.prefix(i))
        }
    }
}