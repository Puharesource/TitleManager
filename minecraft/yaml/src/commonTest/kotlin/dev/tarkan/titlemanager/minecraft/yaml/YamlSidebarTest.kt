package dev.tarkan.titlemanager.minecraft.yaml

import dev.tarkan.titlemanager.engine.animation.AnimationFrame
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.engine.placeholder.placeholder
import dev.tarkan.titlemanager.engine.playback.Content
import dev.tarkan.titlemanager.minecraft.authoring.SourceException
import dev.tarkan.titlemanager.minecraft.formatting.MinecraftText
import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarDefinition
import dev.tarkan.titlemanager.minecraft.hud.sidebar.literal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull

class YamlSidebarTest {
    private val inputs = Placeholders<String>().evaluate("Alex")

    private fun SidebarDefinition.view() = frameAt(0, inputs, true).rows.map {
        Triple(it.text.plainText(), it.score, it.value?.plainText())
    }

    @Test
    fun legacyContentMatchesBottomFirstCode() {
        val source = """
            configVersion: 23
            title: Stats
            content: |-
              Bottom
              Same

              Same
              Top
        """.trimIndent()
        val authored = YamlReader.sidebar("old.yml", source)
        assertEquals(23, authored.configVersion)
        assertEquals(null, authored.schemaVersion)
        val expected = SidebarDefinition.legacyBuilder().row("Bottom").row("Same").row("").row("Same").row("Top").build()
        assertEquals(expected.view(), authored.resolve().main.definition.view())
    }

    @Test
    fun structuredWorldsDistinguishOmissionsAndExplicitDefaults() {
        val board = YamlReader.sidebar(
            "sidebar.yml",
            """
            schemaVersion: 1
            enabled: false
            updateIntervalMilliseconds: 300
            title: Stats
            rows: ["Top", "", Top, {text: Name, value: ""}]
            showScores: true
            worlds:
              main: {}
              arena: {enabled: true, updateIntervalMilliseconds: 50, title: "", showScores: false}
              shop: {rows: []}
              old: {content: "Bottom\nTop"}
            """.trimIndent(),
        )
        assertEquals(1, board.schemaVersion)
        val resolved = board.resolve()
        val expected = SidebarDefinition.builder().showScores(true).row("Top").row("").row("Top").row("Name", "").build()
        assertEquals(expected.view(), resolved.main.definition.view())
        assertEquals(expected.view(), resolved.worlds.getValue("main").definition.view())
        val arena = resolved.worlds.getValue("arena")
        assertEquals(true, arena.enabled)
        assertEquals(50L, arena.updateIntervalMilliseconds)
        assertEquals("", arena.definition.frameAt(0, inputs, true).heading.plainText())
        assertEquals(listOf(null, null, null, ""), arena.definition.view().map { it.third })
        assertEquals(emptyList(), resolved.worlds.getValue("shop").definition.view())
        val old = resolved.worlds.getValue("old")
        assertEquals(false, old.enabled)
        assertEquals(300L, old.updateIntervalMilliseconds)
        assertEquals("Stats", old.definition.frameAt(0, inputs, true).heading.plainText())
        assertEquals(listOf("Top", "Bottom"), old.definition.view().map { it.first })
    }

    @Test
    fun invalidDesignsIdentifyTheSuppliedDocumentAndField() {
        for ((source, path) in listOf(
            "schemaVersion: 2" to "schemaVersion",
            "schemaVersion: null" to "schemaVersion",
            "enabled: maybe" to "enabled",
            "rows: []\ncontent: ''" to "content",
            "rows: [null]" to "rows[0]",
            "title: []" to "title",
            "rows: [${List(16) { "a" }.joinToString()}]" to "rows",
            "content: |-\n${"  hi\n".repeat(16)}" to "content",
            "worlds: {arena: {updateIntervalMilliseconds: 0}}" to "worlds.arena.updateIntervalMilliseconds",
            "worlds: {arena: {rows: [{unknown: false}]}}" to "worlds.arena.rows[0].unknown",
            "worlds: {arena: {textFormat: legacy}}" to "worlds.arena.textFormat",
            "textFormat: invalid" to "textFormat",
            "unknown: true" to "unknown",
        )) {
            val error = assertFailsWith<SourceException>(source) { YamlReader.sidebar("bad.yml", "# File\n$source") }
            assertEquals(path, error.location.path)
            assertEquals("bad.yml", error.location.name)
            assertEquals(if (path == "content" && source.startsWith("rows")) 3 else 2, error.location.line)
        }
    }

    @Test
    fun styledValuesFallbackAndLayoutScoresFollowTheSelectedMode() {
        val board = YamlReader.sidebar(
            "stats.yml",
            """
            title: "<aqua>Shop"
            textFormat: mixed
            scoreStyle: "&6"
            rows:
              - {text: Name, value: "&bAlex", fallback: "<bold>Hi Alex"}
              - {text: Second, showScore: true}
              - {text: Third, scoreStyle: "%{color:#fe5555}&o", showScore: true}
            worlds:
              arena: {inheritScoreStyle: false}
            """.trimIndent(),
        ).resolve()
        val state = board.main.definition.frameAt(0, inputs, true)
        assertEquals("Shop", state.heading.plainText())
        assertEquals("Alex", state.row(0).value?.plainText())
        assertEquals("gold", state.row(1).value?.style?.color)
        assertEquals("#FE5555", state.row(2).value?.style?.color)
        assertEquals(null, board.worlds.getValue("arena").definition.frameAt(0, inputs, true).row(1).value?.style?.color)
        val basic = board.main.definition.frameAt(0, inputs, false)
        assertEquals("Hi Alex", basic.row(0).text.plainText())
        assertEquals(true, basic.row(0).text.runs().single().style.bold)
        val badStyle = YamlReader.sidebar("bad.yml", "rows: [{scoreStyle: 'oops'}]")
        val error = assertFailsWith<SourceException> { badStyle.resolve() }
        assertEquals("rows[0].scoreStyle", error.location.path)
    }

    @Test
    fun hostsCanBindExpressionsDuringPreparation() {
        val board = YamlReader.sidebar("dynamic.yml", "title: '&6Shop'\nrows: [{text: Coins, value: '%{balance}'}]")
        val resolved = board.resolve(TextMode.LEGACY) { source, mode, location ->
            if (source == "%{balance}") {
                assertEquals("rows[0].value", location?.path)
                Content { _, values -> AnimationFrame(checkNotNull(values.display(placeholder("balance"))), null) }
            } else {
                literal(MinecraftText.parse(source, mode))
            }
        }
        val balances = Placeholders<Int>().provider("balance") { count, _ -> count }
        for (coins in listOf(14, 8)) {
            val state = resolved.main.definition.frameAt(20, balances.evaluate(coins), true)
            assertEquals("Shop", state.heading.plainText())
            assertEquals(coins.toString(), state.row(0).value?.plainText())
        }
    }

    @Test
    fun malformedYamlRetainsTheReadersCauseAndSourceName() {
        val error = assertFailsWith<SourceException> { YamlReader.sidebar("broken.yml", "rows: [") }
        assertEquals("broken.yml", error.location.name)
        assertNotNull(error.cause)
    }
}
