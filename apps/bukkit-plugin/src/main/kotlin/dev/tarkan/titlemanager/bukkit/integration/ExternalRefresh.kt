package dev.tarkan.titlemanager.bukkit.integration

import dev.tarkan.titlemanager.bukkit.concurrency.HudDeadlines
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch

/** Each collection owns one player's field. Cancellation drops the timer and its values. */
internal class ExternalRefresh(
    private val intervals: Map<String, Long>,
    private val now: () -> Long,
    private val deadlines: HudDeadlines
) {
    companion object {
        val token = Regex("%\\{(?:balance|group)}|%[^%_\\s]+_[^%]*%")
    }

    // Only the collector reads or writes text. Resolving there lets the provider
    // and delivery use the same server turn, including the first frame.
    class Value(now: Long, val interval: Long) {
        val due = now + interval
        var text: String? = null
    }

    class Frame(private val text: String, private val values: Map<String, Value> = emptyMap()) {
        private var expanded = text.takeIf { values.isEmpty() }
        val needsLookup get() = expanded == null && values.values.any { it.text == null }

        // A trailing debounce can otherwise postpone every update indefinitely.
        fun mustFlush(debounce: Long) = needsLookup && values.values.any { it.interval <= debounce }

        fun expand(lookup: (String) -> String): String {
            expanded?.let { return it }
            return token.replace(text) { match ->
                val value = values.getValue(match.value)
                value.text ?: lookup(match.value).also { value.text = it }
            }.also { expanded = it }
        }
    }

    fun frames(upstream: Flow<String>): Flow<Frame> = channelFlow {
        val cache = linkedMapOf<String, Value>()
        var refresh: Job? = null
        upstream.collect { frame ->
            refresh?.cancelAndJoin()
            if ('%' !in frame || !token.containsMatchIn(frame)) {
                refresh = null
                send(Frame(frame))
                return@collect
            }

            val keys = token.findAll(frame).map { it.value }.toSet()
            refresh = launch {
                while (true) {
                    val time = now()
                    val values = keys.associateWith { key ->
                        val current = cache.remove(key)?.takeIf { it.due > time }
                        val value = current ?: Value(time, intervals[key] ?: 1000)
                        cache[key] = value
                        value
                    }
                    // Retain a small window for tokens that disappear between animation frames.
                    while (cache.size > maxOf(32, keys.size)) cache.remove(cache.keys.first())
                    send(Frame(frame, values))
                    deadlines.await(maxOf(now() + 1, values.values.minOf { it.due }))
                }
            }
        }
    }
}
