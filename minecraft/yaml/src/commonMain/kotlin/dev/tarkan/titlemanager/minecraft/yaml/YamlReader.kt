package dev.tarkan.titlemanager.minecraft.yaml

import dev.tarkan.titlemanager.minecraft.authoring.SidebarSource
import dev.tarkan.titlemanager.minecraft.authoring.SourceException
import dev.tarkan.titlemanager.minecraft.authoring.SourceLocation
import dev.tarkan.titlemanager.minecraft.authoring.SourceValue
import it.krzeminski.snakeyaml.engine.kmp.api.LoadSettings
import it.krzeminski.snakeyaml.engine.kmp.api.lowlevel.Parse
import it.krzeminski.snakeyaml.engine.kmp.events.CollectionStartEvent
import it.krzeminski.snakeyaml.engine.kmp.events.Event
import it.krzeminski.snakeyaml.engine.kmp.events.MappingStartEvent
import it.krzeminski.snakeyaml.engine.kmp.events.NodeEvent
import it.krzeminski.snakeyaml.engine.kmp.events.ScalarEvent
import it.krzeminski.snakeyaml.engine.kmp.events.SequenceStartEvent
import it.krzeminski.snakeyaml.engine.kmp.exceptions.Mark
import it.krzeminski.snakeyaml.engine.kmp.exceptions.MarkedYamlEngineException
import it.krzeminski.snakeyaml.engine.kmp.exceptions.YamlEngineException

object YamlReader {
    fun sidebar(name: String, source: String) = SidebarSource(read(name, source))

    fun read(name: String, source: String): SourceValue = readDocument(name, source) {
        throw SourceException(it, "Unsupported YAML tag")
    }
}

internal fun readDocument(name: String, source: String, onValueTag: (SourceLocation) -> Unit): SourceValue = try {
    Document(name, Parse(LoadSettings()).parse(source).iterator(), onValueTag).read()
} catch (error: MarkedYamlEngineException) {
    throw SourceException(location(name, "", error.problemMark ?: error.contextMark), error.message?.trimEnd() ?: error.problem, error)
} catch (error: YamlEngineException) {
    throw SourceException(location(name, "", null), error.message.orEmpty(), error)
}

private fun location(name: String, path: String, mark: Mark?) = SourceLocation(name, path, mark?.line?.plus(1), mark?.column?.plus(1))

// Bound recursion before constructing nested paths or traversing untrusted documents.
private const val MAX_DEPTH = 256

// Read events before implicit type resolution. A numeric-looking title is still text,
// and only a plain empty scalar, ~ or lowercase null denotes an explicit null.
private class Document(private val name: String, private val events: Iterator<Event>, private val onValueTag: (SourceLocation) -> Unit) {
    private fun Event.at(path: String) = location(name, path, startMark)

    fun read(): SourceValue {
        expect(Event.ID.StreamStart)
        expect(Event.ID.DocumentStart)
        val root = value(events.next(), "", 0)
        expect(Event.ID.DocumentEnd)
        expect(Event.ID.StreamEnd)
        return root
    }

    private fun expect(id: Event.ID) {
        val event = events.next()
        if (event.eventId != id) throw SourceException(event.at(""), "Expected a single YAML document")
    }

    private fun value(event: Event, path: String, depth: Int, merge: Boolean = false): SourceValue {
        val at = event.at(path)
        validate(event, at, depth)
        return when (event) {
            is ScalarEvent -> if (event.plain && (event.value.isEmpty() || event.value == "~" || event.value == "null")) {
                SourceValue.Null(at)
            } else {
                SourceValue.Scalar(at, event.value)
            }

            is SequenceStartEvent -> sequence(at, depth, merge)

            is MappingStartEvent -> mapping(at, depth)

            else -> throw SourceException(at, "Expected a YAML value")
        }
    }

    private fun validate(event: Event, at: SourceLocation, depth: Int) {
        if (depth > MAX_DEPTH) throw SourceException(at, "YAML nesting is too deep")
        if (event is NodeEvent && event.anchor != null) {
            throw SourceException(at, "Parsing anchors and aliases is disabled.")
        }
        if ((event is CollectionStartEvent && event.tag != null) || (event is ScalarEvent && event.tag != null)) {
            if (depth == 0) throw SourceException(at, "Unsupported YAML tag")
            onValueTag(at)
        }
    }

    private fun sequence(at: SourceLocation, depth: Int, merge: Boolean): SourceValue.Sequence {
        val items = mutableListOf<SourceValue>()
        while (true) {
            val child = events.next()
            if (child.eventId == Event.ID.SequenceEnd) break
            items.add(value(child, if (merge) at.path else "${at.path}[${items.size}]", depth + 1))
        }
        return SourceValue.Sequence(at, items)
    }

    private fun propertyName(key: Event, parent: SourceLocation): String {
        if (key !is ScalarEvent || key.tag != null || key.anchor != null || (key.plain && (key.value == "null" || key.value == "~"))) {
            throw SourceException(key.at(parent.path), "Expected a scalar property name")
        }
        return key.value
    }

    private fun mapping(at: SourceLocation, depth: Int): SourceValue.Mapping {
        val fields = mutableMapOf<String, SourceValue>()
        while (true) {
            val key = events.next()
            if (key.eventId == Event.ID.MappingEnd) break
            val field = propertyName(key, at)
            val path = if (at.path.isEmpty()) field else "${at.path}.$field"
            if (field in fields) throw SourceException(key.at(path), "Duplicate key '$field'.")
            fields[field] = if (field == "<<") {
                value(events.next(), at.path, depth + 1, merge = true)
            } else {
                value(events.next(), path, depth + 1)
            }
        }
        mergeDefaults(fields)
        return SourceValue.Mapping(at, fields)
    }

    private fun mergeDefaults(fields: MutableMap<String, SourceValue>) {
        // Explicit settings win, then the first mapping in a merge sequence.
        val merge = fields.remove("<<")
        if (merge != null) {
            val sources = if (merge is SourceValue.Sequence) merge.items else listOf(merge)
            for (source in sources) {
                for ((key, child) in source.mapping()) {
                    if (key !in fields) fields[key] = child
                }
            }
        }
    }
}
