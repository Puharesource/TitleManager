package dev.tarkan.titlemanager.engine.animation

import dev.tarkan.titlemanager.engine.text.RichText
import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport

/** Describe an effect once per Definition. The returned timeline must support independent seeks. */
fun interface AnimationEffect {
    fun create(content: RichText, stepMillis: Long): AnimationDefinition
}

/** An open provider category. Share the same key instance between registration and lookup. */
@OptIn(ExperimentalJsExport::class)
@JsExport
class ExtensionPoint<T : Any>

/** One application or preview. Serialize calls including provider callbacks and shutdown. */
class AnimationEngine(private var scheduler: AnimationScheduler?) : AutoCloseable {
    constructor() : this(null)

    companion object {
        /** Match the entire setting key. Short aliases are never qualified identifiers. */
        const val IDENTIFIER_PATTERN = "[a-zA-Z0-9._-]+:[a-zA-Z0-9._-]+"
    }

    private val runs = mutableSetOf<Run>()
    private val effects = ExtensionPoint<AnimationEffect>()
    private val providers = mutableMapOf<ExtensionPoint<*>, MutableMap<String, Entry<*>>>()
    private var closed = false

    private class Entry<T : Any>(val owner: Owner, val provider: T)

    init {
        owner().effect("titlemanager:typewriter", AnimationEffect(::typewriter), "typewriter")
    }

    /** Create an independent lifetime even when two callers use the same namespace. */
    fun owner(): Owner {
        checkOpen()
        return Owner()
    }

    /** Look up an exact identifier or explicit alias. Never search across namespaces. */
    fun <T : Any> find(point: ExtensionPoint<T>, name: String): T? = entry(point, name)?.provider

    /** Snapshot of canonical identifiers for discovery and completion. Excludes short aliases. */
    fun identifiers(point: ExtensionPoint<*>): Set<String> {
        checkOpen()
        return providers[point]?.keys.orEmpty().filterTo(mutableSetOf()) { ':' in it }
    }

    private fun <T : Any> entry(point: ExtensionPoint<T>, name: String): Entry<T>? {
        checkOpen()
        // Only register can populate this table, using the same invariant key for insertion.
        @Suppress("UNCHECKED_CAST")
        return providers[point]?.get(name.lowercase()) as Entry<T>?
    }

    fun effect(name: String): AnimationEffect? = find(effects, name)

    private fun requireEffect(name: String, stepMillis: Long): Entry<AnimationEffect> {
        require(stepMillis > 0) { "A step must be positive." }
        return requireNotNull(entry(effects, name)) { "Unknown effect '$name'." }
    }

    fun define(name: String, content: RichText, stepMillis: Long): AnimationDefinition = requireEffect(name, stepMillis).provider.create(content, stepMillis)

    /** Display immediately at the host's current [startMillis], then only at frame deadlines. */
    fun play(name: String, content: RichText, stepMillis: Long, startMillis: Long, sink: FrameSink): AutoCloseable {
        checkOpen()
        checkNotNull(scheduler) { "Playback requires a scheduler." }
        val effect = requireEffect(name, stepMillis)
        val instance = effect.provider.create(content, stepMillis).startAt(startMillis)
        check(entry(effects, name) === effect) { "Effect '$name' was removed during preparation." }
        val run = Run(effect.owner, instance, sink)
        runs.add(run)
        run.resume(startMillis)
        return run.handle
    }

    // A caller can keep a completed handle without retaining its preview, provider or display.
    private class Handle(var active: AutoCloseable?) : AutoCloseable {
        override fun close() {
            active?.close()
        }
    }

    private inner class Run(val owner: Owner, val instance: AnimationInstance, val sink: FrameSink) :
        AnimationWake,
        AutoCloseable {
        val handle = Handle(this)
        private var pending: AutoCloseable? = null

        override fun resume(nowMillis: Long) {
            if (handle.active == null) return
            pending = null
            try {
                val frame = instance.frameAt(nowMillis)
                if (handle.active == null) return
                sink.display(frame.content)
                if (handle.active == null) return
                val delay = frame.remainingMillis
                if (delay == null || delay > Long.MAX_VALUE - nowMillis) return close()
                pending = checkNotNull(scheduler).schedule(nowMillis + delay, this)
            } catch (failure: Throwable) {
                close()
                throw failure
            }
        }

        override fun close() {
            if (handle.active == null) return
            handle.active = null
            runs.remove(this)
            instance.close()
            pending?.close()
        }
    }

    /** Closing revokes all names together. Caller-held Definitions remain caller-owned. */
    inner class Owner internal constructor() : AutoCloseable {
        private var released = false

        fun effect(id: String, effect: AnimationEffect, vararg aliases: String) {
            register(effects, id, effect, *aliases)
        }

        /** Register one qualified id plus optional short aliases, atomically and case-insensitively. */
        fun <T : Any> register(point: ExtensionPoint<T>, id: String, provider: T, vararg aliases: String) {
            checkOpen()
            check(!released) { "Owner is closed." }
            require(qualified.matches(id)) { "Use namespace:name for '$id'." }
            require(aliases.all(short::matches)) { "Use unqualified aliases." }
            val names = (listOf(id) + aliases).map { it.lowercase() }
            require(names.distinct().size == names.size) { "Repeated alias for '$id'." }
            val table = providers.getOrPut(point) { mutableMapOf() }
            for (name in names) require(name !in table) { "Name '$name' is already registered." }
            val entry = Entry(this, provider)
            for (name in names) table[name] = entry
        }

        override fun close() {
            if (released) return
            released = true
            for (table in providers.values) table.values.removeAll { it.owner === this }
            providers.values.removeAll { it.isEmpty() }
            runs.filter { it.owner === this }.forEachIsolated { it.close() }
        }
    }

    private fun checkOpen() = check(!closed) { "Engine is closed." }

    override fun close() {
        closed = true
        providers.clear()
        scheduler = null
        runs.toList().forEachIsolated { it.close() }
    }
}

private val short = Regex("[a-zA-Z0-9._-]+")
private val qualified = Regex(AnimationEngine.IDENTIFIER_PATTERN)
