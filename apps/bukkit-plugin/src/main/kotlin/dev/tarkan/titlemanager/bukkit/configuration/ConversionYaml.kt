package dev.tarkan.titlemanager.bukkit.configuration

import org.snakeyaml.engine.v2.api.Dump
import org.snakeyaml.engine.v2.api.DumpSettings
import org.snakeyaml.engine.v2.api.LoadSettings
import org.snakeyaml.engine.v2.api.StreamDataWriter
import org.snakeyaml.engine.v2.api.lowlevel.Compose
import org.snakeyaml.engine.v2.common.FlowStyle
import org.snakeyaml.engine.v2.common.ScalarStyle
import org.snakeyaml.engine.v2.nodes.MappingNode
import org.snakeyaml.engine.v2.nodes.Node
import org.snakeyaml.engine.v2.nodes.NodeTuple
import org.snakeyaml.engine.v2.nodes.ScalarNode
import org.snakeyaml.engine.v2.nodes.Tag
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

internal fun parseMapping(source: String) = Compose(LoadSettings.builder().setParseComments(true).build()).composeString(source).get() as MappingNode

internal fun MappingNode.renderYaml(): String {
    val settings = DumpSettings.builder().setDumpComments(true).setSplitLines(false)
        .setIndentWithIndicator(true).setIndicatorIndent(2).build()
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

internal fun MappingNode.mapping(name: String) = put(name, MappingNode(Tag.MAP, mutableListOf(), FlowStyle.BLOCK)) as MappingNode

internal fun MappingNode.put(name: String, node: Node): Node {
    val existing = value.firstOrNull { (it.keyNode as ScalarNode).value == name }
    if (existing != null) {
        if (existing.valueNode.tag != Tag.NULL) return existing.valueNode
        value.remove(existing)
    }
    value.add(NodeTuple(ScalarNode(Tag.STR, name, ScalarStyle.PLAIN), node))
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
