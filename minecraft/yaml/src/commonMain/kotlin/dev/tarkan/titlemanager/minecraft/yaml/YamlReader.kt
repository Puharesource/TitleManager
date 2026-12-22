package dev.tarkan.titlemanager.minecraft.yaml

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlException
import com.charleskorn.kaml.YamlList
import com.charleskorn.kaml.YamlMap
import com.charleskorn.kaml.YamlNode
import com.charleskorn.kaml.YamlNull
import com.charleskorn.kaml.YamlScalar
import dev.tarkan.titlemanager.minecraft.authoring.SidebarSource
import dev.tarkan.titlemanager.minecraft.authoring.SourceException
import dev.tarkan.titlemanager.minecraft.authoring.SourceLocation
import dev.tarkan.titlemanager.minecraft.authoring.SourceValue

object YamlReader {
    fun sidebar(name: String, source: String) = SidebarSource(read(name, source))

    fun read(name: String, source: String): SourceValue = try {
        Yaml.default.parseToYamlNode(source).convert(name, "")
    } catch (error: YamlException) {
        throw SourceException(SourceLocation(name, "", error.line, error.column), error.message.orEmpty(), error)
    }

    private fun YamlNode.convert(name: String, path: String): SourceValue {
        val at = SourceLocation(name, path, location.line, location.column)
        return when (this) {
            is YamlMap -> SourceValue.Mapping(
                at,
                entries.entries.associate { (key, node) ->
                    val field = key.content
                    field to node.convert(name, if (path.isEmpty()) field else "$path.$field")
                },
            )

            is YamlList -> SourceValue.Sequence(at, items.mapIndexed { index, node -> node.convert(name, "$path[$index]") })

            is YamlNull -> SourceValue.Null(at)

            is YamlScalar -> SourceValue.Scalar(at, content)

            else -> throw SourceException(at, "Unsupported YAML tag")
        }
    }
}
