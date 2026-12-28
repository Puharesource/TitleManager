package dev.tarkan.titlemanager.minecraft.yaml.internal

import dev.tarkan.titlemanager.minecraft.authoring.SourceException
import dev.tarkan.titlemanager.minecraft.authoring.SourceLocation
import dev.tarkan.titlemanager.minecraft.authoring.SourceValue
import dev.tarkan.titlemanager.minecraft.yaml.readDocument

// Typed Bukkit settings historically ignored tags on values. The model still
// determines the type. Documents with extensions always used the strict reader.
fun readSettingsYaml(name: String, source: String): SourceValue.Mapping {
    var firstTag: SourceLocation? = null
    val root = readDocument(name, source) { if (firstTag == null) firstTag = it }
    if (root !is SourceValue.Mapping) root.fail("Expected a mapping")
    if ("extensions" in root.entries) {
        firstTag?.let { throw SourceException(it, "Unsupported YAML tag") }
    }
    return root
}
