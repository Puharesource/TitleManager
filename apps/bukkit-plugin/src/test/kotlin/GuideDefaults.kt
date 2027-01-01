import it.krzeminski.snakeyaml.engine.kmp.api.DumpSettings
import it.krzeminski.snakeyaml.engine.kmp.api.lowlevel.Present
import it.krzeminski.snakeyaml.engine.kmp.api.lowlevel.Serialize
import it.krzeminski.snakeyaml.engine.kmp.common.FlowStyle
import it.krzeminski.snakeyaml.engine.kmp.common.ScalarStyle
import it.krzeminski.snakeyaml.engine.kmp.nodes.MappingNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.Node
import it.krzeminski.snakeyaml.engine.kmp.nodes.NodeTuple
import it.krzeminski.snakeyaml.engine.kmp.nodes.ScalarNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.SequenceNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.Tag
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

internal fun JsonElement.renderDefaults(model: SerialDescriptor): String {
    val settings = DumpSettings()
    val events = Serialize(settings).serializeOne(node(model))
    return Present(settings).emitToString(events.iterator()).trimEnd()
}

private fun JsonElement.node(model: SerialDescriptor): Node = when (this) {
    is JsonObject -> mappingNode(model)

    is JsonArray -> SequenceNode(Tag.SEQ, map { it.node(model.getElementDescriptor(0)) }, FlowStyle.BLOCK)

    is JsonPrimitive -> when {
        this is JsonNull -> ScalarNode(Tag.NULL, "null", ScalarStyle.PLAIN)
        isString -> ScalarNode(Tag.STR, content, ScalarStyle.DOUBLE_QUOTED)
        booleanOrNull != null -> ScalarNode(Tag.BOOL, content, ScalarStyle.PLAIN)
        else -> ScalarNode(if (content.toLongOrNull() != null) Tag.INT else Tag.FLOAT, content, ScalarStyle.PLAIN)
    }
}

private fun JsonObject.mappingNode(model: SerialDescriptor): MappingNode {
    val map = model.kind == StructureKind.MAP
    // The metadata lists both aliases. A runnable example can only contain one.
    val entries = entries.mapNotNull { (key, value) ->
        if (!map && key.endsWith("Milliseconds") && key.removeSuffix("Milliseconds") in this) return@mapNotNull null
        val style = if (map) ScalarStyle.DOUBLE_QUOTED else ScalarStyle.PLAIN
        val child = model.getElementDescriptor(if (map) 1 else model.getElementIndex(key))
        val fallback = if (!map && value is JsonNull) this["${key}Milliseconds"] as? JsonPrimitive else null
        val setting = if (fallback == null || fallback is JsonNull) value else JsonPrimitive("${fallback.content}ms")
        NodeTuple(ScalarNode(Tag.STR, key, style), setting.node(child))
    }
    return MappingNode(Tag.MAP, entries, FlowStyle.BLOCK)
}
