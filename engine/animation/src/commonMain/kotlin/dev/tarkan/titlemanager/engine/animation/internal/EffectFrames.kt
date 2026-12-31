package dev.tarkan.titlemanager.engine.animation.internal

/** Frame coordinates shared with hosts that keep their own styled units and timing metadata. */
object EffectFrames {
    fun marquee(index: Int, width: Int): IntRange = index until index + width

    const val SHINE_WIDTH = 3

    fun shine(index: Int): IntRange = index - SHINE_WIDTH until index

    fun gradient(index: Int, offset: Int, size: Int): Int = (index + offset) % size
}
