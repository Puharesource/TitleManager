package dev.tarkan.titlemanager.animation

import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholder
import dev.tarkan.titlemanager.time.TimedItem
import dev.tarkan.titlemanager.time.Timing
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/** Read unbound variables on the owning thread, including variables inside an animation file. */
interface VariableReader {
    suspend fun <T> readVariables(read: () -> T): T
}

internal suspend fun <T> Any?.resolveVariables(usesContext: Boolean, read: () -> T): T = if (usesContext && this is VariableReader) readVariables(read) else read()

/** Read direct message variables once. File animations keep their own per-frame lookups. */
fun <C> Animation<C, String>.snapshotVariables(context: C): Animation<C, String> {
    if (this !is CombinedAnimation) return this
    return CombinedAnimation(
        animations.map { part ->
            if (part is VariablePlaceholderAnimation && part.usesContext) {
                StaticAnimation(part.singleIterationFramesWithTimings(context))
            } else {
                part
            }
        },
    )
}

/** Bind live values to one display session without putting the player in a shared animation. */
abstract class VariableUpdates : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<VariableUpdates>
    abstract fun updates(id: String, data: String?): Flow<String>?
}

/**
 * Represents an animation that uses a variable placeholder to generate dynamic content
 * based on the provided context.
 *
 * @param TContext The type of context required for evaluating the variable placeholder.
 * @property placeholder The placeholder used to dynamically generate content.
 * @property timing The timing configuration for the animation when not running infinitely.
 * @property replace Compiled replacement, evaluated for each frame.
 */
class VariablePlaceholderAnimation<TContext>(
    private val placeholder: VariablePlaceholder<TContext, String>,
    internal val timing: Timing,
    private val unprocessedData: String?,
    private val useSharedValue: Boolean,
    private val replace: (TContext) -> String,
) : VariableAnimation<TContext, String>(placeholder, timing, replace) {
    constructor(placeholder: VariablePlaceholder<TContext, String>, timing: Timing, replace: (TContext) -> String) :
        this(placeholder, timing, null, false, replace)

    constructor(placeholder: VariablePlaceholder<TContext, String>, timing: Timing, unprocessedData: String?) :
        this(placeholder, timing, unprocessedData, true, placeholder.compile(unprocessedData)::replace)

    internal val usesContext get() = placeholder.usesContext

    override fun flowWithTimings(context: TContext, isInfinite: Boolean): Flow<TimedItem<String>> {
        if (!isInfinite) return super.flowWithTimings(context, false)
        return flow {
            val inputs = currentCoroutineContext()[VariableUpdates]
            if (inputs != null && !usesContext) {
                // A persistent field may expand to an external token. The downstream
                // provider owns its refresh, so keep this input alive without a timer.
                emit(TimedItem(Timing.never, replace(context)))
                awaitCancellation()
            }
            val updates = if (useSharedValue) inputs?.updates(placeholder.id, unprocessedData) else null
            if (updates == null) {
                emitAll(super.flowWithTimings(context, true))
            } else {
                updates.collect { emit(TimedItem(Timing.never, it)) }
            }
        }
    }
}

open class VariableAnimation<TContext, TItem>(
    private val placeholder: VariablePlaceholder<TContext, String>,
    private val timing: Timing,
    private val replace: (TContext) -> TItem,
) : TimelineAnimation<TContext, TItem> {
    override val refreshWhileVisible = placeholder.refreshWhileVisible

    override fun singleIterationFlowWithTimings(context: TContext, isInfinite: Boolean) = flow {
        val clock = context as? PlaybackClock
        val start = clock?.elapsedMilliseconds()
        val frame = context.resolveVariables(placeholder.usesContext) {
            singleIterationFramesWithTimings(context, isInfinite).single()
        }
        emit(frame)
        val spent = if (start == null) 0L else clock.elapsedMilliseconds() - start
        delay((frame.timing.totalMilliseconds.toLong() - spent).coerceAtLeast(0))
    }

    /**
     * Generates a flow that emits a dynamically generated string based on the placeholder
     * and context, along with the timing configuration.
     *
     * @param context The context required to evaluate the placeholder.
     * @param isInfinite If `true`, the animation will continue emitting dynamically generated
     *                   content indefinitely, using the placeholder's cache time for timing.
     * @return A flow of [TimedItem]s where each item contains the dynamically generated string
     *         and its associated timing configuration.
     */
    override fun singleIterationFramesWithTimings(context: TContext, isInfinite: Boolean): List<TimedItem<TItem>> {
        val currentTiming: Timing = if (isInfinite) {
            Timing.createWithDurationUnit(0u, placeholder.cacheTime, 0u, placeholder.durationUnit)
        } else {
            timing
        }

        return listOf(TimedItem(currentTiming, replace(context)))
    }

    override fun singleIterationRenderers(context: TContext, loop: Boolean): List<TimedItem<() -> TItem>> = listOf(TimedItem(timing) { replace(context) })

    override fun singleIterationTimeline(context: TContext, isInfinite: Boolean): AnimationTimeline<TItem> = AnimationTimeline.fromTimedItems(singleIterationFramesWithTimings(context, isInfinite), isInfinite)
}
