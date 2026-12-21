package dev.tarkan.titlemanager.engine.animation

import dev.tarkan.titlemanager.engine.text.RichText

/** Current content and the delay to its next change. Null means no further wake-up is needed. */
class AnimationFrame(val content: RichText, val remainingMillis: Long?) {
    init {
        require(remainingMillis == null || remainingMillis > 0) { "A frame delay must be positive." }
    }
}

/** Compile immutable content into a reusable timeline without starting playback. */
fun interface AnimationCompiler {
    fun prepare(): PreparedAnimation
}

/** One immutable description. First use prepares it automatically for all subsequent calls. */
class AnimationDefinition(compiler: AnimationCompiler) {
    private val prepared by lazy { compiler.prepare() }

    fun prepare(): PreparedAnimation = prepared

    fun frameAt(elapsedMillis: Long): AnimationFrame = prepare().frameAt(elapsedMillis)

    fun startAt(startMillis: Long): AnimationInstance = prepare().startAt(startMillis)
}

/** A stateless timeline. Calculate only the requested frame, even when time skips or moves backwards. */
fun interface PreparedAnimation {
    /** Evaluate at a nonnegative offset from the beginning of the timeline. */
    fun frameAt(elapsedMillis: Long): AnimationFrame

    fun startAt(startMillis: Long): AnimationInstance = AnimationInstance(this, startMillis)
}

/** One run on a host clock. Serialize calls to this instance, including [close]. */
class AnimationInstance internal constructor(animation: PreparedAnimation, private val startMillis: Long) : AutoCloseable {
    private var active: PreparedAnimation? = animation

    init {
        require(startMillis >= 0) { "Start time must be nonnegative." }
    }

    /** Seek to any host time at or after [startMillis]. Throws [IllegalStateException] after [close]. */
    fun frameAt(nowMillis: Long): AnimationFrame {
        val animation = checkNotNull(active) { "Animation is closed." }
        require(nowMillis >= startMillis) { "Cannot seek before the start time." }
        return animation.frameAt(nowMillis - startMillis)
    }

    override fun close() {
        active = null
    }
}
