package dev.tarkan.titlemanager.bukkit.context

import dev.tarkan.titlemanager.animation.FrameSchedule
import dev.tarkan.titlemanager.animation.PersistentAnimation
import dev.tarkan.titlemanager.animation.PlaybackClock
import dev.tarkan.titlemanager.bukkit.concurrency.HudDeadlines
import dev.tarkan.titlemanager.bukkit.extensions.color
import dev.tarkan.titlemanager.bukkit.integration.ExternalRefresh
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.parser.IntermediaryParsedAnimationLine
import dev.tarkan.titlemanager.parser.animation.AnimationParser
import dev.tarkan.titlemanager.time.TimedItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

/** One registry per configuration. An entry holds no player, session, or playback clock. */
internal class SharedAnimationFrames(
    private val plugin: TitleManagerPlugin,
    private val parser: AnimationParser<PlayerContext>
) {
    private val active = ConcurrentHashMap<IntermediaryParsedAnimationLine, Entry>()

    inner class Entry(line: IntermediaryParsedAnimationLine) {
        // Accessed only from compute operations on this line's key.
        var users = 0

        // Compile outside the map lock. Only the first reader does the work.
        val prepared by lazy {
            PersistentAnimation(parser.parseAnimation(line)) { count ->
                plugin.hudObserver?.let { observer -> repeat(count) { observer.frame() } }
            }
        }

        val cycle by lazy {
            prepared.cycle
                ?.takeUnless { frames -> frames.any { ExternalRefresh.token.containsMatchIn(it.item) } }
                ?.let { Cycle(it, plugin) }
        }
    }

    fun acquire(line: IntermediaryParsedAnimationLine, owner: Job): Entry {
        val entry = active.compute(line) { _, existing ->
            (existing ?: Entry(line)).apply { users++ }
        }!!
        owner.invokeOnCompletion {
            active.computeIfPresent(line) { _, current -> current.takeIf { --it.users > 0 } }
        }
        return entry
    }

    class Cycle(frames: List<TimedItem<String>>, private val plugin: TitleManagerPlugin) {
        private val rendered = ConcurrentHashMap<String, String>()
        private val schedule = FrameSchedule(frames)

        inner class Playback(private val clock: PlaybackClock) {
            private val start = clock.elapsedMilliseconds()
            private val delivery = Mutex()
            @Volatile private var sampledAt = Long.MIN_VALUE
            fun current(): String {
                val now = clock.elapsedMilliseconds()
                // If Bukkit sampled the frame during its settling window, the
                // next worker wake must skip it. Requeuing it can phase-lock a
                // two-frame, one-tick loop to just one of its colors.
                if (delivery.isLocked) sampledAt = now
                return render(schedule.current(now - start).item)
            }

            suspend fun deliver(action: suspend () -> Unit) = delivery.withLock { action() }

            fun changes(deadlines: HudDeadlines) = flow {
                var due = start
                while (true) {
                    // A queued Bukkit handoff already samples the current frame.
                    if (delivery.isLocked) delivery.withLock { }
                    else if (sampledAt < due) emit(ExternalRefresh.Frame(schedule.current(clock.elapsedMilliseconds() - start).item))

                    // Include CombinedAnimation's settling time in the same alarm.
                    val elapsed = clock.elapsedMilliseconds() - start
                    due = start + schedule.nextDeadline(elapsed)
                    deadlines.await(due + 10)
                }
            }
        }

        val constant = frames.first().item.takeIf { text -> frames.all { it.item == text } }

        fun render(frame: String): String = rendered.computeIfAbsent(frame) {
            plugin.hudObserver?.render()
            plugin.hudFormatting.adapt(it.color())
        }
    }
}
