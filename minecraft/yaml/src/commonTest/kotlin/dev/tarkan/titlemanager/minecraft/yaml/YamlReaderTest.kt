package dev.tarkan.titlemanager.minecraft.yaml

import dev.tarkan.titlemanager.minecraft.authoring.SourceException
import dev.tarkan.titlemanager.minecraft.authoring.SourceValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull

class YamlReaderTest {
    @Test
    fun preservesScalarSpellingNullsAndSourceLocations() {
        val fields = YamlReader.read(
            "example.yml",
            """
            items:
              - [0012, TRUE, Null, 'null', '', '~']
              - [null, ~]
            empty:
            title: >-
              Hello
              世界
            """.trimIndent(),
        ).mapping()
        val items = fields.getValue("items").sequence()
        val first = items.first().sequence()
        assertEquals(listOf("0012", "TRUE", "Null", "null", "", "~"), first.map { it.text() })
        assertEquals("example.yml:2:6 items[0][0]", first.first().location.toString())
        items.last().sequence().forEach { assertIs<SourceValue.Null>(it) }
        assertIs<SourceValue.Null>(fields["empty"])
        assertEquals("Hello 世界", fields.getValue("title").text())
    }

    @Test
    fun explicitFieldsOverrideMergedValuesAndEarlierMappingsWin() {
        val root = YamlReader.read("example.yml", "world: {<<: [{a: 1, b: first}, {b: second}], a: 2}")
        val world = root.mapping().getValue("world").mapping()
        assertEquals(mapOf("a" to "2", "b" to "first"), world.mapValues { it.value.text() })
        assertEquals("world.b", world.getValue("b").location.path)
    }

    @Test
    fun rejectsInvalidDocumentsWithLocations() {
        for (input in listOf(
            "", "a: 1\na: 2", "a: &x text", "a: *x", "a: !tag value", "null: value",
            "[a, b]: value", "a: [broken", "a: 1\n---\na: 2", "<<: text", "[".repeat(300) + "]".repeat(300),
        )) {
            val error = assertFailsWith<SourceException>(input) { YamlReader.read("example.yml", input) }
            assertEquals("example.yml", error.location.name)
            assertNotNull(error.location.line, input)
            assertNotNull(error.location.column, input)
        }
    }
}
