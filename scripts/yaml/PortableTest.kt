package dev.tarkan.titlemanager.probe

import com.charleskorn.kaml.Yaml
import it.krzeminski.snakeyaml.engine.kmp.api.Dump
import it.krzeminski.snakeyaml.engine.kmp.api.DumpSettings
import it.krzeminski.snakeyaml.engine.kmp.api.Load
import it.krzeminski.snakeyaml.engine.kmp.api.LoadSettings
import it.krzeminski.snakeyaml.engine.kmp.api.lowlevel.Compose
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

// Only the authoring subset used in the fixture. The real loader runs in the plugin tests.
@Serializable
private data class Board(
    val title: String,
    val content: String,
    val worlds: Map<String, Layout>,
)

@Serializable
private data class Layout(val showScores: Boolean? = null)

class PortableTest {
    private val yaml = """
        title: 'Stats' # heading
        content: |-
          Bottom

          Top
        worlds:
          arena: {showScores: false}
          shop: {}
    """.trimIndent()

    @Test
    fun legacyMapPreservesDisabledSidebar() {
        val legacy = Load().loadOne("scoreboard: {enabled: false, lines: [Bottom, Top]}") as Map<*, *>
        val sidebar = legacy["scoreboard"] as Map<*, *>
        assertEquals(false, sidebar["enabled"])
        assertEquals(listOf("Bottom", "Top"), sidebar["lines"])
    }

    @Test
    fun typedReaderPreservesOmissionsAndRejectsUnknownFields() {
        val board = Yaml.default.decodeFromString(Board.serializer(), yaml)
        assertEquals("Bottom\n\nTop", board.content)
        assertEquals(mapOf("arena" to Layout(false), "shop" to Layout(null)), board.worlds)
        val invalid = "$yaml\nunknown: true"
        assertEquals(true, (Load().loadOne(invalid) as Map<*, *>)["unknown"])
        assertFailsWith<IllegalArgumentException> {
            Yaml.default.decodeFromString(Board.serializer(), invalid)
        }
    }

    @Test
    fun nodeRoundTripRetainsTheCommentLostByTypedSerialization() {
        val board = Yaml.default.decodeFromString(Board.serializer(), yaml)
        assertFalse("# heading" in Yaml.default.encodeToString(Board.serializer(), board))

        val root = requireNotNull(Compose(LoadSettings(parseComments = true)).compose(yaml))
        val writer = YamlWriter()
        Dump(DumpSettings(dumpComments = true)).dumpNode(root, writer)
        val rendered = writer.toString()
        assertContains(rendered, "title: 'Stats' # heading")
        assertEquals(board, Yaml.default.decodeFromString(Board.serializer(), rendered))
    }
}
