package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.minecraft.authoring.SourceValue
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.serializer

internal inline fun <reified T> SourceValue.decodeSettings(): T = decodeSettings(serializer<T>())

internal fun <T> SourceValue.decodeSettings(model: KSerializer<T>): T = Json.decodeFromJsonElement(model, asElement(model.descriptor))

// Only settings still backed by serializable models need this adapter. Let the model
// select scalar types and supply omitted defaults, without serializing to JSON text.
private fun SourceValue.asElement(model: SerialDescriptor?): JsonElement {
    if (this is SourceValue.Null) {
        if (model != null && !model.isNullable) fail("Unexpected null or empty value for non-null field.")
        return JsonNull
    }
    if (model == null || model.serialName.removeSuffix("?") == JsonElement.serializer().descriptor.serialName) {
        return when (this) {
            is SourceValue.Mapping -> JsonObject(entries.mapValues { it.value.asElement(null) })
            is SourceValue.Sequence -> JsonArray(items.map { it.asElement(null) })
            else -> JsonPrimitive(text())
        }
    }
    return when (model.kind) {
        StructureKind.CLASS -> asSettingsObject(model)
        StructureKind.MAP -> JsonObject(mapping().mapValues { it.value.asElement(model.getElementDescriptor(1)) })
        StructureKind.LIST -> JsonArray(sequence().map { it.asElement(model.getElementDescriptor(0)) })
        else -> asScalar(model)
    }
}

private fun SourceValue.asSettingsObject(model: SerialDescriptor): JsonObject {
    val fields = mapping()
    val values = fields.mapValues { (key, value) ->
        val index = model.getElementIndex(key)
        if (index < 0) value.fail("Unknown property '$key'. Known properties are: ${model.elementNames.sorted().joinToString()}")
        value.asElement(model.getElementDescriptor(index))
    }
    for (index in 0 until model.elementsCount) {
        if (!model.isElementOptional(index) && model.getElementName(index) !in fields) {
            fail("Missing required property '${model.getElementName(index)}'")
        }
    }
    return JsonObject(values)
}

private fun SourceValue.asScalar(model: SerialDescriptor): JsonPrimitive = when (model.kind) {
    PrimitiveKind.STRING -> JsonPrimitive(text())

    SerialKind.ENUM -> {
        val value = text()
        if (model.getElementIndex(value) < 0) fail("Value '$value' is not a valid option, permitted choices are: ${model.elementNames.sorted().joinToString()}")
        JsonPrimitive(value)
    }

    PrimitiveKind.BOOLEAN -> JsonPrimitive(
        when (val input = text()) {
            "true", "True", "TRUE" -> true
            "false", "False", "FALSE" -> false
            else -> fail("Value '$input' is not a valid boolean, permitted choices are: true or false")
        },
    )

    PrimitiveKind.INT, PrimitiveKind.LONG -> asInteger(model)

    PrimitiveKind.DOUBLE -> JsonPrimitive(text().toDoubleOrNull() ?: fail("Expected a number"))

    else -> fail("Unsupported setting type ${model.serialName}")
}

private fun SourceValue.asInteger(model: SerialDescriptor): JsonPrimitive {
    val input = text()
    val number = input.integerValue() ?: fail("Expected an integer")
    if (model.kind == PrimitiveKind.INT && number !in Int.MIN_VALUE..Int.MAX_VALUE) fail("Integer out of range")
    return JsonPrimitive(number)
}

private fun String.integerValue(): Long? {
    val digits = removePrefix("-")
    val radix = when {
        digits.startsWith("0x") -> 16
        digits.startsWith("0o") -> 8
        else -> return toLongOrNull()
    }
    return (if (startsWith("-")) "-" + digits.drop(2) else digits.drop(2)).toLongOrNull(radix)
}
