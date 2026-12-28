package dev.tarkan.titlemanager.bukkit.configuration

import it.krzeminski.snakeyaml.engine.kmp.api.Dump
import it.krzeminski.snakeyaml.engine.kmp.api.DumpSettings
import it.krzeminski.snakeyaml.engine.kmp.api.Load
import it.krzeminski.snakeyaml.engine.kmp.api.LoadSettings
import it.krzeminski.snakeyaml.engine.kmp.api.StreamDataWriter
import it.krzeminski.snakeyaml.engine.kmp.api.lowlevel.Compose
import it.krzeminski.snakeyaml.engine.kmp.common.FlowStyle
import it.krzeminski.snakeyaml.engine.kmp.common.ScalarStyle
import it.krzeminski.snakeyaml.engine.kmp.nodes.MappingNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.Node
import it.krzeminski.snakeyaml.engine.kmp.nodes.NodeTuple
import it.krzeminski.snakeyaml.engine.kmp.nodes.ScalarNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.Tag
import it.krzeminski.snakeyaml.engine.kmp.schema.JsonSchema
import java.io.StringWriter
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.COPY_ATTRIBUTES
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import kotlin.io.path.createTempFile
import kotlin.io.path.deleteIfExists
import kotlin.io.path.isSymbolicLink
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText

// Match the JVM engine's JSON scalar rules for 2.x input and document edits.
// CoreSchema would silently turn titles like 0x10, TRUE and Null into other values.
private val conversionSchema = JsonSchema()

internal fun loadYamlValues(source: String) = Load(LoadSettings(schema = conversionSchema)).loadOne(source)

internal fun parseMapping(source: String) = Compose(LoadSettings(schema = conversionSchema, parseComments = true)).compose(source) as MappingNode

internal fun MappingNode.renderYaml(): String {
    val settings = DumpSettings(schema = conversionSchema, dumpComments = true, isSplitLines = false, indentWithIndicator = true, indicatorIndent = 2)
    val writer = object : StringWriter(), StreamDataWriter {
        override fun flush() = super<StringWriter>.flush()
    }
    Dump(settings).dumpNode(this, writer)
    return writer.toString()
}

internal fun duration(value: String) = ScalarNode(Tag.STR, value, ScalarStyle.PLAIN)

internal fun MappingNode.titleTimings(fadeIn: Int, stay: Int, fadeOut: Int) {
    val timings = mapping("timings")
    timings.put("fadeIn", duration("${fadeIn}t"))
    timings.put("stay", duration("${stay}t"))
    timings.put("fadeOut", duration("${fadeOut}t"))
}

internal fun quotedText(value: String) = ScalarNode(Tag.STR, value, ScalarStyle.DOUBLE_QUOTED)

internal fun MappingNode.mapping(name: String) = put(name, MappingNode(Tag.MAP, emptyList(), FlowStyle.BLOCK)) as MappingNode

// Batch new named sections so a long world or schedule list is copied only once.
internal fun MappingNode.appendMappings(names: Collection<String>, configure: MappingNode.(String) -> Unit) {
    value = value + names.map { name ->
        val child = MappingNode(Tag.MAP, emptyList(), FlowStyle.BLOCK)
        child.configure(name)
        NodeTuple(ScalarNode(Tag.STR, name, ScalarStyle.PLAIN), child)
    }
}

internal fun MappingNode.put(name: String, node: Node): Node {
    val existing = value.firstOrNull { (it.keyNode as ScalarNode).value == name }
    if (existing != null) {
        if (existing.valueNode.tag != Tag.NULL) return existing.valueNode
        value = value - existing
    }
    value = value + NodeTuple(ScalarNode(Tag.STR, name, ScalarStyle.PLAIN), node)
    return node
}

private fun Path.backUp() {
    var index = 0
    while (true) {
        val suffix = if (index == 0) "" else "-$index"
        try {
            Files.copy(this, resolveSibling("$name.backup$suffix"), NOFOLLOW_LINKS, COPY_ATTRIBUTES)
            return
        } catch (_: FileAlreadyExistsException) {
            index++
        }
    }
}

internal fun Path.replaceValidated(source: String, proposed: String, backup: Boolean = false) {
    val file = this
    val staged = Files.createTempFile(file.parent, ".${file.name}-", ".tmp")
    try {
        Files.copy(file, staged, REPLACE_EXISTING, COPY_ATTRIBUTES)
        staged.writeText(proposed)
        require(!file.isSymbolicLink() && file.readText() == source) { "File changed during validation. Preview again." }
        if (backup) {
            file.backUp()
            require(!file.isSymbolicLink() && file.readText() == source) { "File changed during backup. Preview again." }
        }
        Files.move(staged, file, ATOMIC_MOVE, REPLACE_EXISTING)
    } finally {
        staged.deleteIfExists()
    }
}
