package dev.tarkan.titlemanager.minecraft.json

import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.minecraft.authoring.DesignValidator
import dev.tarkan.titlemanager.minecraft.authoring.Severity
import dev.tarkan.titlemanager.minecraft.authoring.SourceException
import dev.tarkan.titlemanager.minecraft.authoring.Stage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class JsonSidebarTest {
    @Test
    fun omittedSettingsInheritWhileExplicitDefaultsOverride() {
        val design = JsonReader.sidebar(
            "stats.json",
            """
            {
              "schemaVersion": 1,
              "enabled": false,
              "showScores": true,
              "title": "Stats",
              "rows": ["Top", "", "Top"],
              "worlds": {
                "lobby": {},
                "shop": {"enabled": true, "title": "", "showScores": false},
                "empty": {"rows": []}
              }
            }
            """.trimIndent(),
        )
        assertEquals(1, design.schemaVersion)
        val worlds = design.resolve().worlds
        val lobby = worlds.getValue("lobby")
        val shop = worlds.getValue("shop")
        assertEquals(false, lobby.enabled)
        assertEquals(true, shop.enabled)
        val inputs = Placeholders<Unit>().evaluate(Unit)
        val inherited = lobby.definition.frameAt(0, inputs, true)
        val overridden = shop.definition.frameAt(0, inputs, true)
        assertEquals("Stats", inherited.heading.plainText())
        assertEquals("", overridden.heading.plainText())
        assertEquals(listOf("Top", "", "Top"), overridden.rows.map { it.text.plainText() })
        assertEquals("2", inherited.row(0).value?.plainText())
        assertEquals(null, overridden.row(0).value)
        assertEquals(0, worlds.getValue("empty").definition.frameAt(0, inputs, true).rowCount)
    }

    @Test
    fun structuralFailuresIdentifyTheInputAndFieldWithoutCoercion() {
        for ((entry, path) in listOf(
            """"enabled": "false"""" to "enabled",
            """"schemaVersion": "1"""" to "schemaVersion",
            """"title": 4""" to "title",
            """"rows": [false]""" to "rows[0]",
            """"rows": [{"value": null}]""" to "rows[0].value",
            """"worlds": {"shop": {"showScore": true}}""" to "worlds.shop.showScore",
            """"worlds": {"shop": {"updateIntervalMilliseconds": "50"}}""" to "worlds.shop.updateIntervalMilliseconds",
        )) {
            val finding = DesignValidator().sidebar { JsonReader.sidebar("bad.json", "{\r\n  $entry\n}") }.single()
            assertEquals("source.invalid", finding.code, entry)
            assertEquals(Severity.ERROR, finding.severity)
            assertEquals(Stage.STRUCTURAL, finding.stage)
            assertEquals("bad.json", finding.location.name)
            assertEquals(path, finding.location.path)
            assertEquals(2, finding.location.line)
        }
    }

    @Test
    fun escapedLegacyContentKeepsItsLinesAndUnicode() {
        val source = """{"tit\u006ce":"\uD83C\uDF81", "content":"Bottom\n\n\"Top\" \/ \\"}"""
        val board = JsonReader.sidebar("old.json", source).resolve().main
        val state = board.definition.frameAt(0, Placeholders<Unit>().evaluate(Unit), true)
        assertEquals("🎁", state.heading.plainText())
        assertEquals(listOf("\"Top\" / \\", "", "Bottom"), state.rows.map { it.text.plainText() })
        assertEquals("2", state.row(0).value?.plainText())
    }

    @Test
    fun malformedJsonIdentifiesTheOffendingValue() {
        for (invalid in listOf(
            "01", "5.", "1e", "-.5", "+1", "Infinity", "True", "nullx", """ "\q" """,
            """ "\u+111" """, "\"\t\"", "[] trailing",
        )) {
            val error = assertFailsWith<SourceException>(invalid) {
                JsonReader.read("draft.json", "{\r  \"item\": $invalid}")
            }
            assertEquals("draft.json", error.location.name)
            assertEquals("item", error.location.path, invalid)
            assertEquals(2, error.location.line)
        }
        for (invalid in listOf("", "{} !", "[] true", "true null", "null !", "[1,]", """{"a":1,}""", "{a:1}", "[", "{")) {
            assertFailsWith<SourceException>(invalid) { JsonReader.read("invalid.json", invalid) }
        }
    }

    @Test
    fun invalidEscapePointsAtTheUnknownCharacter() {
        val error = assertFailsWith<SourceException> { JsonReader.read("example.json", """["\q"]""") }
        assertEquals(4, error.location.column)
    }

    @Test
    fun duplicateDecodedKeysPointToTheSecondOccurrence() {
        val finding = DesignValidator().sidebar {
            JsonReader.sidebar(
                "conflict.json",
                """
                {"rows": [{"text": "first",
                  "tex\u0074": "second"}]}
                """.trimIndent(),
            )
        }.single()
        assertEquals("source.invalid", finding.code)
        assertEquals("rows[0].text", finding.location.path)
        assertEquals(2, finding.location.line)
        assertEquals(3, finding.location.column)
    }

    @Test
    fun excessiveNestingReturnsADiagnostic() {
        val depth = 65
        val source = "[".repeat(depth) + "]".repeat(depth)
        val finding = DesignValidator().sidebar { JsonReader.sidebar("deep.json", source) }.single()
        assertEquals("source.invalid", finding.code)
        assertEquals(depth, finding.location.column)
    }
}
