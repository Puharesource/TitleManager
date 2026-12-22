package dev.tarkan.titlemanager.engine.playback

import dev.tarkan.titlemanager.engine.animation.AnimationFrame
import dev.tarkan.titlemanager.engine.placeholder.Evaluation
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.engine.placeholder.Provider
import dev.tarkan.titlemanager.engine.placeholder.Request
import dev.tarkan.titlemanager.engine.text.RichText

/** One independently refreshed field. Use only the supplied time and inputs. */
fun interface Content {
    fun frameAt(elapsedMillis: Long, inputs: Evaluation): AnimationFrame
}

fun interface Observer {
    fun display(content: RichText)
}

/** Positive time to the next provider read, or null to rely on change notifications alone. */
fun interface Freshness<C : Any> {
    fun intervalMillis(recipient: C, request: Request): Long?
}

/**
 * Host-driven playback on a single nondecreasing clock, initially zero. Serialize calls on the
 * thread required by the providers. Do not reenter playback from a callback. Recipients are
 * stable keys for individual connections. Provider values must be immutable and comparable.
 */
class Playback<C : Any>(private val registry: Placeholders<C>, private val freshness: Freshness<C>) {
    constructor(registry: Placeholders<C>) : this(registry, Freshness { _, _ -> null })

    private val viewers = mutableMapOf<C, MutableSet<Watch>>()
    private val sources = mutableMapOf<Pair<C, Request>, Source>()
    private val timelines = mutableMapOf<Pair<Content, Long>, Timeline>()
    private val timed = mutableSetOf<Watch>()
    private val external = mutableSetOf<Source>()
    private var now = 0L

    /** Next absolute host time to call [advanceTo], or null if only notifications can change the output. */
    val nextWakeMillis: Long?
        get() {
            if (timed.isEmpty() && external.isEmpty()) return null
            val frame = timed.minOfOrNull { checkNotNull(it.due) }
            val lookup = external.minOfOrNull { checkNotNull(it.due) }
            return minOf(frame ?: Long.MAX_VALUE, lookup ?: Long.MAX_VALUE)
        }

    /** Start at the current clock. Display immediately, then only when the structured value changes. */
    fun watch(recipient: C, content: Content, observer: Observer): AutoCloseable {
        val key = content to now
        val timeline = timelines.getOrPut(key) { Timeline() }
        timeline.users++
        val watch = Watch(recipient, key, timeline, observer)
        viewers.getOrPut(recipient) { mutableSetOf() }.add(watch)
        watch.render()
        return watch.handle
    }

    /** Release every currently active field and lookup for this recipient. */
    fun disconnect(recipient: C) {
        viewers[recipient]?.toList()?.forEach { it.close() }
    }

    /** Reread one provider request, using the underlying name and argument after alias resolution. */
    fun changed(recipient: C, request: Request) {
        val source = sources[recipient to request] ?: return
        if (source.refresh()) deliver(source.subscribers.toList())
    }

    /** Sample overdue inputs once before rendering due frames. Intermediate frames are skipped. */
    fun advanceTo(nowMillis: Long) {
        require(nowMillis >= now)
        now = nowMillis
        if (timed.isEmpty() && external.isEmpty()) return
        if (external.isEmpty()) return deliver(timed.filter { checkNotNull(it.due) <= now })
        val pending = timed.filterTo(mutableSetOf()) { checkNotNull(it.due) <= now }
        val errors = Errors()
        for (source in external.filter { checkNotNull(it.due) <= now }) {
            errors.attempt {
                if (source.refresh()) pending.addAll(source.subscribers)
            }
        }
        deliver(pending, errors)
    }

    private fun deliver(pending: Collection<Watch>, errors: Errors = Errors()) {
        for (watch in pending) errors.attempt { watch.render() }
        errors.failure?.let { throw it }
    }

    // One observer may fail after shared inputs have changed. Finish the other fields before propagating.
    private class Errors {
        var failure: Exception? = null

        inline fun attempt(operation: () -> Unit) {
            try {
                operation()
            } catch (error: Exception) {
                val first = failure
                if (first == null) failure = error else first.addSuppressed(error)
            }
        }
    }

    private fun deadline(delay: Long?) = delay?.takeIf { it <= Long.MAX_VALUE - now }?.plus(now)

    private inner class Source(val key: Pair<C, Request>, val provider: Provider<C>?) {
        val subscribers = mutableSetOf<Watch>()
        var due: Long? = null
        var value: Any? = null

        fun refresh(): Boolean {
            val (recipient, request) = key
            val interval = freshness.intervalMillis(recipient, request)
            require(interval == null || interval > 0) { "A refresh interval must be positive." }
            val next = provider?.provide(recipient, request.argument)
            due = deadline(interval)
            if (due == null) external.remove(this) else external.add(this)
            val changed = next != value
            value = next
            return changed
        }

        fun release(watch: Watch) {
            subscribers.remove(watch)
            if (subscribers.isEmpty()) {
                external.remove(this)
                sources.remove(key)
            }
        }
    }

    private class Handle(var active: AutoCloseable?) : AutoCloseable {
        override fun close() {
            active?.close()
        }
    }

    private class Timeline {
        var users = 0
        var sampleTime = -1L
        var sample: AnimationFrame? = null
    }

    private inner class Watch(
        val recipient: C,
        val key: Pair<Content, Long>,
        val timeline: Timeline,
        val observer: Observer,
    ) : AutoCloseable {
        var dependencies: Set<Source> = emptySet()
        var due: Long? = null
        val handle = Handle(this)
        var previous: RichText? = null

        fun render() {
            if (handle.active == null) return
            val old = dependencies
            dependencies = emptySet()
            try {
                val frame = sample()
                due = deadline(frame.remainingMillis)
                if (due == null) timed.remove(this) else timed.add(this)
                if (previous != frame.content) {
                    previous = frame.content
                    observer.display(frame.content)
                }
            } catch (error: Throwable) {
                close()
                throw error
            } finally {
                for (source in old) if (source !in dependencies) source.release(this)
            }
        }

        private fun sample(): AnimationFrame {
            if (timeline.sampleTime == now) return checkNotNull(timeline.sample)
            val current = mutableSetOf<Source>()
            dependencies = current
            val inputs = registry.evaluateWith { request, provider ->
                val input = recipient to request
                val source = sources.getOrPut(input) { Source(input, provider).apply { refresh() } }
                current.add(source)
                source.subscribers.add(this)
                source.value
            }
            val frame = key.first.frameAt(now - key.second, inputs)
            if (dependencies.isEmpty()) {
                timeline.sampleTime = now
                timeline.sample = frame
            }
            return frame
        }

        override fun close() {
            if (handle.active == null) return
            handle.active = null
            val watches = viewers.getValue(recipient)
            watches.remove(this)
            if (watches.isEmpty()) viewers.remove(recipient)
            for (source in dependencies) source.release(this)
            timed.remove(this)
            if (--timeline.users == 0) timelines.remove(key)
        }
    }
}
