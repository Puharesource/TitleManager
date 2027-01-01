package dev.tarkan.titlemanager.bukkit.integration

import dev.tarkan.titlemanager.bukkit.concurrency.HudDeadlines
import dev.tarkan.titlemanager.bukkit.plugin.PlaceholderValue
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.ExternalLookupCosts
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch

/** One player's display session. Cancellation drops the timers and their values. */
internal class ExternalRefresh(
    private val intervals: Map<String, TitleManagerDuration>,
    private val now: () -> Long,
    private val deadlines: HudDeadlines,
    private val polls: ExternalPolls,
) {
    companion object {
        val token = Regex("%\\{(?:balance|group)}|" + externalTokens.pattern)
    }

    class Value(now: Long, val interval: Long) {
        val due = now + interval

        // Only Bukkit resolves a token. Other fields can reuse the immutable result.
        @Volatile var text: String? = null
    }

    /** Sampled fields are already on Bukkit's thread. Retain requests only for this display. */
    inner class Window(private val tick: () -> Long, private val overridesOnly: Boolean = false, private val lookup: (String) -> PlaceholderValue) {
        private val values = linkedMapOf<String, Sample>()

        fun resolve(key: String) = value(key).display

        fun value(key: String): PlaceholderValue {
            val interval = intervals[key]
            if (interval == null && overridesOnly) return lookup(key)
            val time = if (interval?.clock == TitleManagerDuration.Clock.TICKS) tick() else now()
            values[key]?.let { if (time < it.due) return it.value }
            if (values.size >= 64 && key !in values) values.remove(values.keys.first())
            return lookup(key).also { values[key] = Sample(time + (interval?.quantity ?: 1000), it) }
        }
    }

    private class Sample(val due: Long, val value: PlaceholderValue)

    // Only coalesce identical tokens due at the same instant in this application.
    // Keep at most one group, even when animations introduce new parameters.
    private var lastTime = Long.MIN_VALUE
    private var group: MutableMap<String, Value>? = null

    @Synchronized
    private fun request(time: Long, key: String): Value {
        val requests = group ?: mutableMapOf<String, Value>().also { group = it }
        if (time != lastTime) {
            requests.clear()
            lastTime = time
        }
        requests[key]?.let { return it }
        return Value(time, intervals[key]?.quantity ?: 1000).also {
            if (requests.size < 64) requests[key] = it
        }
    }

    // Compile token boundaries and diagnostic labels once on the worker.
    class Part(val start: Int, val end: Int, val key: String) {
        val provider = ExternalLookupCosts.providerName(key)
        var previous: String? = null
    }

    class Template(val text: String, val parts: List<Part>) {
        // Only this field's collector touches the previous values and expansion.
        private var previous: String? = null

        fun expand(values: Array<Value>, lookup: (String, String) -> String): String {
            var changed = false
            for (i in values.indices) {
                val value = values[i]
                val part = parts[i]
                val result = value.text ?: lookup(part.key, part.provider).also { value.text = it }
                if (part.previous != result) {
                    changed = true
                    part.previous = result
                }
            }
            if (!changed) return checkNotNull(previous)
            val first = parts.first()
            val expanded = if (first.start == 0 && first.end == text.length) {
                checkNotNull(first.previous).legacyInsertion()
            } else {
                buildString {
                    var cursor = 0
                    for (part in parts) {
                        append(text, cursor, part.start)
                        append(checkNotNull(part.previous).legacyInsertion())
                        cursor = part.end
                    }
                    append(text, cursor, text.length)
                }
            }
            previous = expanded
            return expanded
        }
    }

    class Frame private constructor(
        private var expanded: String?,
        private val template: Template?,
        private val values: Array<Value>,
    ) {
        private companion object {
            val none = emptyArray<Value>()
        }

        constructor(text: String) : this(text, null, none)
        constructor(template: Template, values: Array<Value>) : this(null, template, values)

        val needsLookup get() = expanded == null && values.any { it.text == null }

        // A trailing debounce can otherwise postpone every update indefinitely.
        fun mustFlush(debounce: Long) = expanded == null && values.any { it.interval <= debounce }

        fun expand(lookup: (String, String) -> String): String = expanded ?: checkNotNull(template).expand(values, lookup).also { expanded = it }
    }

    fun frames(upstream: Flow<String>): Flow<Frame> = channelFlow {
        val cache = linkedMapOf<String, Value>()
        var refresh: Job? = null
        upstream.collect { frame ->
            refresh?.cancelAndJoin()
            val parts = if ('%' !in frame) {
                emptyList()
            } else {
                token.findAll(frame).map {
                    Part(it.range.first, it.range.last + 1, it.value)
                }.toList()
            }
            if (parts.isEmpty()) {
                refresh = null
                send(Frame(frame))
                return@collect
            }

            val template = Template(frame, parts)
            val single = parts.first().takeIf { first -> parts.all { it.key == first.key } }
            refresh = launch {
                var previous: Value? = null
                while (true) {
                    val time = now()
                    val values = Array(parts.size) { i ->
                        val key = parts[i].key
                        val current = cache.remove(key)?.takeIf { it.due > time }
                        val value = current ?: request(time, key)
                        cache[key] = value
                        value
                    }
                    // Retain a small window for tokens that disappear between animation frames.
                    while (cache.size > maxOf(32, parts.size)) cache.remove(cache.keys.first())
                    // A single provider can be sampled before debounce. Keep a field
                    // with multiple inputs together on the same Bukkit turn.
                    if (single != null && previous != null) {
                        val response = values[0].text ?: polls.refresh(single.key, single.provider, previous.due)
                        values[0].text = response
                        if (previous.text != response) send(Frame(template, values))
                    } else {
                        send(Frame(template, values))
                    }
                    previous = values[0]
                    deadlines.await(maxOf(now() + 1, values.minOf { it.due }))
                }
            }
        }
    }
}
