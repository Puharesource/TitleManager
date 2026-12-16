package dev.tarkan.titlemanager.animation

import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholder
import dev.tarkan.titlemanager.time.TimedItem
import dev.tarkan.titlemanager.time.Timing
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

internal suspend fun <T> Any?.resolveVariables(read: () -> T): T =
    if (this is VariableReader) readVariables(read) else read()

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
 * @property unprocessedData Optional data to be processed and passed to the placeholder.
 */
class VariablePlaceholderAnimation<TContext>(
    private val placeholder: VariablePlaceholder<TContext, String>,
    internal val timing: Timing,
    private val unprocessedData: String?
) : TimelineAnimation<TContext, String> {
    override fun flowWithTimings(context: TContext, isInfinite: Boolean): Flow<TimedItem<String>> {
        if (!isInfinite) return super.flowWithTimings(context, false)
        return flow {
            val updates = currentCoroutineContext()[VariableUpdates]?.updates(placeholder.id, unprocessedData)
            if (updates == null) emitAll(super.flowWithTimings(context, true))
            else updates.collect { emit(TimedItem(Timing.never, it)) }
        }
    }

    override fun singleIterationFlowWithTimings(context: TContext, isInfinite: Boolean) = flow {
        val frame = context.resolveVariables { singleIterationFramesWithTimings(context, isInfinite).single() }
        emit(frame)
        delay(frame.timing.totalMilliseconds.toLong())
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
    override fun singleIterationFramesWithTimings(context: TContext, isInfinite: Boolean): List<TimedItem<String>> {
        val compiledVariablePlaceholder = placeholder.compile(unprocessedData)
        val currentTiming: Timing = if (isInfinite) {
            Timing.createWithDurationUnit(0u, placeholder.cacheTime, 0u, placeholder.durationUnit)
        } else {
            timing
        }


        return listOf(TimedItem(currentTiming, compiledVariablePlaceholder.replace(context)))
    }

    override fun singleIterationTimeline(context: TContext, isInfinite: Boolean): AnimationTimeline<String> =
        AnimationTimeline.fromTimedItems(singleIterationFramesWithTimings(context, isInfinite), isInfinite)
}