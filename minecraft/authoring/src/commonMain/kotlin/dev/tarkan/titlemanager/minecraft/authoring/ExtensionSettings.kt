package dev.tarkan.titlemanager.minecraft.authoring

import dev.tarkan.titlemanager.ExperimentalTitleManagerApi
import dev.tarkan.titlemanager.engine.animation.AnimationEngine
import dev.tarkan.titlemanager.engine.animation.ExtensionPoint

private val identifier = Regex(AnimationEngine.IDENTIFIER_PATTERN)

@OptIn(ExperimentalTitleManagerApi::class)
private val sections = ExtensionPoint<ExtensionSection<*>>()

@ExperimentalTitleManagerApi
class ExtensionField(val name: String, val kind: Kind, val required: Boolean, val description: String) {
    @ExperimentalTitleManagerApi
    enum class Kind { TEXT, INTEGER, BOOLEAN, MAPPING, SEQUENCE }
}

/** Build an immutable model, without starting an effect or consulting live providers. */
@ExperimentalTitleManagerApi
fun interface ExtensionDecoder<T : Any> {
    fun decode(source: SourceValue): T
}

@ExperimentalTitleManagerApi
class ExtensionSection<T : Any>(val id: String, fields: List<ExtensionField>, private val decoder: ExtensionDecoder<T>) {
    internal val fields = fields.toList()

    private val keys = fields.map { it.name }.toSet()

    init {
        require(keys.size == fields.size && keys.none { it.isBlank() }) { "Expected unique, nonempty field names for '$id'." }
    }

    fun register(owner: AnimationEngine.Owner) = owner.register(sections, id, this)

    internal fun decode(source: SourceValue): T {
        val entries = source.mapping(keys)
        for (field in fields) {
            val value = entries[field.name]
            if (value == null) {
                if (field.required) source.fail("Missing setting '${field.name}'")
                continue
            }
            when (field.kind) {
                ExtensionField.Kind.TEXT -> value.text()
                ExtensionField.Kind.INTEGER -> value.integer()
                ExtensionField.Kind.BOOLEAN -> value.boolean()
                ExtensionField.Kind.MAPPING -> value.mapping()
                ExtensionField.Kind.SEQUENCE -> value.sequence()
            }
        }
        return decoder.decode(source)
    }
}

/** A snapshot for one document. Keep the original source for saving, including unavailable sections. */
@ExperimentalTitleManagerApi
class ExtensionSettings(source: SourceValue, engine: AnimationEngine?) {
    constructor(source: SourceValue) : this(source, null)

    private val values = mutableMapOf<ExtensionSection<*>, Any>()
    val diagnostics = buildList {
        val seen = mutableSetOf<String>()
        for ((id, value) in source.mapping()["extensions"]?.mapping().orEmpty()) {
            if (!identifier.matches(id)) value.fail("Expected namespace:name for '$id'")
            if (!seen.add(id.lowercase())) value.fail("Duplicate extension '$id'")
            val section = engine?.find(sections, id)
            if (section == null) {
                add(
                    Diagnostic(
                        "extension.unavailable",
                        Stage.LIVE,
                        Severity.WARNING,
                        value.location,
                        id,
                        "No settings provider for '$id'. Preserved without evaluation.",
                        null,
                    ),
                )
            } else {
                values[section] = section.decode(value)
            }
        }
    }

    // Only the result of the same invariant section's decoder is stored under this key.
    @Suppress("UNCHECKED_CAST")
    operator fun <T : Any> get(section: ExtensionSection<T>): T? = values[section] as T?

    @ExperimentalTitleManagerApi
    companion object {
        fun schema(engine: AnimationEngine): Map<String, List<ExtensionField>> = engine.identifiers(sections).associateWith {
            checkNotNull(engine.find(sections, it)).fields.toList()
        }
    }
}
