package dev.tarkan.titlemanager.animation

import dev.tarkan.titlemanager.animation.TextDeleteAnimation.Companion.DEFAULT_DELAY
import dev.tarkan.titlemanager.time.TimedItem
import dev.tarkan.titlemanager.time.Timing

/**
 * Represents an animation that deletes characters from a given string one by one in reverse order,
 * creating a "text delete" effect.
 *
 * @param TContext The type of context required to execute the animation.
 * @property text The text to be gradually deleted.
 * @property delay The delay (in milliseconds) between each character deletion. Defaults to [DEFAULT_DELAY].
 */
class TextDeleteAnimation<TContext>(private val text: String, private val delay: Long = DEFAULT_DELAY) :
    TextEffect<TContext> {
    private companion object {
        /**
         * Default delay time between each character deletion, measured in milliseconds.
         */
        private const val DEFAULT_DELAY = 1000L
    }

    private val characters = LegacyCharacters(text)

    override fun cycle(): List<TimedItem<String>> {
        if (text.isEmpty()) {
            return emptyList()
        }

        return (characters.size downTo 0).map { i ->
            TimedItem(Timing.createStatic(delay.toUInt()), characters.prefix(i))
        }
    }
}